package com.mediconnect.osgi.doctor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.BufferedReader;
import java.io.PrintWriter;
import java.io.StringReader;
import java.io.StringWriter;
import java.util.Map;

import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/** Sends requests to a servlet without a web server. */
abstract class ServletTestBase {

    /** What the servlet answered. */
    record Answer(int status, String body) {

        JsonNode json() throws Exception {
            return new ObjectMapper().readTree(body);
        }

        void assertError(int expectedStatus, String code) throws Exception {
            assertEquals(expectedStatus, status, body);
            assertEquals(code, json().get("code").asText());
        }
    }

    /** Null means that this part of the request is missing. */
    static Answer send(HttpServlet servlet, String method, String path, String authorization, String json,
            Map<String, String> parameters) throws Exception {
        HttpServletRequest request = mock(HttpServletRequest.class);
        when(request.getMethod()).thenReturn(method);
        when(request.getPathInfo()).thenReturn(path);
        when(request.getHeader("Authorization")).thenReturn(authorization);
        when(request.getReader()).thenReturn(new BufferedReader(new StringReader(json == null ? "" : json)));
        parameters.forEach((name, value) -> when(request.getParameter(name)).thenReturn(value));

        HttpServletResponse response = mock(HttpServletResponse.class);
        StringWriter body = new StringWriter();
        when(response.getWriter()).thenReturn(new PrintWriter(body, true));
        int[] status = {200};
        doAnswer(call -> status[0] = call.getArgument(0)).when(response).setStatus(anyInt());

        servlet.service(request, response);
        return new Answer(status[0], body.toString());
    }
}
