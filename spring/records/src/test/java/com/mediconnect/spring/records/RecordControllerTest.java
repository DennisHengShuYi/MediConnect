package com.mediconnect.spring.records;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;

import com.mediconnect.api.ErrorCode;
import com.mediconnect.api.IAuthService;
import com.mediconnect.api.IMedicalRecordService;
import com.mediconnect.api.MediConnectException;
import com.mediconnect.api.dto.ConsultationRecordDto;
import com.mediconnect.api.dto.CurrentUser;
import com.mediconnect.api.dto.Role;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** Checks the addresses with fake services. "doctor-token" is a doctor, and "patient-token" is a patient. */
class RecordControllerTest {

    private static final long DOCTOR_ID = 7;

    private final IMedicalRecordService records = mock(IMedicalRecordService.class);
    private final IAuthService auth = mock(IAuthService.class);
    private final MockMvc web = MockMvcBuilders.standaloneSetup(new RecordController(records, auth)).build();

    private final ConsultationRecordDto consultation = new ConsultationRecordDto(1L, 100L, DOCTOR_ID, "Test Doctor",
            LocalDateTime.of(2026, 12, 1, 10, 30), "Rest and fluids", null);

    @BeforeEach
    void knowTwoPeople() {
        when(auth.requireRole("doctor-token", Role.DOCTOR))
                .thenReturn(new CurrentUser(DOCTOR_ID, "Test Doctor", Role.DOCTOR));
        when(auth.requireRole("patient-token", Role.DOCTOR))
                .thenThrow(new MediConnectException(ErrorCode.FORBIDDEN, "You are not allowed to do this."));
    }

    private static MockHttpServletRequestBuilder as(String token, MockHttpServletRequestBuilder request) {
        return request.header("Authorization", "Bearer " + token);
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String json) {
        return request.contentType(MediaType.APPLICATION_JSON).content(json);
    }

    @Test
    void aDoctorCanAddNotes() throws Exception {
        when(records.addNotes(DOCTOR_ID, 100L, "Rest and fluids")).thenReturn(consultation);

        web.perform(json(as("doctor-token", post("/api/records")), """
                {"appointmentId": 100, "notes": "Rest and fluids"}"""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.notes").value("Rest and fluids"));

        verify(records).addNotes(DOCTOR_ID, 100L, "Rest and fluids");
    }

    @Test
    void theDoctorComesFromTheTokenAndNotFromTheBody() throws Exception {
        when(records.addNotes(DOCTOR_ID, 100L, "Rest and fluids")).thenReturn(consultation);

        web.perform(json(as("doctor-token", post("/api/records")), """
                {"doctorId": 99, "appointmentId": 100, "notes": "Rest and fluids"}"""))
                .andExpect(status().isCreated());

        verify(records).addNotes(DOCTOR_ID, 100L, "Rest and fluids");
    }

    @Test
    void aDoctorCanUpdateNotes() throws Exception {
        when(records.updateNotes(DOCTOR_ID, 1L, "Corrected")).thenReturn(consultation);

        web.perform(json(as("doctor-token", put("/api/records/1/notes")), """
                {"notes": "Corrected"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1));

        verify(records).updateNotes(DOCTOR_ID, 1L, "Corrected");
    }

    @ParameterizedTest
    @ValueSource(strings = {"POST", "PUT"})
    void aPatientCannotUseTheNotesAddresses(String method) {
        MockHttpServletRequestBuilder request = method.equals("POST")
                ? json(post("/api/records"), "{\"appointmentId\": 100, \"notes\": \"Notes\"}")
                : json(put("/api/records/1/notes"), "{\"notes\": \"Notes\"}");

        MediConnectException e = assertInstanceOf(MediConnectException.class,
                assertThrows(Exception.class, () -> web.perform(as("patient-token", request))).getCause());

        assertEquals(ErrorCode.FORBIDDEN, e.getCode());
        verifyNoInteractions(records);
    }

    @Test
    void aDoctorCanRecordDiagnosis() throws Exception {
        ConsultationRecordDto diagnosed = new ConsultationRecordDto(1L, 100L, DOCTOR_ID, "Test Doctor",
                LocalDateTime.of(2026, 12, 1, 10, 30), "Rest and fluids", "Viral pharyngitis");
        when(records.recordDiagnosis(DOCTOR_ID, 1L, "Viral pharyngitis")).thenReturn(diagnosed);

        web.perform(json(as("doctor-token", put("/api/records/1/diagnosis")), """
                {"diagnosis": "Viral pharyngitis"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.diagnosis").value("Viral pharyngitis"));

        verify(records).recordDiagnosis(DOCTOR_ID, 1L, "Viral pharyngitis");
    }

    @Test
    void aPatientCannotRecordDiagnosis() {
        MediConnectException e = assertInstanceOf(MediConnectException.class,
                assertThrows(Exception.class, () -> web.perform(
                        json(as("patient-token", put("/api/records/1/diagnosis")),
                                "{\"diagnosis\": \"Viral pharyngitis\"}"))).getCause());

        assertEquals(ErrorCode.FORBIDDEN, e.getCode());
        verifyNoInteractions(records);
    }

}
