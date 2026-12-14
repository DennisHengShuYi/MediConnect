package com.mediconnect.osgi.user;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.mediconnect.api.dto.Role;
import com.mediconnect.osgi.user.fake.LogCapture;

import org.junit.jupiter.api.Test;

class FirstAdminCreatorTest extends UserModuleTestBase {

    /** Returns what was written to the log. */
    private String start(String password) {
        try (LogCapture log = new LogCapture()) {
            new FirstAdminCreator(users, tables, settings("first@example.com", password));
            return log.text();
        }
    }

    @Test
    void usesThePasswordFromTheSettingsAndKeepsItOutOfTheLog() {
        String log = start("from-the-settings");

        assertEquals(Role.ADMIN, auth.signIn("first@example.com", "from-the-settings").role());
        assertTrue(log.contains("first@example.com"), log);
        assertFalse(log.contains("from-the-settings"), log);
    }

    @Test
    void makesARandomPasswordAndShowsItOnce() {
        String log = start(" ");

        Matcher password = Pattern.compile("password: (\\S+)").matcher(log);
        assertTrue(password.find(), log);
        assertEquals(Role.ADMIN, auth.signIn("first@example.com", password.group(1)).role());
        assertFalse(start(" ").contains("password:"));
        assertEquals(1, count("user_account"));
    }

    @Test
    void saysSoWhenThePasswordInTheSettingsCannotBeUsed() {
        String log = start("short");

        assertEquals(0, count("user_account"));
        assertTrue(log.contains("first admin"), log);
        assertTrue(log.contains("at least 8 characters"), log);
    }

    @Test
    void theModuleCanStartAgainWithoutLosingAccounts() {
        Long id = patient("Test Patient", "patient@example.com").id();
        String token = auth.signIn("patient@example.com", PASSWORD).token();

        UserTables restarted = new UserTables(database);

        assertEquals("Test Patient", new UserServiceImpl(restarted, null, events, clock).getUser(id).name());
        assertEquals(id, new AuthServiceImpl(restarted, null, clock).requireUser(token).userId());
    }
}
