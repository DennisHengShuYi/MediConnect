package com.mediconnect.spring.doctor;

import com.mediconnect.api.ErrorCode;
import com.mediconnect.api.MediConnectException;

/** Takes the token out of an Authorization header. Module 1 decides who the token belongs to. */
final class Tokens {

    private static final String PREFIX = "Bearer ";

    private Tokens() {
    }

    /** Fails with UNAUTHENTICATED when there is no token. */
    static String fromHeader(String header) {
        boolean hasToken = header.regionMatches(true, 0, PREFIX, 0, PREFIX.length())
                && !header.substring(PREFIX.length()).isBlank();
        if (!hasToken) {
            throw new MediConnectException(ErrorCode.UNAUTHENTICATED, "Please sign in.");
        }
        return header.substring(PREFIX.length()).strip();
    }
}
