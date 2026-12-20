package com.mediconnect.spring.doctor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.List;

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
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** Checks the addresses with fake services. Each role has a token, such as "admin-token". */
class DoctorControllerTest {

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
    private final MockMvc web = MockMvcBuilders.standaloneSetup(new DoctorController(doctors, auth)).build();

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

    private ResultActions as(String role, String method, String path, String json) throws Exception {
        return send("Bearer " + role + "-token", method, path, json);
    }

    private ResultActions send(String header, String method, String path, String json) throws Exception {
        String address = "/api/doctors" + (path == null ? "" : path);
        return web.perform(request(HttpMethod.valueOf(method), address).header("Authorization", header)
                .contentType(MediaType.APPLICATION_JSON).content(json == null ? "" : json));
    }

    @Test
    void theListDependsOnWhoAsks() throws Exception {
        when(doctors.listDoctors(false)).thenReturn(List.of(doctor(7, "Active")));
        when(doctors.listDoctors(true)).thenReturn(List.of(doctor(7, "Active"), doctor(8, "Removed")));

        as("patient", "GET", "", null).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
        as("admin", "GET", "", null).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void aPatientSearchesAndOpensAProfile() throws Exception {
        when(doctors.listSpecializations()).thenReturn(List.of("Cardiology"));
        when(doctors.searchBySpecialization("Ear & Nose")).thenReturn(List.of(doctor(7, "Dr Tan")));
        when(doctors.getDoctorProfile(7L)).thenReturn(new DoctorProfileDto(7L, "Dr Tan", "Cardiology", "MBBS",
                new BigDecimal("250.00"), List.of(SAVED_HOURS)));

        as("patient", "GET", "/specializations", null).andExpect(jsonPath("$[0]").value("Cardiology"));
        web.perform(get("/api/doctors").param("specialization", "Ear & Nose")
                .header("Authorization", "Bearer patient-token"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].name").value("Dr Tan"));
        as("patient", "GET", "/7/profile", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.workingHours[0].day").value("MONDAY"));
    }

    @Test
    void aDoctorChangesOnlyTheirOwnHours() throws Exception {
        when(doctors.getWorkingHours(DOCTOR_ID)).thenReturn(List.of(SAVED_HOURS));
        when(doctors.addWorkingHours(DOCTOR_ID, HOURS)).thenReturn(SAVED_HOURS);
        when(doctors.updateWorkingHours(DOCTOR_ID, 3L, HOURS)).thenReturn(SAVED_HOURS);
        String json = "{\"doctorId\": 1, \"day\": \"MONDAY\", \"startTime\": \"09:00\", \"endTime\": \"12:00\"}";

        as("doctor", "GET", "/me/working-hours", null).andExpect(jsonPath("$[0].id").value(3));
        as("doctor", "POST", "/me/working-hours", json).andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(3));
        as("doctor", "PUT", "/me/working-hours/3", json).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(3));
        as("doctor", "DELETE", "/me/working-hours/3", null).andExpect(status().isNoContent());

        verify(doctors).removeWorkingHours(DOCTOR_ID, 3L);
    }

    @Test
    void aDoctorChangesOnlyTheirOwnLeave() throws Exception {
        when(doctors.listLeaves(DOCTOR_ID)).thenReturn(List.of(SAVED_LEAVE));
        when(doctors.blockLeave(DOCTOR_ID, LEAVE)).thenReturn(SAVED_LEAVE);

        as("doctor", "GET", "/me/leaves", null).andExpect(jsonPath("$[0].reason").value("Holiday"));
        as("doctor", "POST", "/me/leaves", """
                {"doctorId": 1, "startDate": "2030-01-07", "endDate": "2030-01-09", "reason": "Holiday"}""")
                .andExpect(status().isCreated()).andExpect(jsonPath("$.id").value(4));
        as("doctor", "DELETE", "/me/leaves/4", null).andExpect(status().isNoContent());

        verify(doctors).cancelLeave(DOCTOR_ID, 4L);
    }

    @Test
    void anAdminManagesDoctors() throws Exception {
        when(doctors.addDoctor(any())).thenReturn(doctor(9, "New"));
        when(doctors.getDoctor(9L)).thenReturn(doctor(9, "New"));
        when(doctors.updateDoctor(eq(9L), any())).thenReturn(doctor(9, "Changed"));

        as("admin", "POST", "", """
                {"name": "New", "email": "n@example.com", "contactNumber": "0123456789",
                 "specialization": "Cardiology", "qualification": "MBBS", "licenceNumber": "MMC-1",
                 "consultationFee": 250.50}""").andExpect(status().isCreated())
                .andExpect(jsonPath("$.doctorId").value(9));
        as("admin", "GET", "/9", null).andExpect(status().isOk()).andExpect(jsonPath("$.name").value("New"));
        as("admin", "PUT", "/9", """
                {"specialization": "Neurology", "qualification": "MBBS", "licenceNumber": "MMC-1",
                 "consultationFee": 300}""").andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Changed"));
        as("admin", "DELETE", "/9", null).andExpect(status().isNoContent());

        verify(doctors).addDoctor(new AddDoctorRequest("New", "n@example.com", "0123456789", "Cardiology", "MBBS",
                "MMC-1", new BigDecimal("250.50")));
        verify(doctors).updateDoctor(9L, new UpdateDoctorRequest("Neurology", "MBBS", "MMC-1", new BigDecimal("300")));
        verify(doctors).removeDoctor(9L, ADMIN_ID);
    }

    private static void assertRefused(ErrorCode code, Executable request) {
        MediConnectException e = assertInstanceOf(MediConnectException.class,
                assertThrows(Exception.class, request).getCause());
        assertEquals(code, e.getCode());
    }

    /** Every address, with the roles that may not use it. */
    @ParameterizedTest
    @CsvSource({"GET,,doctor", "GET,/specializations,doctor", "GET,/7/profile,doctor", "GET,/7,patient doctor",
            "POST,,patient doctor", "PUT,/7,patient doctor", "DELETE,/7,patient doctor",
            "GET,/me/working-hours,patient admin", "POST,/me/working-hours,patient admin",
            "PUT,/me/working-hours/3,patient admin", "DELETE,/me/working-hours/3,patient admin",
            "GET,/me/leaves,patient admin", "POST,/me/leaves,patient admin", "DELETE,/me/leaves/4,patient admin"})
    void everyAddressChecksWhoIsAsking(String method, String path, String refusedRoles) {
        for (String role : refusedRoles.split(" ")) {
            assertRefused(ErrorCode.FORBIDDEN, () -> as(role, method, path, "{}"));
        }
        for (String header : List.of("", "Bearer ", "Basic abc")) {
            assertRefused(ErrorCode.UNAUTHENTICATED, () -> send(header, method, path, "{}"));
        }
        verifyNoInteractions(doctors);
    }
}
