package com.mediconnect.osgi.user;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;

/**
 * Makes the tokens for signing in and for resetting a password. Only the hash is saved, so someone who can
 * read the database cannot sign in with what they find there. The Spring Boot version must use the same hash.
 */
final class Tokens {

    static final int HASH_LENGTH = 64;

    private Tokens() {
    }

    static String create() {
        return UUID.randomUUID().toString();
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
