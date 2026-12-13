package com.mediconnect.spring;

import com.mediconnect.api.MediConnectException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Turns every error from every module into the agreed error JSON. Throw {@link MediConnectException} and
 * never write error handling in your own controller. The OSGi version does the same in JsonServlet.
 */
@RestControllerAdvice
public class ApiErrorHandler extends ResponseEntityExceptionHandler {

    private static final Logger LOG = LoggerFactory.getLogger(ApiErrorHandler.class);

    @ExceptionHandler
    ResponseEntity<ErrorResponse> handle(MediConnectException e) {
        return ResponseEntity.status(e.getCode().httpStatus())
                .body(new ErrorResponse(e.getCode().name(), e.getMessage()));
    }

    @ExceptionHandler
    ResponseEntity<ErrorResponse> handleUnexpected(Exception e) {
        LOG.error("Request failed", e);
        return ResponseEntity.internalServerError()
                .body(new ErrorResponse(HttpStatus.INTERNAL_SERVER_ERROR.name(),
                        "Something went wrong. Please try again."));
    }

    /** Errors that Spring finds before your controller runs, such as broken JSON. */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception e, Object body, HttpHeaders headers,
            HttpStatusCode status, WebRequest request) {
        if (status.is5xxServerError()) {
            LOG.error("Request failed", e);
        }
        return ResponseEntity.status(status).headers(headers)
                .body(new ErrorResponse(codeOf(status), messageFor(e, status)));
    }

    private static String codeOf(HttpStatusCode status) {
        return status.isSameCodeAs(HttpStatus.BAD_REQUEST) ? "VALIDATION" : HttpStatus.valueOf(status.value()).name();
    }

    private static String messageFor(Exception e, HttpStatusCode status) {
        if (e instanceof MethodArgumentNotValidException invalid && invalid.getFieldError() != null) {
            FieldError field = invalid.getFieldError();
            return field.getField() + " " + field.getDefaultMessage();
        }
        if (e instanceof HttpMessageNotReadableException) {
            return "The request body is not valid JSON for this request.";
        }
        if (e instanceof HttpRequestMethodNotSupportedException unsupported) {
            return unsupported.getMethod() + " is not supported here.";
        }
        return status.is5xxServerError() ? "Something went wrong. Please try again." : "The request is not valid.";
    }
}
