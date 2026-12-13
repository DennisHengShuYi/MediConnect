package com.mediconnect.osgi.common;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import javax.servlet.ServletException;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.mediconnect.api.ErrorCode;
import com.mediconnect.api.MediConnectException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Extend this in every class that answers web requests. Override {@code doGet}, {@code doPost},
 * {@code doPut} or {@code doDelete}, and use the methods here to read the request and send the answer.
 *
 * <p>Throw {@link MediConnectException} when something is wrong. It is turned into the agreed error JSON,
 * so never write error handling in your own class.
 *
 * <p>One object answers every request at the same time, so do not keep request data in fields.
 */
public abstract class JsonServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;

    private static final Logger LOG = LoggerFactory.getLogger(JsonServlet.class);

    private static final Set<String> METHODS = Set.of("GET", "HEAD", "POST", "PUT", "DELETE", "OPTIONS");

    private static final String TOKEN_PREFIX = "Bearer ";

    /** Set up like the one in Spring Boot, so both versions read and write the same JSON. */
    private static final ObjectMapper JSON = JsonMapper.builder()
            .addModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();

    /** Reads the JSON in the request, for example {@code readBody(request, LeaveRequest.class)}. */
    protected final <T> T readBody(HttpServletRequest request, Class<T> type) {
        try {
            if (request.getCharacterEncoding() == null) {
                request.setCharacterEncoding("UTF-8");
            }
            T body = JSON.readValue(request.getReader(), type);
            if (body == null) {
                throw new MediConnectException(ErrorCode.VALIDATION, "The request body is empty.");
            }
            return body;
        } catch (JsonProcessingException e) {
            LOG.debug("Unreadable request body", e);
            throw new MediConnectException(ErrorCode.VALIDATION, "The request body is not valid JSON for this request.");
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read the request", e);
        }
    }

    /** Sends the body as JSON. Use status 200 for data, and 201 when something was created. */
    protected final void writeJson(HttpServletResponse response, int status, Object body) {
        try {
            String json = JSON.writeValueAsString(body);
            response.setStatus(status);
            response.setContentType("application/json");
            response.setCharacterEncoding("UTF-8");
            response.getWriter().write(json);
        } catch (IOException e) {
            throw new UncheckedIOException("Could not send the answer", e);
        }
    }

    /**
     * Returns the sign-in token of the request, or fails with UNAUTHENTICATED. Pass it to
     * {@code IAuthService.requireUser} or {@code requireRole}, which check that it is real.
     */
    protected final String requireToken(HttpServletRequest request) {
        String header = request.getHeader("Authorization");
        boolean hasToken = header != null
                && header.regionMatches(true, 0, TOKEN_PREFIX, 0, TOKEN_PREFIX.length())
                && !header.substring(TOKEN_PREFIX.length()).isBlank();
        if (!hasToken) {
            throw new MediConnectException(ErrorCode.UNAUTHENTICATED, "Please sign in.");
        }
        return header.substring(TOKEN_PREFIX.length()).strip();
    }

    /**
     * Returns what comes after the servlet's own address. For a servlet at {@code /api/doctors/*},
     * {@code /api/doctors} gives an empty list and {@code /api/doctors/5/leaves} gives "5" and "leaves".
     */
    protected final List<String> pathParts(HttpServletRequest request) {
        String path = request.getPathInfo();
        return path == null ? List.of() : Stream.of(path.split("/")).filter(part -> !part.isEmpty()).toList();
    }

    /** Turns part of the address into an ID, or fails with VALIDATION. */
    protected final Long parseId(String text) {
        try {
            long id = Long.parseLong(text);
            if (id > 0) {
                return id;
            }
        } catch (NumberFormatException e) {
            LOG.debug("Not an ID: {}", e.getMessage());
        }
        throw new MediConnectException(ErrorCode.VALIDATION, "The ID in the address must be a positive number.");
    }

    @Override
    protected void service(HttpServletRequest request, HttpServletResponse response) {
        try {
            if (METHODS.contains(request.getMethod())) {
                super.service(request, response);
            } else {
                rejectMethod(request, response);
            }
        } catch (MediConnectException e) {
            writeError(response, e.getCode().httpStatus(), e.getCode().name(), e.getMessage());
        } catch (ServletException | IOException | RuntimeException e) {
            LOG.error("{} {} failed", request.getMethod(), request.getRequestURI(), e);
            writeError(response, 500, "INTERNAL_SERVER_ERROR", "Something went wrong. Please try again.");
        }
    }

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) {
        rejectMethod(request, response);
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response) {
        rejectMethod(request, response);
    }

    @Override
    protected void doPut(HttpServletRequest request, HttpServletResponse response) {
        rejectMethod(request, response);
    }

    @Override
    protected void doDelete(HttpServletRequest request, HttpServletResponse response) {
        rejectMethod(request, response);
    }

    private void rejectMethod(HttpServletRequest request, HttpServletResponse response) {
        writeError(response, 405, "METHOD_NOT_ALLOWED", request.getMethod() + " is not supported here.");
    }

    private void writeError(HttpServletResponse response, int status, String code, String message) {
        if (response.isCommitted()) {
            LOG.warn("Part of the answer was already sent, so the error {} could not be sent", code);
            return;
        }
        writeJson(response, status, new ErrorResponse(code, message));
    }
}
