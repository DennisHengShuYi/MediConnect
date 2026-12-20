package com.mediconnect.osgi.doctor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import com.mediconnect.api.ErrorCode;
import com.mediconnect.api.IAuthService;
import com.mediconnect.api.IDoctorService;
import com.mediconnect.api.MediConnectException;
import com.mediconnect.api.dto.AddDoctorRequest;
import com.mediconnect.api.dto.CurrentUser;
import com.mediconnect.api.dto.DoctorDto;
import com.mediconnect.api.dto.DoctorProfileDto;
import com.mediconnect.api.dto.LeaveDto;
import com.mediconnect.api.dto.LeaveRequest;
import com.mediconnect.api.dto.Role;
import com.mediconnect.api.dto.UpdateDoctorRequest;
import com.mediconnect.api.dto.WorkingHoursDto;
import com.mediconnect.api.dto.WorkingHoursRequest;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Checks the addresses with fake services. Each role has a token, such as "admin-token". */
class DoctorServletTest extends ServletTestBase {

    private static final long ADMIN_ID = 1;
    private static final long DOCTOR_ID = 5;
    private static final WorkingHoursRequest HOURS =
            new WorkingHoursRequest(DayOfWeek.MONDAY, LocalTime.of(9, 0), LocalTime.of(12, 0));
    private static final WorkingHoursDto SAVED_HOURS =
            new WorkingHoursDto(3L, HOURS.day(), HOURS.startTime(), HOURS.endTime());
    private static final LeaveRequest LEAVE =
            new LeaveRequest(LocalDate.of(2030, 1, 7), LocalDate.of(2030, 1, 9), "Holiday");
    private static final LeaveDto SAVED_LEAVE =
            new LeaveDto(4L, LEAVE.startDate(), LEAVE.endDate(), LEAVE.reason());

    private final IDoctorService doctors = mock(IDoctorService.class);
    private final IAuthService auth = mock(IAuthService.class);
    private final DoctorServlet servlet = new DoctorServlet(doctors, auth);

    @BeforeEach
    void knowOnePersonOfEachRole() {
        when(auth.requireRole(any(), any(Role[].class))).thenAnswer(call -> {
            Role role = Role.valueOf(call.<String>getArgument(0).replace("-token", "").toUpperCase());
            if (!Arrays.asList(call.getArguments()).contains(role)) {
                throw new MediConnectException(ErrorCode.FORBIDDEN, "You are not allowed to do this.");
            }
            return new CurrentUser(role == Role.ADMIN ? ADMIN_ID : DOCTOR_ID, "Test", role);
        });
    }

    private static DoctorDto doctor(long id, String name) {
        return new DoctorDto(id, name, "Cardiology", "MBBS", "MMC-1", new BigDecimal("250.00"), true);
    }

    private Answer as(String role, String method, String path, String json) throws Exception {
        return send(servlet, method, path, "Bearer " + role + "-token", json, Map.of());
    }

    @Test
    void theListDependsOnWhoAsks() throws Exception {
        when(doctors.listDoctors(false)).thenReturn(List.of(doctor(7, "Active")));
        when(doctors.listDoctors(true)).thenReturn(List.of(doctor(7, "Active"), doctor(8, "Removed")));

        assertEquals(1, as("patient", "GET", null, null).json().size());
        assertEquals(2, as("admin", "GET", "/", null).json().size());
    }

    @Test
    void aPatientSearchesAndOpensAProfile() throws Exception {
        when(doctors.listSpecializations()).thenReturn(List.of("Cardiology"));
        when(doctors.searchBySpecialization("Ear & Nose")).thenReturn(List.of(doctor(7, "Dr Tan")));
        when(doctors.getDoctorProfile(7L)).thenReturn(new DoctorProfileDto(7L, "Dr Tan", "Cardiology", "MBBS",
                new BigDecimal("250.00"), List.of(SAVED_HOURS)));

        assertEquals("Cardiology", as("patient", "GET", "/specializations", null).json().get(0).asText());
        Answer found = send(servlet, "GET", null, "Bearer patient-token", null,
                Map.of("specialization", "Ear & Nose"));
        assertEquals("Dr Tan", found.json().get(0).get("name").asText());
        Answer profile = as("patient", "GET", "/7/profile", null);
        assertEquals(200, profile.status());
        assertEquals("MONDAY", profile.json().get("workingHours").get(0).get("day").asText());
    }

    @Test
    void aDoctorChangesOnlyTheirOwnHours() throws Exception {
        when(doctors.getWorkingHours(DOCTOR_ID)).thenReturn(List.of(SAVED_HOURS));
        when(doctors.addWorkingHours(DOCTOR_ID, HOURS)).thenReturn(SAVED_HOURS);
        when(doctors.updateWorkingHours(DOCTOR_ID, 3L, HOURS)).thenReturn(SAVED_HOURS);
        String json = "{\"doctorId\": 1, \"day\": \"MONDAY\", \"startTime\": \"09:00\", \"endTime\": \"12:00\"}";

        assertEquals(3, as("doctor", "GET", "/me/working-hours", null).json().get(0).get("id").asInt());
        Answer added = as("doctor", "POST", "/me/working-hours", json);
        assertEquals(201, added.status());
        assertEquals("09:00:00", added.json().get("startTime").asText());
        assertEquals(200, as("doctor", "PUT", "/me/working-hours/3", json).status());
        assertEquals(204, as("doctor", "DELETE", "/me/working-hours/3", null).status());

        verify(doctors).removeWorkingHours(DOCTOR_ID, 3L);
    }

