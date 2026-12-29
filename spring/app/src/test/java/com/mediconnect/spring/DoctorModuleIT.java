package com.mediconnect.spring;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;

import com.jayway.jsonpath.JsonPath;
import com.mediconnect.api.event.LeaveBlockedEvent;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.context.event.EventListener;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Uses Module 2 from request to MySQL, with the real Module 1. Needs the MySQL from docker-compose.yml. */
@SpringBootTest(properties = "mediconnect.admin.password=" + DoctorModuleIT.ADMIN_PASSWORD)
@AutoConfigureMockMvc
@ContextConfiguration(initializers = TestDatabase.class)
@Import(DoctorModuleIT.AppointmentModule.class)
class DoctorModuleIT {

    static final String ADMIN_PASSWORD = "it-admin-password";
    private static final String PASSWORD = "test-password-1";

    /** Receives the event the way Module 3 will. A leave of year 2099 fails, like an error in Module 3. */
    @TestConfiguration
    static class AppointmentModule {

        final List<LeaveBlockedEvent> received = new CopyOnWriteArrayList<>();

        @EventListener
        void onLeaveBlocked(LeaveBlockedEvent event) {
            if (event.startDate().getYear() == 2099) {
                throw new IllegalStateException("Module 3 failed");
            }
            received.add(event);
        }
    }

    @Autowired
    private MockMvc web;
    @Autowired
    private AppointmentModule appointmentModule;
    @Autowired
    private JdbcTemplate database;

    private ResultActions send(MockHttpServletRequestBuilder request, String token, String json) throws Exception {
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        if (json != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(json);
        }
        return web.perform(request);
    }

    private String tokenOf(String email, String password) throws Exception {
        return JsonPath.read(send(post("/api/auth/sign-in"), null,
                "{\"email\": \"%s\", \"password\": \"%s\"}".formatted(email, password)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(), "$.token");
    }

    private String admin() throws Exception {
        return tokenOf("admin@mediconnect.local", ADMIN_PASSWORD);
    }

    /** Registers a doctor, and an admin approves the doctor. Returns the ID. */
    private int approvedDoctor(String email, String specialization) throws Exception {
        int id = JsonPath.read(send(post("/api/auth/register"), null, """
                {"name": "Dr Test", "email": "%s", "password": "test-password-1", "contactNumber": "0123456789",
                 "role": "DOCTOR", "specialization": "%s", "qualification": "MBBS", "licenceNumber": "MMC-1"}"""
                .formatted(email, specialization)).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(), "$.id");
        send(post("/api/users/" + id + "/approve"), admin(), "{\"consultationFee\": 300}").andExpect(status().isOk());
        return id;
    }

    private int count(String table, int doctorId) {
        return database.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE doctor_id = ?", Integer.class,
                doctorId);
    }

    @Test
    void anApprovedDoctorIsFoundByPatientsUntilRemoved() throws Exception {
        int id = approvedDoctor("found@example.com", "Neurology");
        String doctor = tokenOf("found@example.com", PASSWORD);
        send(post("/api/doctors/me/working-hours"), doctor,
                "{\"day\": \"MONDAY\", \"startTime\": \"09:00\", \"endTime\": \"12:30\"}")
                .andExpect(status().isCreated());
        send(post("/api/auth/register"), null, """
                {"name": "Test Patient", "email": "finds@example.com", "password": "test-password-1",
                 "contactNumber": "0123456789", "role": "PATIENT", "dateOfBirth": "2000-01-31",
                 "gender": "FEMALE"}""").andExpect(status().isCreated());
        String patient = tokenOf("finds@example.com", PASSWORD);

        send(get("/api/doctors").param("specialization", "neurology"), patient, null).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].doctorId").value(id));
        send(get("/api/doctors/" + id + "/profile"), patient, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.consultationFee").value(300.0))
                .andExpect(jsonPath("$.workingHours[0].startTime").value("09:00:00"))
                .andExpect(jsonPath("$.workingHours[0].endTime").value("12:30:00"));

        send(delete("/api/doctors/" + id), admin(), null).andExpect(status().isNoContent());
        send(get("/api/doctors/" + id + "/profile"), patient, null).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Doctor not available."));
        send(get("/api/doctors/me/leaves"), doctor, null).andExpect(status().isUnauthorized());
        assertEquals(1, count("doctor_record", id));
    }

    @Test
    void anAdminAddsAndChangesADoctor() throws Exception {
        String request = """
                {"name": "Dr Added", "email": "added@example.com", "contactNumber": "0123456789",
                 "specialization": "Cardiology", "qualification": "MBBS", "licenceNumber": "MMC-2",
                 "consultationFee": 200}""";
        int id = JsonPath.read(send(post("/api/doctors"), admin(), request).andExpect(status().isCreated())
                .andExpect(jsonPath("$.active").value(true))
                .andReturn().getResponse().getContentAsString(), "$.doctorId");
        send(post("/api/doctors"), admin(), request).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"));

        send(put("/api/doctors/" + id), admin(), """
                {"specialization": "Oncology", "qualification": "MBBS", "licenceNumber": "MMC-2",
                 "consultationFee": 1999.99}""").andExpect(status().isOk());
        assertEquals("1999.99", database.queryForObject(
                "SELECT consultation_fee FROM doctor_record WHERE doctor_id = ?", String.class, id));
    }

