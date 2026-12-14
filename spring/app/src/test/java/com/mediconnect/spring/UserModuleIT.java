package com.mediconnect.spring;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.regex.Pattern;

import com.jayway.jsonpath.JsonPath;
import com.mediconnect.api.event.DoctorApprovedEvent;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.context.event.EventListener;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Uses Module 1 from request to MySQL, with every module running. Needs the MySQL from docker-compose.yml. */
@SpringBootTest(properties = "mediconnect.admin.password=" + UserModuleIT.ADMIN_PASSWORD)
@AutoConfigureMockMvc
@ContextConfiguration(initializers = TestDatabase.class)
@Import(UserModuleIT.DoctorModule.class)
@ExtendWith(OutputCaptureExtension.class)
class UserModuleIT {

    static final String ADMIN_PASSWORD = "it-admin-password";
    private static final String PASSWORD = "test-password-1";

    /** Receives the event the way Module 2 will. */
    @TestConfiguration
    static class DoctorModule {

        final List<DoctorApprovedEvent> received = new CopyOnWriteArrayList<>();

        @EventListener
        void onApproved(DoctorApprovedEvent event) {
            received.add(event);
        }
    }

    @Autowired
    private MockMvc web;
    @Autowired
    private DoctorModule doctorModule;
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

    private ResultActions signIn(String email, String password) throws Exception {
        return send(post("/api/auth/sign-in"), null,
                "{\"email\": \"%s\", \"password\": \"%s\"}".formatted(email, password));
    }

    private String tokenOf(String email, String password) throws Exception {
        return JsonPath.read(signIn(email, password).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(), "$.token");
    }

    private int register(String json) throws Exception {
        return JsonPath.read(send(post("/api/auth/register"), null, json).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(), "$.id");
    }

    @Test
    void aDoctorIsApprovedWorksAndIsThenDeactivated() throws Exception {
        int id = register("""
                {"name": "Test Doctor", "email": "doctor@example.com", "password": "test-password-1",
                 "contactNumber": "0123456789", "role": "DOCTOR", "specialization": "Cardiology",
                 "qualification": "MBBS", "licenceNumber": "MMC-1"}""");
        signIn("doctor@example.com", PASSWORD).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"))
                .andExpect(jsonPath("$.message").value(containsString("pending")));

        String admin = tokenOf("admin@mediconnect.local", ADMIN_PASSWORD);
        send(post("/api/users/" + id + "/approve"), admin, "{\"consultationFee\": 300}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ACTIVE"));
        assertEquals(List.of(new DoctorApprovedEvent((long) id, "Cardiology", "MBBS", "MMC-1",
                new BigDecimal("300"))),
                doctorModule.received.stream().filter(event -> event.doctorId() == id).toList());
        send(post("/api/users/" + id + "/approve"), admin, "{}").andExpect(status().isConflict());

