package com.mediconnect.osgi.user;

import java.nio.charset.StandardCharsets;

import org.mindrot.jbcrypt.BCrypt;

/** Hashes passwords with BCrypt. The Spring Boot version reads and writes the same hashes. */
final class Passwords {

    private static final int LONGEST_PASSWORD_BYTES = 72;

    private static final String NOBODYS_HASH = hash(Tokens.create());

    private Passwords() {
    }

    static String hash(String password) {
        return BCrypt.hashpw(password, BCrypt.gensalt());
    }

    /**
     * Also does the slow BCrypt work when there is no hash. Otherwise a quick answer would show that an email
     * address is not registered.
     */
    static boolean matches(String password, String hash) {
        String typed = password == null ? "" : password;
        boolean matches = BCrypt.checkpw(typed, hash == null ? NOBODYS_HASH : hash);
        return matches && hash != null
                && typed.getBytes(StandardCharsets.UTF_8).length <= LONGEST_PASSWORD_BYTES;
    }
}
