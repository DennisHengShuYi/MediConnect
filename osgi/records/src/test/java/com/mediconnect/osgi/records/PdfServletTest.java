package com.mediconnect.osgi.records;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.io.ByteArrayOutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import javax.servlet.ServletOutputStream;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mediconnect.api.ErrorCode;
import com.mediconnect.api.IAuthService;
import com.mediconnect.api.IMedicalRecordService;
import com.mediconnect.api.MediConnectException;
import com.mediconnect.api.dto.CurrentUser;
import com.mediconnect.api.dto.Role;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * UC4.3 address, with fake services. A PDF is not JSON, so this test reads the bytes of the answer itself.
 * "patient-token" is a patient, and "doctor-token" is a doctor.
 */
class PdfServletTest {

    private static final long PATIENT_ID = 5;

    private final IMedicalRecordService records = mock(IMedicalRecordService.class);
    private final IAuthService auth = mock(IAuthService.class);
    private final RecordServlet servlet = new RecordServlet(records, auth);

    /** What the servlet answered. */
    private record Exchange(HttpServletResponse response, int status, String text, byte[] bytes) {
    }

    @BeforeEach
    void knowTwoPeople() {
        when(auth.requireRole("patient-token", Role.PATIENT))
                .thenReturn(new CurrentUser(PATIENT_ID, "Test Patient", Role.PATIENT));
        when(auth.requireRole("doctor-token", Role.PATIENT))
                .thenThrow(new MediConnectException(ErrorCode.FORBIDDEN, "You are not allowed to do this."));
    }

    private Exchange get(String path, String authorization) throws Exception {
        HttpServletRequest request = mock(HttpServletRequest.class);
        when(request.getMethod()).thenReturn("GET");
        when(request.getPathInfo()).thenReturn(path);
        when(request.getHeader("Authorization")).thenReturn(authorization);
        HttpServletResponse response = mock(HttpServletResponse.class);
        StringWriter text = new StringWriter();
        when(response.getWriter()).thenReturn(new PrintWriter(text, true));
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ServletOutputStream stream = mock(ServletOutputStream.class);
        doAnswer(call -> {
            bytes.write((byte[]) call.getArgument(0));
            return null;
        }).when(stream).write(any(byte[].class));
        when(response.getOutputStream()).thenReturn(stream);
        int[] status = {200};
        doAnswer(call -> status[0] = call.getArgument(0)).when(response).setStatus(anyInt());
        servlet.service(request, response);
        return new Exchange(response, status[0], text.toString(), bytes.toByteArray());
    }

    private static void assertError(Exchange exchange, int status, String code) throws Exception {
        assertEquals(status, exchange.status(), exchange.text());
        assertEquals(code, new ObjectMapper().readTree(exchange.text()).get("code").asText());
    }

    @Test
    void aPatientDownloadsTheirRecordAsAPdfFile() throws Exception {
        byte[] pdf = "%PDF-1.4 test".getBytes(StandardCharsets.US_ASCII);
        when(records.exportHistoryAsPdf(PATIENT_ID)).thenReturn(pdf);

        Exchange exchange = get("/me/pdf", "Bearer patient-token");

        assertEquals(200, exchange.status());
        assertArrayEquals(pdf, exchange.bytes());
        verify(exchange.response()).setContentType("application/pdf");
        verify(exchange.response()).setHeader("Content-Disposition", "attachment; filename=\"medical-record.pdf\"");
    }

    @Test
    void passesOnWhatTheServiceRefuses() throws Exception {
        when(records.exportHistoryAsPdf(PATIENT_ID))
                .thenThrow(new MediConnectException(ErrorCode.NOT_FOUND, "You have no medical records to download."));

        assertError(get("/me/pdf", "Bearer patient-token"), 404, "NOT_FOUND");
    }

    @Test
    void aDoctorCannotDownloadAPatientRecord() throws Exception {
        assertError(get("/me/pdf", "Bearer doctor-token"), 403, "FORBIDDEN");

        verifyNoInteractions(records);
    }

    @Test
    void needsABearerToken() throws Exception {
        for (String header : new String[] {null, "", "Bearer", "Bearer ", "Basic abc", "abc"}) {
            assertError(get("/me/pdf", header), 401, "UNAUTHENTICATED");
        }

        verifyNoInteractions(records, auth);
    }

    @Test
    void theOtherAddressesStillWork() throws Exception {
        assertError(get("/pdf", "Bearer patient-token"), 404, "NOT_FOUND");
        assertError(get("/me/pdf/more", "Bearer patient-token"), 404, "NOT_FOUND");

        verifyNoInteractions(records);
    }
}
