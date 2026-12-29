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

/** Checks the record addresses with fake services. "doctor-token" is a doctor, "patient-token" is a patient. */
class RecordServletTest extends ServletTestBase {

    private static final String DOCTOR = "Bearer doctor-token";
    private static final String PATIENT = "Bearer patient-token";
    private static final long DOCTOR_ID = 7;

    private final IMedicalRecordService records = mock(IMedicalRecordService.class);
    private final IAuthService auth = mock(IAuthService.class);
    private final RecordServlet servlet = new RecordServlet(records, auth);

    private final ConsultationRecordDto consultation = new ConsultationRecordDto(1L, 100L, DOCTOR_ID, "Test Doctor",
            LocalDateTime.of(2026, 12, 1, 10, 30), "Rest and fluids", null);

    @BeforeEach
    void knowTwoPeople() {
        when(auth.requireRole("doctor-token", Role.DOCTOR))
                .thenReturn(new CurrentUser(DOCTOR_ID, "Test Doctor", Role.DOCTOR));
        when(auth.requireRole("patient-token", Role.DOCTOR))
                .thenThrow(new MediConnectException(ErrorCode.FORBIDDEN, "You are not allowed to do this."));
    }

    private Answer send(String method, String path, String authorization, String json) throws Exception {
        return send(servlet, method, path, authorization, json, Map.of());
    }

    @Test
    void aDoctorCanAddNotes() throws Exception {
        when(records.addNotes(DOCTOR_ID, 100L, "Rest and fluids")).thenReturn(consultation);

        Answer answer = send("POST", null, DOCTOR, "{\"appointmentId\": 100, \"notes\": \"Rest and fluids\"}");

        assertEquals(201, answer.status());
        assertEquals(1, answer.json().get("id").asInt());
        assertEquals("Rest and fluids", answer.json().get("notes").asText());
        verify(records).addNotes(DOCTOR_ID, 100L, "Rest and fluids");
    }

    @Test
    void theDoctorComesFromTheTokenAndNotFromTheBody() throws Exception {
        when(records.addNotes(DOCTOR_ID, 100L, "Rest and fluids")).thenReturn(consultation);

        Answer answer = send("POST", null, DOCTOR,
                "{\"doctorId\": 99, \"appointmentId\": 100, \"notes\": \"Rest and fluids\"}");

        assertEquals(201, answer.status());
        verify(records).addNotes(DOCTOR_ID, 100L, "Rest and fluids");
    }

    @Test
    void aDoctorCanUpdateNotes() throws Exception {
        when(records.updateNotes(DOCTOR_ID, 1L, "Corrected")).thenReturn(consultation);

        Answer answer = send("PUT", "/1/notes", DOCTOR, "{\"notes\": \"Corrected\"}");

        assertEquals(200, answer.status());
        assertEquals(1, answer.json().get("id").asInt());
        verify(records).updateNotes(DOCTOR_ID, 1L, "Corrected");
    }

    @Test
    void passesOnWhatTheServiceRefuses() throws Exception {
        when(records.addNotes(DOCTOR_ID, 100L, "Notes"))
                .thenThrow(new MediConnectException(ErrorCode.CONFLICT, "Notes are already added."));

        send("POST", null, DOCTOR, "{\"appointmentId\": 100, \"notes\": \"Notes\"}").assertError(409, "CONFLICT");
    }

    @Test
    void rejectsAWrongAddress() throws Exception {
        send("POST", "/1", DOCTOR, "{\"appointmentId\": 100, \"notes\": \"Notes\"}").assertError(404, "NOT_FOUND");
        send("PUT", null, DOCTOR, "{\"notes\": \"Notes\"}").assertError(404, "NOT_FOUND");
        send("PUT", "/1", DOCTOR, "{\"notes\": \"Notes\"}").assertError(404, "NOT_FOUND");
        send("PUT", "/1/prescription", DOCTOR, "{\"notes\": \"Notes\"}").assertError(404, "NOT_FOUND");
        send("PUT", "/abc/notes", DOCTOR, "{\"notes\": \"Notes\"}").assertError(400, "VALIDATION");

        verifyNoInteractions(records);
    }

    @Test
    void aPatientCannotUseTheNotesAddresses() throws Exception {
        send("POST", null, PATIENT, "{\"appointmentId\": 100, \"notes\": \"Notes\"}").assertError(403, "FORBIDDEN");
        send("PUT", "/1/notes", PATIENT, "{\"notes\": \"Notes\"}").assertError(403, "FORBIDDEN");

        verifyNoInteractions(records);
    }

    @Test
    void needsABearerToken() throws Exception {
        for (String header : new String[] {null, "", "Bearer", "Bearer ", "Basic abc", "abc"}) {
            send("POST", null, header, "{\"appointmentId\": 100, \"notes\": \"Notes\"}")
                    .assertError(401, "UNAUTHENTICATED");
        }

        verifyNoInteractions(records, auth);
    }
}
