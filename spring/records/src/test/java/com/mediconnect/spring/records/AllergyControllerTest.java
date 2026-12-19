package com.mediconnect.spring.records;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** Checks the addresses with fake services. "patient-token" is a patient, and "doctor-token" is a doctor. */
class AllergyControllerTest {

    private static final long PATIENT_ID = 5;

    private final IMedicalRecordService records = mock(IMedicalRecordService.class);
    private final IAuthService auth = mock(IAuthService.class);
    private final MockMvc web = MockMvcBuilders.standaloneSetup(new AllergyController(records, auth)).build();

    @BeforeEach
    void knowTwoPeople() {
        when(auth.requireRole("patient-token", Role.PATIENT))
                .thenReturn(new CurrentUser(PATIENT_ID, "Test Patient", Role.PATIENT));
        when(auth.requireRole("doctor-token", Role.PATIENT))
                .thenThrow(new MediConnectException(ErrorCode.FORBIDDEN, "You are not allowed to do this."));
    }

    private static MockHttpServletRequestBuilder as(String token, MockHttpServletRequestBuilder request) {
        return request.header("Authorization", "Bearer " + token);
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String json) {
        return request.contentType(MediaType.APPLICATION_JSON).content(json);
    }

    @Test
    void aPatientSeesTheirOwnAllergies() throws Exception {
        when(records.getAllergies(PATIENT_ID)).thenReturn(List.of(new AllergyDto(1L, "Penicillin", AllergySeverity.SEVERE)));

        web.perform(as("patient-token", get("/api/allergies")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Penicillin"))
                .andExpect(jsonPath("$[0].severity").value("SEVERE"));
    }

    @Test
    void aPatientCanAddAnAllergy() throws Exception {
        AllergyRequest request = new AllergyRequest("Penicillin", AllergySeverity.SEVERE);
        when(records.addAllergy(PATIENT_ID, request)).thenReturn(new AllergyDto(1L, "Penicillin", AllergySeverity.SEVERE));

        web.perform(json(as("patient-token", post("/api/allergies")), """
                {"name": "Penicillin", "severity": "SEVERE"}"""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(1));

        verify(records).addAllergy(PATIENT_ID, request);
    }

    @Test
    void thePatientComesFromTheTokenAndNotFromTheBody() throws Exception {
        AllergyRequest request = new AllergyRequest("Penicillin", AllergySeverity.MILD);
        when(records.addAllergy(PATIENT_ID, request)).thenReturn(new AllergyDto(1L, "Penicillin", AllergySeverity.MILD));

        web.perform(json(as("patient-token", post("/api/allergies")), """
                {"patientId": 99, "userId": 99, "name": "Penicillin", "severity": "MILD"}"""))
                .andExpect(status().isCreated());

        verify(records).addAllergy(PATIENT_ID, request);
    }

    @Test
    void aPatientCanRemoveAnAllergy() throws Exception {
        web.perform(as("patient-token", delete("/api/allergies/7")))
                .andExpect(status().isNoContent());

        verify(records).removeAllergy(PATIENT_ID, 7L);
    }

    @ParameterizedTest
    @ValueSource(strings = {"GET", "POST", "DELETE"})
    void aDoctorCannotUseTheAllergyAddresses(String method) {
        MockHttpServletRequestBuilder request = switch (method) {
            case "GET" -> get("/api/allergies");
            case "POST" -> json(post("/api/allergies"), "{\"name\": \"Penicillin\", \"severity\": \"MILD\"}");
            default -> delete("/api/allergies/7");
        };

        MediConnectException e = assertInstanceOf(MediConnectException.class,
                assertThrows(Exception.class, () -> web.perform(as("doctor-token", request))).getCause());

        assertEquals(ErrorCode.FORBIDDEN, e.getCode());
        verifyNoInteractions(records);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "Bearer", "Bearer ", "Basic abc", "abc"})
    void theHeaderNeedsABearerToken(String header) {
        MediConnectException e = assertInstanceOf(MediConnectException.class, assertThrows(Exception.class,
                () -> web.perform(get("/api/allergies").header("Authorization", header))).getCause());

        assertEquals(ErrorCode.UNAUTHENTICATED, e.getCode());
        verifyNoInteractions(records, auth);
    }
}
