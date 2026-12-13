package com.mediconnect.osgi.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.BufferedReader;
import java.io.PrintWriter;
import java.io.StringReader;
import java.io.StringWriter;
import java.time.LocalDateTime;
import java.util.List;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import com.mediconnect.api.ErrorCode;
import com.mediconnect.api.MediConnectException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class JsonServletTest {

    record Visit(String name, LocalDateTime startTime) {
    }

    /** Fails with whatever the test asks for, so the error handling can be checked. */
    static class FailingServlet extends JsonServlet {

        private static final long serialVersionUID = 1L;

        private final transient RuntimeException failure;

        FailingServlet(RuntimeException failure) {
            this.failure = failure;
        }

        @Override
        protected void doGet(HttpServletRequest request, HttpServletResponse response) {
            throw failure;
        }
    }

    private final JsonServlet servlet = new JsonServlet() {
        private static final long serialVersionUID = 1L;
    };

    private final StringWriter answer = new StringWriter();

    @Mock
    private HttpServletRequest request;

    @Mock
    private HttpServletResponse response;

    @BeforeEach
    void captureTheAnswer() throws Exception {
        lenient().when(response.getWriter()).thenReturn(new PrintWriter(answer, true));
    }

    // Writing JSON

    @Test
    void writesDatesAsTextAndKeepsNonEnglishText() throws Exception {
        servlet.writeJson(response, 200, new Visit("陈医生 é", LocalDateTime.of(2026, 12, 14, 9, 30)));

        assertEquals("{\"name\":\"陈医生 é\",\"startTime\":\"2026-12-14T09:30:00\"}", answer.toString());
        verify(response).setStatus(200);
        verify(response).setContentType("application/json");
        verify(response).setCharacterEncoding("UTF-8");
    }

    // Reading JSON

    @Test
    void readsTheBody() throws Exception {
        sendBody("{\"name\":\"Aina\",\"startTime\":\"2026-12-14T09:30:00\"}");

        Visit visit = servlet.readBody(request, Visit.class);

        assertEquals(new Visit("Aina", LocalDateTime.of(2026, 12, 14, 9, 30)), visit);
    }

    @Test
    void readsTheBodyAsUtf8WhenTheRequestDoesNotSay() throws Exception {
        sendBody("{}");

        servlet.readBody(request, Visit.class);

        verify(request).setCharacterEncoding("UTF-8");
    }

    @Test
    void ignoresUnknownFields() throws Exception {
        sendBody("{\"name\":\"Aina\",\"colour\":\"blue\"}");

        assertEquals("Aina", servlet.readBody(request, Visit.class).name());
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"name\":", "not json", "", "null", "{\"startTime\":\"tomorrow\"}"})
    void rejectsABodyItCannotRead(String body) throws Exception {
        sendBody(body);

        assertFailsWith(ErrorCode.VALIDATION, () -> servlet.readBody(request, Visit.class));
    }

    // The sign-in token

    @ParameterizedTest
    @ValueSource(strings = {"Bearer abc-123", "bearer abc-123", "Bearer  abc-123 "})
    void returnsTheToken(String header) {
        when(request.getHeader("Authorization")).thenReturn(header);

        assertEquals("abc-123", servlet.requireToken(request));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "abc-123", "Basic abc-123", "Bearer", "Bearer   "})
    void rejectsAMissingOrWrongToken(String header) {
        when(request.getHeader("Authorization")).thenReturn(header);

        assertFailsWith(ErrorCode.UNAUTHENTICATED, () -> servlet.requireToken(request));
    }

    // The address

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "/"})
    void hasNoPartsForTheWholeList(String path) {
        when(request.getPathInfo()).thenReturn(path);

        assertEquals(List.of(), servlet.pathParts(request));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/5/leaves", "/5/leaves/"})
    void splitsTheAddress(String path) {
        when(request.getPathInfo()).thenReturn(path);

        assertEquals(List.of("5", "leaves"), servlet.pathParts(request));
    }

    @Test
    void readsAnId() {
        assertEquals(5L, servlet.parseId("5"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc", "0", "-1", "1.5", "99999999999999999999"})
    void rejectsAnIdThatIsNotAPositiveNumber(String id) {
        assertFailsWith(ErrorCode.VALIDATION, () -> servlet.parseId(id));
    }

    // Errors

    @ParameterizedTest
    @EnumSource(ErrorCode.class)
    void answersWithTheStatusOfTheErrorCode(ErrorCode code) throws Exception {
        when(request.getMethod()).thenReturn("GET");

        new FailingServlet(new MediConnectException(code, "The reason.")).service(request, response);

        verify(response).setStatus(code.httpStatus());
        assertEquals("{\"code\":\"" + code + "\",\"message\":\"The reason.\"}", answer.toString());
    }

    @Test
    void hidesTheDetailsOfAnUnexpectedError() throws Exception {
        when(request.getMethod()).thenReturn("GET");

        new FailingServlet(new IllegalStateException("password=secret")).service(request, response);

        verify(response).setStatus(500);
        assertEquals("{\"code\":\"INTERNAL_SERVER_ERROR\","
                + "\"message\":\"Something went wrong. Please try again.\"}", answer.toString());
    }

    @ParameterizedTest
    @ValueSource(strings = {"GET", "POST", "PUT", "DELETE", "PATCH"})
    void rejectsAnActionTheServletDoesNotSupport(String method) throws Exception {
        when(request.getMethod()).thenReturn(method);

        servlet.service(request, response);

        verify(response).setStatus(405);
        verify(response, never()).sendError(anyInt(), anyString());
        assertEquals("{\"code\":\"METHOD_NOT_ALLOWED\",\"message\":\"" + method
                + " is not supported here.\"}", answer.toString());
    }

    private void sendBody(String body) throws Exception {
        when(request.getReader()).thenReturn(new BufferedReader(new StringReader(body)));
    }

    private static void assertFailsWith(ErrorCode code, Runnable action) {
        assertEquals(code, assertThrows(MediConnectException.class, action::run).getCode());
    }
}
