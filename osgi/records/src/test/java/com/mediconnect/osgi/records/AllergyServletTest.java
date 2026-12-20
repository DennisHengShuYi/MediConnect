package com.mediconnect.osgi.records;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;

import com.mediconnect.api.ErrorCode;
import com.mediconnect.api.IAuthService;
import com.mediconnect.api.IMedicalRecordService;
import com.mediconnect.api.MediConnectException;
import com.mediconnect.api.dto.AllergyDto;
import com.mediconnect.api.dto.AllergyRequest;
import com.mediconnect.api.dto.AllergySeverity;
import com.mediconnect.api.dto.CurrentUser;
import com.mediconnect.api.dto.Role;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Checks the allergy addresses with fake services. "patient-token" is a patient, "doctor-token" is a doctor. */
class AllergyServletTest extends ServletTestBase {

    private static final String PATIENT = "Bearer patient-token";
    private static final String DOCTOR = "Bearer doctor-token";
    private static final long PATIENT_ID = 5;

    private final IMedicalRecordService records = mock(IMedicalRecordService.class);
    private final IAuthService auth = mock(IAuthService.class);
    private final AllergyServlet servlet = new AllergyServlet(records, auth);

    @BeforeEach
    void knowTwoPeople() {
        when(auth.requireRole("patient-token", Role.PATIENT))
                .thenReturn(new CurrentUser(PATIENT_ID, "Test Patient", Role.PATIENT));
        when(auth.requireRole("doctor-token", Role.PATIENT))
                .thenThrow(new MediConnectException(ErrorCode.FORBIDDEN, "You are not allowed to do this."));
    }

    private Answer send(String method, String path, String authorization, String json) throws Exception {
        return send(servlet, method, path, authorization, json, Map.of());
    }

    @Test
    void aPatientSeesTheirOwnAllergies() throws Exception {
        when(records.getAllergies(PATIENT_ID))
                .thenReturn(List.of(new AllergyDto(1L, "Penicillin", AllergySeverity.SEVERE)));

        Answer answer = send("GET", null, PATIENT, null);

        assertEquals(200, answer.status());
        assertEquals("[{\"id\":1,\"name\":\"Penicillin\",\"severity\":\"SEVERE\"}]", answer.body());
    }

    @Test
    void aPatientCanAddAnAllergy() throws Exception {
        AllergyRequest request = new AllergyRequest("Penicillin", AllergySeverity.SEVERE);
        when(records.addAllergy(PATIENT_ID, request)).thenReturn(new AllergyDto(1L, "Penicillin", AllergySeverity.SEVERE));

        Answer answer = send("POST", null, PATIENT, "{\"name\": \"Penicillin\", \"severity\": \"SEVERE\"}");

        assertEquals(201, answer.status());
        assertEquals(1, answer.json().get("id").asInt());
        verify(records).addAllergy(PATIENT_ID, request);
    }

    @Test
    void thePatientComesFromTheTokenAndNotFromTheBody() throws Exception {
        AllergyRequest request = new AllergyRequest("Penicillin", AllergySeverity.MILD);
        when(records.addAllergy(PATIENT_ID, request)).thenReturn(new AllergyDto(1L, "Penicillin", AllergySeverity.MILD));

        Answer answer = send("POST", null, PATIENT,
                "{\"patientId\": 99, \"userId\": 99, \"name\": \"Penicillin\", \"severity\": \"MILD\"}");

        assertEquals(201, answer.status());
        verify(records).addAllergy(PATIENT_ID, request);
    }

    @Test
    void aPatientCanRemoveAnAllergy() throws Exception {
        Answer answer = send("DELETE", "/7", PATIENT, null);

        assertEquals(204, answer.status());
        verify(records).removeAllergy(PATIENT_ID, 7L);
    }

    @Test
    void doesNotRemoveWithoutAnId() throws Exception {
        send("DELETE", null, PATIENT, null).assertError(400, "VALIDATION");

        verifyNoInteractions(records);
    }

    @Test
    void doesNotRemoveWithAnIdThatIsNotANumber() throws Exception {
        send("DELETE", "/abc", PATIENT, null).assertError(400, "VALIDATION");

        verifyNoInteractions(records);
    }

    @Test
    void rejectsAnAddressWithTooManyParts() throws Exception {
        send("DELETE", "/7/more", PATIENT, null).assertError(404, "NOT_FOUND");
        send("GET", "/7", PATIENT, null).assertError(404, "NOT_FOUND");
        send("POST", "/7", PATIENT, "{\"name\": \"Penicillin\", \"severity\": \"MILD\"}").assertError(404, "NOT_FOUND");

        verifyNoInteractions(records);
    }

    @Test
    void passesOnWhatTheServiceRefuses() throws Exception {
        when(records.addAllergy(PATIENT_ID, new AllergyRequest("Penicillin", AllergySeverity.MILD)))
                .thenThrow(new MediConnectException(ErrorCode.CONFLICT, "You have already recorded this allergy."));

        Answer answer = send("POST", null, PATIENT, "{\"name\": \"Penicillin\", \"severity\": \"MILD\"}");

        answer.assertError(409, "CONFLICT");
        assertTrue(answer.body().contains("already recorded"), answer.body());
    }

    @Test
    void aDoctorCannotUseTheAllergyAddresses() throws Exception {
        send("GET", null, DOCTOR, null).assertError(403, "FORBIDDEN");
        send("POST", null, DOCTOR, "{\"name\": \"Penicillin\", \"severity\": \"MILD\"}").assertError(403, "FORBIDDEN");
        send("DELETE", "/7", DOCTOR, null).assertError(403, "FORBIDDEN");

        verifyNoInteractions(records);
    }

    @Test
    void needsABearerToken() throws Exception {
        for (String header : new String[] {null, "", "Bearer", "Bearer ", "Basic abc", "abc"}) {
            send("GET", null, header, null).assertError(401, "UNAUTHENTICATED");
        }

        verifyNoInteractions(records, auth);
    }
}