    /** Both modules share one transaction, so an account is never left without a doctor record. */
    @Test
    void noAccountStaysWhenTheRecordCannotBeSaved() throws Exception {
        database.execute("ALTER TABLE doctor_record ADD CONSTRAINT no_fails CHECK (licence_number <> 'FAILS')");
        try {
            web.perform(post("/api/doctors").header("Authorization", "Bearer " + admin())
                    .contentType(MediaType.APPLICATION_JSON).content("""
                            {"name": "Dr Fails", "email": "fails@example.com", "contactNumber": "0123456789",
                             "specialization": "Cardiology", "qualification": "MBBS", "licenceNumber": "FAILS",
                             "consultationFee": 200}""")).andExpect(status().is5xxServerError());
        } finally {
            database.execute("ALTER TABLE doctor_record DROP CHECK no_fails");
        }

        assertEquals(0, database.queryForObject(
                "SELECT COUNT(*) FROM user_account WHERE email = 'fails@example.com'", Integer.class));
    }

    @Test
    void leaveIsSavedTogetherWithWhatModule3Does() throws Exception {
        int id = approvedDoctor("leave@example.com", "Cardiology");
        String doctor = tokenOf("leave@example.com", PASSWORD);

        send(post("/api/doctors/me/leaves"), doctor, "{\"startDate\": \"2090-01-02\", \"endDate\": \"2090-01-04\"}")
                .andExpect(status().isCreated()).andExpect(jsonPath("$.startDate").value("2090-01-02"));
        assertEquals(List.of(new LeaveBlockedEvent((long) id, LocalDate.of(2090, 1, 2), LocalDate.of(2090, 1, 4))),
                appointmentModule.received.stream().filter(event -> event.doctorId() == id).toList());

        send(post("/api/doctors/me/leaves"), doctor, "{\"startDate\": \"2099-01-02\", \"endDate\": \"2099-01-04\"}")
                .andExpect(status().is5xxServerError());
        assertEquals(1, count("doctor_leave", id));
    }

    /** On MySQL, because it handles requests that come together differently from the database in memory. */
    @Test
    void overlappingRequestsAtTheSameMomentCannotBothSucceed() throws Exception {
        int id = approvedDoctor("race@example.com", "Cardiology");
        String doctor = tokenOf("race@example.com", PASSWORD);

        assertEquals(Map.of(201, 1L, 409, 5L), sixAtTheSameMoment(i -> send(post("/api/doctors/me/working-hours"),
                doctor, "{\"day\": \"MONDAY\", \"startTime\": \"09:0%d\", \"endTime\": \"12:00\"}".formatted(i))));
        assertEquals(Map.of(201, 1L, 409, 5L), sixAtTheSameMoment(i -> send(post("/api/doctors/me/leaves"),
                doctor, "{\"startDate\": \"2090-01-0%d\", \"endDate\": \"2090-01-09\"}".formatted(i + 1))));
        assertEquals(1, count("working_hours", id));
        assertEquals(1, count("doctor_leave", id));

        assertEquals(Map.of(204, 1L, 409, 5L),
                sixAtTheSameMoment(removals(admin(), id)));
    }

    private Request removals(String admin, int id) {
        return i -> send(delete("/api/doctors/" + id), admin, null);
    }

    /** One of the requests that are sent together. */
    @FunctionalInterface
    private interface Request {

        ResultActions send(int number) throws Exception;
    }

    /** Returns how many requests got each status. */
    private static Map<Integer, Long> sixAtTheSameMoment(Request request) throws Exception {
        ExecutorService threads = Executors.newFixedThreadPool(6);
        try {
            CyclicBarrier start = new CyclicBarrier(6);
            List<Callable<Integer>> requests = IntStream.range(0, 6).<Callable<Integer>>mapToObj(i -> () -> {
                start.await();
                return request.send(i).andReturn().getResponse().getStatus();
            }).toList();
            Map<Integer, Long> counts = new HashMap<>();
            for (Future<Integer> answer : threads.invokeAll(requests)) {
                counts.merge(answer.get(), 1L, Long::sum);
            }
            return counts;
        } finally {
            threads.shutdownNow();
        }
    }

    @Test
    void errorsUseTheAgreedFormat() throws Exception {
        approvedDoctor("errors@example.com", "Cardiology");
        String doctor = tokenOf("errors@example.com", PASSWORD);

        send(get("/api/doctors"), null, null).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        send(get("/api/doctors/abc"), admin(), null).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION"));
        send(post("/api/doctors/me/working-hours"), doctor, "{\"day\": \"SOMEDAY\"}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION"));
        send(post("/api/doctors/me/leaves"), doctor, "{\"startDate\": \"tomorrow\"}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION"));
    }

    /** The OSGi version makes the same columns, so both versions can use the same database. */
    @Test
    void theColumnsAreTheOnesTheOsgiVersionMakes() {
        assertEquals(List.of("consultation_fee decimal(7,2)", "day_of_week varchar(20)", "end_date date",
                "end_time time(6)", "reason varchar(255)", "start_date date", "start_time time(6)"),
                database.queryForList("""
                        SELECT CONCAT(column_name, ' ', column_type) FROM information_schema.columns
                        WHERE table_schema = DATABASE()
                          AND table_name IN ('doctor_record', 'working_hours', 'doctor_leave')
                          AND column_name IN ('consultation_fee', 'day_of_week', 'start_time', 'end_time',
                              'start_date', 'end_date', 'reason')
                        ORDER BY column_name""", String.class));
    }
}
