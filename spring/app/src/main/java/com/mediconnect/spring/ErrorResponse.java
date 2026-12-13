package com.mediconnect.spring;

/** The JSON sent for every error. The format is described in the README under "Web request rules". */
public record ErrorResponse(String code, String message) {
}
