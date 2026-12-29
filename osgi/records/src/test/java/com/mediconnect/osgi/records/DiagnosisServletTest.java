package com.mediconnect.osgi.records;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.Map;

import com.mediconnect.api.ErrorCode;
import com.mediconnect.api.IAuthService;
import com.mediconnect.api.IMedicalRecordService;
import com.mediconnect.api.MediConnectException;
import com.mediconnect.api.dto.ConsultationRecordDto;
import com.mediconnect.api.dto.CurrentUser;
import com.mediconnect.api.dto.Role;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** UC4.5 address, with fake services. "doctor-token" is a doctor, and "patient-token" is a patient. */
class DiagnosisServletTest extends ServletTestBase {

    private static final String DOCTOR = "Bearer doctor-token";
    private static final String PATIENT = "Bearer patient-token";
    private static final long DOCTOR_ID = 7;
    private static final String BODY = "{\"diagnosis\": \"Viral pharyngitis\"}";

    private final IMedicalRecordService records = mock(IMedicalRecordService.class);
    private final IAuthService auth = mock(IAuthService.class);
    private final RecordServlet servlet = new RecordServlet(records, auth);

    @BeforeEach
    void knowTwoPeople() {
        when(auth.requireRole("doctor-token", Role.DOCTOR))
                .thenReturn(new CurrentUser(DOCTOR_ID, "Test Doctor", Role.DOCTOR));
        when(auth.requireRole("patient-token", Role.DOCTOR))
                .thenThrow(new MediConnectException(ErrorCode.FORBIDDEN, "You are not allowed to do this."));
    }

    private Answer put(String path, String authorization, String json) throws Exception {
        return send(servlet, "PUT", path, authorization, json, Map.of());
    }

    @Test
    void aDoctorCanRecordTheDiagnosis() throws Exception {
        when(records.recordDiagnosis(DOCTOR_ID, 1L, "Viral pharyngitis")).thenReturn(new ConsultationRecordDto(1L,
                100L, DOCTOR_ID, "Test Doctor", LocalDateTime.of(2026, 12, 1, 10, 30), "Rest and fluids",
                "Viral pharyngitis"));

        Answer answer = put("/1/diagnosis", DOCTOR, BODY);

        assertEquals(200, answer.status());
        assertEquals("Viral pharyngitis", answer.json().get("diagnosis").asText());
        verify(records).recordDiagnosis(DOCTOR_ID, 1L, "Viral pharyngitis");
    }

    @Test
    void theNotesAddressStillWorks() throws Exception {
        when(records.updateNotes(DOCTOR_ID, 1L, "Corrected")).thenReturn(new ConsultationRecordDto(1L, 100L,
                DOCTOR_ID, "Test Doctor", LocalDateTime.of(2026, 12, 1, 10, 30), "Corrected", null));

        assertEquals(200, put("/1/notes", DOCTOR, "{\"notes\": \"Corrected\"}").status());
        verify(records).updateNotes(DOCTOR_ID, 1L, "Corrected");
    }

    @Test
    void passesOnWhatTheServiceRefuses() throws Exception {
        when(records.recordDiagnosis(DOCTOR_ID, 1L, "Viral pharyngitis"))
                .thenThrow(new MediConnectException(ErrorCode.FORBIDDEN, "This is not your record."));

        put("/1/diagnosis", DOCTOR, BODY).assertError(403, "FORBIDDEN");
    }

    @Test
    void rejectsAWrongAddress() throws Exception {
        put("/abc/diagnosis", DOCTOR, BODY).assertError(400, "VALIDATION");
        put("/1/prescription", DOCTOR, BODY).assertError(404, "NOT_FOUND");
        put("/diagnosis", DOCTOR, BODY).assertError(404, "NOT_FOUND");

        verifyNoInteractions(records);
    }

    @Test
    void aPatientCannotRecordADiagnosis() throws Exception {
        put("/1/diagnosis", PATIENT, BODY).assertError(403, "FORBIDDEN");

        verifyNoInteractions(records);
    }

    @Test
    void needsABearerToken() throws Exception {
        for (String header : new String[] {null, "", "Bearer", "Bearer ", "Basic abc", "abc"}) {
            put("/1/diagnosis", header, BODY).assertError(401, "UNAUTHENTICATED");
        }

        verifyNoInteractions(records, auth);
    }
}
