package com.mediconnect.spring.records;

import com.mediconnect.api.ErrorCode;
import com.mediconnect.api.MediConnectException;

/** Takes the token out of an Authorization header. The User module has the same helper, but it is private to it. */
final class BearerTokens {

    private static final String PREFIX = "Bearer ";

    private BearerTokens() {
    }

    /** The token, or fails with UNAUTHENTICATED. */
    static String fromHeader(String header) {
        boolean hasToken = header.regionMatches(true, 0, PREFIX, 0, PREFIX.length())
                && !header.substring(PREFIX.length()).isBlank();
        if (!hasToken) {
            throw new MediConnectException(ErrorCode.UNAUTHENTICATED, "Please sign in.");
        }
        return header.substring(PREFIX.length()).strip();
    }
}
