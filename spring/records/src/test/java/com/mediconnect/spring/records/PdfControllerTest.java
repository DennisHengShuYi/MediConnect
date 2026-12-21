package com.mediconnect.spring.records;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;

import com.mediconnect.api.ErrorCode;
import com.mediconnect.api.IAuthService;
import com.mediconnect.api.IMedicalRecordService;
import com.mediconnect.api.MediConnectException;
import com.mediconnect.api.dto.CurrentUser;
import com.mediconnect.api.dto.Role;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** UC4.3 address, with fake services. "patient-token" is a patient, and "doctor-token" is a doctor. */
class PdfControllerTest {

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
    void aPatientDownloadsTheirRecordAsAPdfFile() throws Exception {
        byte[] pdf = "%PDF-1.4 test".getBytes(StandardCharsets.US_ASCII);
        when(records.exportHistoryAsPdf(PATIENT_ID)).thenReturn(pdf);

        web.perform(get("/api/records/me/pdf").header("Authorization", "Bearer patient-token"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andExpect(header().string("Content-Disposition", "attachment; filename=\"medical-record.pdf\""))
                .andExpect(content().bytes(pdf));
    }

    @Test
    void aDoctorCannotDownloadAPatientRecord() {
        MediConnectException e = assertInstanceOf(MediConnectException.class, assertThrows(Exception.class,
                () -> web.perform(get("/api/records/me/pdf").header("Authorization", "Bearer doctor-token")))
                .getCause());

        assertEquals(ErrorCode.FORBIDDEN, e.getCode());
        verifyNoInteractions(records);
    }

    @Test
    void passesOnWhatTheServiceRefuses() {
        when(records.exportHistoryAsPdf(PATIENT_ID))
                .thenThrow(new MediConnectException(ErrorCode.NOT_FOUND, "You have no medical records to download."));

        MediConnectException e = assertInstanceOf(MediConnectException.class, assertThrows(Exception.class,
                () -> web.perform(get("/api/records/me/pdf").header("Authorization", "Bearer patient-token")))
                .getCause());

        assertEquals(ErrorCode.NOT_FOUND, e.getCode());
    }
}
