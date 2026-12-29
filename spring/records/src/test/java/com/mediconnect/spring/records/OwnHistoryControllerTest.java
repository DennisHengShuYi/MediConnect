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

import java.time.LocalDateTime;
import java.util.List;

import com.mediconnect.api.ErrorCode;
import com.mediconnect.api.IAuthService;
import com.mediconnect.api.IMedicalRecordService;
import com.mediconnect.api.MediConnectException;
import com.mediconnect.api.dto.AllergyDto;
import com.mediconnect.api.dto.AllergySeverity;
import com.mediconnect.api.dto.ConsultationRecordDto;
import com.mediconnect.api.dto.CurrentUser;
import com.mediconnect.api.dto.MedicalHistoryDto;
import com.mediconnect.api.dto.Role;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** UC4.2 address, with fake services. "patient-token" is a patient, and "doctor-token" is a doctor. */
class OwnHistoryControllerTest {

    private static final long PATIENT_ID = 5;

    private final IMedicalRecordService records = mock(IMedicalRecordService.class);
    private final IAuthService auth = mock(IAuthService.class);
    private final MockMvc web = MockMvcBuilders.standaloneSetup(new RecordController(records, auth)).build();

    @BeforeEach
    void knowTwoPeople() {
        when(auth.requireRole("patient-token", Role.PATIENT))
                .thenReturn(new CurrentUser(PATIENT_ID, "Test Patient", Role.PATIENT));
        when(auth.requireRole("doctor-token", Role.PATIENT))
                .thenThrow(new MediConnectException(ErrorCode.FORBIDDEN, "You are not allowed to do this."));
    }

    @Test
    void aPatientSeesTheirOwnHistory() throws Exception {
        when(records.getOwnHistory(PATIENT_ID)).thenReturn(new MedicalHistoryDto(PATIENT_ID, "Test Patient",
                List.of(new AllergyDto(1L, "Penicillin", AllergySeverity.SEVERE)),
                List.of(new ConsultationRecordDto(2L, 100L, 7L, "Dr Test", LocalDateTime.of(2026, 12, 1, 10, 30),
                        "Rest and fluids", null))));

        web.perform(get("/api/records/me").header("Authorization", "Bearer patient-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.patientName").value("Test Patient"))
                .andExpect(jsonPath("$.allergies[0].name").value("Penicillin"))
                .andExpect(jsonPath("$.records[0].notes").value("Rest and fluids"));

        verify(records).getOwnHistory(PATIENT_ID);
    }

    @Test
    void aDoctorCannotUseTheOwnHistoryAddress() {
        MediConnectException e = assertInstanceOf(MediConnectException.class, assertThrows(Exception.class,
                () -> web.perform(get("/api/records/me").header("Authorization", "Bearer doctor-token"))).getCause());

        assertEquals(ErrorCode.FORBIDDEN, e.getCode());
        verifyNoInteractions(records);
    }
}