    @Test
    void aDoctorChangesOnlyTheirOwnLeave() throws Exception {
        when(doctors.listLeaves(DOCTOR_ID)).thenReturn(List.of(SAVED_LEAVE));
        when(doctors.blockLeave(DOCTOR_ID, LEAVE)).thenReturn(SAVED_LEAVE);

        assertEquals("Holiday", as("doctor", "GET", "/me/leaves", null).json().get(0).get("reason").asText());
        Answer blocked = as("doctor", "POST", "/me/leaves", """
                {"doctorId": 1, "startDate": "2030-01-07", "endDate": "2030-01-09", "reason": "Holiday"}""");
        assertEquals(201, blocked.status());
        assertEquals("2030-01-07", blocked.json().get("startDate").asText());
        assertEquals(204, as("doctor", "DELETE", "/me/leaves/4", null).status());

        verify(doctors).cancelLeave(DOCTOR_ID, 4L);
    }

    @Test
    void anAdminManagesDoctors() throws Exception {
        when(doctors.addDoctor(any())).thenReturn(doctor(9, "New"));
        when(doctors.getDoctor(9L)).thenReturn(doctor(9, "New"));
        when(doctors.updateDoctor(eq(9L), any())).thenReturn(doctor(9, "Changed"));

        Answer added = as("admin", "POST", null, """
                {"name": "New", "email": "n@example.com", "contactNumber": "0123456789",
                 "specialization": "Cardiology", "qualification": "MBBS", "licenceNumber": "MMC-1",
                 "consultationFee": 250.50}""");
        assertEquals(201, added.status());
        assertEquals(9, added.json().get("doctorId").asInt());
        assertEquals("New", as("admin", "GET", "/9", null).json().get("name").asText());
        assertEquals("Changed", as("admin", "PUT", "/9", """
                {"specialization": "Neurology", "qualification": "MBBS", "licenceNumber": "MMC-1",
                 "consultationFee": 300}""").json().get("name").asText());
        assertEquals(204, as("admin", "DELETE", "/9", null).status());

        verify(doctors).addDoctor(new AddDoctorRequest("New", "n@example.com", "0123456789", "Cardiology", "MBBS",
                "MMC-1", new BigDecimal("250.50")));
        verify(doctors).updateDoctor(9L, new UpdateDoctorRequest("Neurology", "MBBS", "MMC-1", new BigDecimal("300")));
        verify(doctors).removeDoctor(9L, ADMIN_ID);
    }

    /** Every address, with the roles that may not use it. */
    @ParameterizedTest
    @CsvSource({"GET,,doctor", "GET,/specializations,doctor", "GET,/7/profile,doctor", "GET,/7,patient doctor",
            "POST,,patient doctor", "PUT,/7,patient doctor", "DELETE,/7,patient doctor",
            "GET,/me/working-hours,patient admin", "POST,/me/working-hours,patient admin",
            "PUT,/me/working-hours/3,patient admin", "DELETE,/me/working-hours/3,patient admin",
            "GET,/me/leaves,patient admin", "POST,/me/leaves,patient admin", "DELETE,/me/leaves/4,patient admin"})
    void everyAddressChecksWhoIsAsking(String method, String path, String refusedRoles)
            throws Exception {
        for (String role : refusedRoles.split(" ")) {
            as(role, method, path, "{}").assertError(403, "FORBIDDEN");
        }
        for (String header : List.of("", "Bearer ", "Basic abc")) {
            send(servlet, method, path, header, "{}", Map.of()).assertError(401, "UNAUTHENTICATED");
        }
        verifyNoInteractions(doctors);
    }

    @ParameterizedTest
    @CsvSource({"GET,/7/unknown", "GET,/7/profile/now", "POST,/7", "POST,/me/unknown", "PUT,", "PUT,/7/profile",
            "DELETE,", "DELETE,/me/working-hours"})
    void unknownAddressesAnswer404(String method, String path) throws Exception {
        as("admin", method, path, "{}").assertError(404, "NOT_FOUND");

        verifyNoInteractions(doctors);
    }

    @Test
    void aWrongIdOrABrokenRequestIsRefused() throws Exception {
        as("admin", "GET", "/abc", null).assertError(400, "VALIDATION");
        as("patient", "GET", "/0/profile", null).assertError(400, "VALIDATION");
        as("admin", "POST", null, "{").assertError(400, "VALIDATION");
        as("doctor", "POST", "/me/working-hours", "{\"day\": \"Someday\"}").assertError(400, "VALIDATION");
        as("doctor", "POST", "/me/leaves", "{\"startDate\": \"tomorrow\"}").assertError(400, "VALIDATION");

        verifyNoInteractions(doctors);
    }
}
