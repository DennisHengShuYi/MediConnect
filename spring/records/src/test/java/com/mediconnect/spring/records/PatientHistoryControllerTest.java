package com.mediconnect.spring.records;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import com.mediconnect.api.ErrorCode;
import com.mediconnect.api.IAuthService;
import com.mediconnect.api.IMedicalRecordService;
import com.mediconnect.api.MediConnectException;
import com.mediconnect.api.dto.AllergyDto;
import com.mediconnect.api.dto.AllergySeverity;
import com.mediconnect.api.dto.CurrentUser;
import com.mediconnect.api.dto.MedicalHistoryDto;
import com.mediconnect.api.dto.Role;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** UC4.6 address, with fake services. "doctor-token" is a doctor, and "patient-token" is a patient. */
class PatientHistoryControllerTest {

    private static final long DOCTOR_ID = 7;

    private final IMedicalRecordService records = mock(IMedicalRecordService.class);
    private final IAuthService auth = mock(IAuthService.class);
    private final MockMvc web = MockMvcBuilders.standaloneSetup(new RecordController(records, auth)).build();

    @BeforeEach
    void knowTwoPeople() {
        when(auth.requireRole("doctor-token", Role.DOCTOR))
                .thenReturn(new CurrentUser(DOCTOR_ID, "Test Doctor", Role.DOCTOR));
        when(auth.requireRole("patient-token", Role.DOCTOR))
                .thenThrow(new MediConnectException(ErrorCode.FORBIDDEN, "You are not allowed to do this."));
    }

    @Test
    void aDoctorSeesThePatientHistory() throws Exception {
        when(records.getPatientHistory(DOCTOR_ID, 20L)).thenReturn(new MedicalHistoryDto(20L, "Test Patient",
                List.of(new AllergyDto(1L, "Penicillin", AllergySeverity.SEVERE)), List.of()));

        web.perform(get("/api/records/patient/20").header("Authorization", "Bearer doctor-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.patientName").value("Test Patient"))
                .andExpect(jsonPath("$.allergies[0].name").value("Penicillin"));

        verify(records).getPatientHistory(DOCTOR_ID, 20L);
    }

    @Test
    void aPatientCannotUseTheDoctorAddress() {
        MediConnectException e = assertInstanceOf(MediConnectException.class, assertThrows(Exception.class,
                () -> web.perform(get("/api/records/patient/20").header("Authorization", "Bearer patient-token")))
                .getCause());

        assertEquals(ErrorCode.FORBIDDEN, e.getCode());
        verifyNoInteractions(records);
    }

    @Test
    void passesOnWhatTheServiceRefuses() {
        when(records.getPatientHistory(DOCTOR_ID, 21L))
                .thenThrow(new MediConnectException(ErrorCode.FORBIDDEN, "You do not have an appointment with this patient."));

        MediConnectException e = assertInstanceOf(MediConnectException.class, assertThrows(Exception.class,
                () -> web.perform(get("/api/records/patient/21").header("Authorization", "Bearer doctor-token")))
                .getCause());

        assertEquals(ErrorCode.FORBIDDEN, e.getCode());
    }
}
