package com.mediconnect.spring.user;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;

import com.mediconnect.api.ErrorCode;
import com.mediconnect.api.MediConnectException;

/**
 * Makes the tokens for signing in and for resetting a password. Only the hash is saved, so someone who can
 * read the database cannot sign in with what they find there. The OSGi version must use the same hash.
 */
final class Tokens {

    static final int HASH_LENGTH = 64;

    private static final String PREFIX = "Bearer ";

    private Tokens() {
    }

    static String create() {
        return UUID.randomUUID().toString();
    }

    /** Takes the token out of an Authorization header, or fails with UNAUTHENTICATED. */
    static String fromHeader(String header) {
        boolean hasToken = header.regionMatches(true, 0, PREFIX, 0, PREFIX.length())
                && !header.substring(PREFIX.length()).isBlank();
        if (!hasToken) {
            throw new MediConnectException(ErrorCode.UNAUTHENTICATED, "Please sign in.");
        }
        return header.substring(PREFIX.length()).strip();
    }

    static String hash(String token) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Every Java version has SHA-256", e);
        }
    }
}
