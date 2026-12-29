package com.mediconnect.osgi.records;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
import com.mediconnect.api.dto.AllergySeverity;
import com.mediconnect.api.dto.CurrentUser;
import com.mediconnect.api.dto.MedicalHistoryDto;
import com.mediconnect.api.dto.Role;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** UC4.6 address, with fake services. "doctor-token" is a doctor, and "patient-token" is a patient. */
class PatientHistoryServletTest extends ServletTestBase {

    private static final String DOCTOR = "Bearer doctor-token";
    private static final String PATIENT = "Bearer patient-token";
    private static final long DOCTOR_ID = 7;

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

    private Answer get(String path, String authorization) throws Exception {
        return send(servlet, "GET", path, authorization, null, Map.of());
    }

    @Test
    void aDoctorSeesThePatientHistory() throws Exception {
        when(records.getPatientHistory(DOCTOR_ID, 20L)).thenReturn(new MedicalHistoryDto(20L, "Test Patient",
                List.of(new AllergyDto(1L, "Penicillin", AllergySeverity.SEVERE)), List.of()));

        Answer answer = get("/patient/20", DOCTOR);

        assertEquals(200, answer.status());
        assertEquals("Test Patient", answer.json().get("patientName").asText());
        assertEquals("Penicillin", answer.json().get("allergies").get(0).get("name").asText());
        verify(records).getPatientHistory(DOCTOR_ID, 20L);
    }

    @Test
    void passesOnWhatTheServiceRefuses() throws Exception {
        when(records.getPatientHistory(DOCTOR_ID, 21L))
                .thenThrow(new MediConnectException(ErrorCode.FORBIDDEN, "You do not have an appointment with this patient."));

        get("/patient/21", DOCTOR).assertError(403, "FORBIDDEN");
    }

    @Test
    void aPatientCannotUseTheDoctorAddress() throws Exception {
        get("/patient/20", PATIENT).assertError(403, "FORBIDDEN");

        verifyNoInteractions(records);
    }

    @Test
    void rejectsAWrongAddress() throws Exception {
        get("/patient", DOCTOR).assertError(404, "NOT_FOUND");
        get("/patient/20/more", DOCTOR).assertError(404, "NOT_FOUND");
        get("/patients/20", DOCTOR).assertError(404, "NOT_FOUND");
        get("/patient/abc", DOCTOR).assertError(400, "VALIDATION");

        verifyNoInteractions(records);
    }

    @Test
    void needsABearerToken() throws Exception {
        for (String header : new String[] {null, "", "Bearer", "Bearer ", "Basic abc", "abc"}) {
            get("/patient/20", header).assertError(401, "UNAUTHENTICATED");
        }

        verifyNoInteractions(records, auth);
    }
}
