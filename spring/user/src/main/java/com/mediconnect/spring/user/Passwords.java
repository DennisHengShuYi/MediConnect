package com.mediconnect.spring.user;

import java.nio.charset.StandardCharsets;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

/** Hashes passwords with BCrypt. The OSGi version uses jBCrypt, which reads and writes the same hashes. */
final class Passwords {

    private static final int LONGEST_PASSWORD_BYTES = 72;

    private static final BCryptPasswordEncoder BCRYPT = new BCryptPasswordEncoder();

    private static final String NOBODYS_HASH = BCRYPT.encode(Tokens.create());

    private Passwords() {
    }

    static String hash(String password) {
        return BCRYPT.encode(password);
    }

    /**
     * Also does the slow BCrypt work when there is no hash. Otherwise a quick answer would show that an email
     * address is not registered.
     */
    static boolean matches(String password, String hash) {
        String typed = password == null ? "" : password;
        boolean matches = BCRYPT.matches(typed, hash == null ? NOBODYS_HASH : hash);
        return matches && hash != null
                && typed.getBytes(StandardCharsets.UTF_8).length <= LONGEST_PASSWORD_BYTES;
    }
}