        String doctor = tokenOf("doctor@example.com", PASSWORD);
        send(get("/api/users/me"), doctor, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Test Doctor"));
        send(get("/api/users"), doctor, null).andExpect(status().isForbidden());

        send(post("/api/users/" + id + "/deactivate"), admin, null).andExpect(status().isNoContent());
        send(get("/api/users/me"), doctor, null).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @Test
    void aPatientResetsAForgottenPassword(CapturedOutput log) throws Exception {
        register("""
                {"name": "Test Patient", "email": "patient@example.com", "password": "test-password-1",
                 "contactNumber": "0123456789", "role": "PATIENT", "dateOfBirth": "2000-01-31",
                 "gender": "FEMALE"}""");

        send(post("/api/auth/forgot-password"), null, "{\"email\": \"patient@example.com\"}")
                .andExpect(status().isOk());
        String resetToken = waitForLinkIn(log);
        send(post("/api/auth/reset-password"), null, """
                {"token": "%s", "newPassword": "new-password-1", "confirmPassword": "new-password-1"}"""
                .formatted(resetToken)).andExpect(status().isNoContent());

        signIn("patient@example.com", PASSWORD).andExpect(status().isUnauthorized());
        signIn("patient@example.com", "new-password-1").andExpect(status().isOk());
    }

    /** Without a mail server, the link is in the log. The email goes out in the background. */
    private static String waitForLinkIn(CapturedOutput log) throws InterruptedException {
        return waitForLinksIn(log, 1).get(0);
    }

    private static List<String> waitForLinksIn(CapturedOutput log, int howMany) throws InterruptedException {
        for (int i = 0; i < 100; i++) {
            List<String> links = Pattern.compile("#token=(\\S+)").matcher(log.getOut()).results()
                    .map(link -> link.group(1)).toList();
            if (links.size() >= howMany) {
                return links;
            }
            Thread.sleep(50);
        }
        throw new AssertionError("The log does not have " + howMany + " links");
    }

    /** On MySQL, because it handles requests that come together differently from the database in memory. */
    @Test
    void requestsAtTheSameMomentCannotBothSucceed(CapturedOutput log) throws Exception {
        String registration = """
                {"name": "Test Race", "email": "race@example.com", "password": "test-password-1",
                 "contactNumber": "0123456789", "role": "DOCTOR", "specialization": "Cardiology",
                 "qualification": "MBBS", "licenceNumber": "MMC-2"}""";
        assertEquals(Map.of(201, 1L, 409, 5L),
                sixAtTheSameMoment(() -> send(post("/api/auth/register"), null, registration)));

        String admin = tokenOf("admin@mediconnect.local", ADMIN_PASSWORD);
        int id = JsonPath.read(send(get("/api/users").param("search", "race@example.com"), admin, null)
                .andReturn().getResponse().getContentAsString(), "$[0].id");
        assertEquals(Map.of(200, 1L, 409, 5L),
                sixAtTheSameMoment(() -> send(post("/api/users/" + id + "/approve"), admin, "{}")));
        assertEquals(1, doctorModule.received.stream().filter(event -> event.doctorId() == id).count());

        send(post("/api/auth/forgot-password"), null, "{\"email\": \"race@example.com\"}");
        String reset = """
                {"token": "%s", "newPassword": "new-password-1", "confirmPassword": "new-password-1"}"""
                .formatted(waitForLinkIn(log));
        assertEquals(Map.of(204, 1L, 400, 5L),
                sixAtTheSameMoment(() -> send(post("/api/auth/reset-password"), null, reset)));
    }

    /** Without an index on user_id, MySQL locks the links of everyone, and some of these requests fail. */
    @Test
    void differentPeopleCanResetTheirPasswordsAtTheSameMoment(CapturedOutput log) throws Exception {
        for (int i = 0; i < 6; i++) {
            register("""
                    {"name": "Test Patient", "email": "reset%d@example.com", "password": "test-password-1",
                     "contactNumber": "0123456789", "role": "PATIENT", "dateOfBirth": "2000-01-31",
                     "gender": "FEMALE"}""".formatted(i));
            signIn("reset" + i + "@example.com", PASSWORD).andExpect(status().isOk());
            send(post("/api/auth/forgot-password"), null, "{\"email\": \"reset%d@example.com\"}".formatted(i));
        }

        List<Callable<ResultActions>> resets = waitForLinksIn(log, 6).stream()
                .<Callable<ResultActions>>map(token -> () -> send(post("/api/auth/reset-password"), null, """
                        {"token": "%s", "newPassword": "new-password-1", "confirmPassword": "new-password-1"}"""
                        .formatted(token)))
                .toList();
        assertEquals(Map.of(204, 6L), atTheSameMoment(resets));
    }

    private static Map<Integer, Long> sixAtTheSameMoment(Callable<ResultActions> request) throws Exception {
        return atTheSameMoment(Collections.nCopies(6, request));
    }

    /** Returns how many requests got each status. */
    private static Map<Integer, Long> atTheSameMoment(List<Callable<ResultActions>> allRequests) throws Exception {
        ExecutorService threads = Executors.newFixedThreadPool(allRequests.size());
        try {
            CyclicBarrier start = new CyclicBarrier(allRequests.size());
            List<Callable<Integer>> requests = allRequests.stream().<Callable<Integer>>map(request -> () -> {
                start.await();
                return request.call().andReturn().getResponse().getStatus();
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

    /** The OSGi version makes them as text. With MySQL's own "enum", a new status would not fit later. */
    @Test
    void rolesAndStatusesAreSavedAsText() {
        assertEquals(List.of("varchar", "varchar", "varchar"), database.queryForList("""
                SELECT data_type FROM information_schema.columns
                WHERE table_schema = DATABASE() AND table_name = 'user_account'
                  AND column_name IN ('role', 'status', 'gender')""", String.class));
    }

    @Test
    void errorsUseTheAgreedFormat() throws Exception {
        send(get("/api/users/me"), null, null).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        send(post("/api/auth/sign-in"), null, "{").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION"));
        send(get("/api/auth/sign-in"), null, null).andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"));
        String admin = tokenOf("admin@mediconnect.local", ADMIN_PASSWORD);
        send(post("/api/users/abc/deactivate"), admin, null).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION"));
        send(post("/api/users/999999/deactivate"), admin, null).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void swaggerCanSendTheToken() throws Exception {
        String description = web.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertEquals("bearer", JsonPath.read(description, "$.components.securitySchemes.token.scheme"));
        assertEquals(1, JsonPath.<List<Object>>read(description, "$.security").size());
        assertTrue(description.contains("/api/users/me"));
    }
}
