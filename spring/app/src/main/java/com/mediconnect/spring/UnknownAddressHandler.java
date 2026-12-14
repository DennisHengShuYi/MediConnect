package com.mediconnect.spring;

import com.mediconnect.api.ErrorCode;

import io.swagger.v3.oas.annotations.Hidden;
import jakarta.servlet.RequestDispatcher;

import org.springframework.boot.web.servlet.error.ErrorController;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Answers in the agreed format when no controller or page has the address, instead of Spring's own format.
 * {@link ApiErrorHandler} does this for errors in controllers.
 */
@Hidden
@RestController
public class UnknownAddressHandler implements ErrorController {

    @RequestMapping("${server.error.path:/error}")
    ResponseEntity<ErrorResponse> answer(
            @RequestAttribute(name = RequestDispatcher.ERROR_STATUS_CODE, required = false) Integer code) {
        HttpStatus status = code == null ? HttpStatus.NOT_FOUND : HttpStatus.valueOf(code);
        return ResponseEntity.status(status).body(switch (status) {
            case NOT_FOUND -> new ErrorResponse(ErrorCode.NOT_FOUND.name(), "This address does not exist.");
            case BAD_REQUEST -> new ErrorResponse(ErrorCode.VALIDATION.name(), "The request is not valid.");
            default -> new ErrorResponse(status.name(), "Something went wrong. Please try again.");
        });
    }
}
