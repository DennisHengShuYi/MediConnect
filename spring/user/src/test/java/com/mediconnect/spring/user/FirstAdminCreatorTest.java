package com.mediconnect.spring.user;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.mediconnect.api.dto.Role;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

@ExtendWith(OutputCaptureExtension.class)
class FirstAdminCreatorTest extends UserModuleTestBase {

    /**
     * Starts the creator and returns only what it wrote. The captured output can also hold the
     * app's own start-up message for the default admin, when this class happens to run first.
     */
    private String start(CapturedOutput log, String password) {
        int from = log.getOut().length();
        new FirstAdminCreator(users, accounts,
                new UserSettings("first@example.com", password, "", 30, "")).run(null);
        return log.getOut().substring(from);
    }

    @Test
    void usesThePasswordFromTheSettingsAndKeepsItOutOfTheLog(CapturedOutput log) {
        String out = start(log, "from-the-settings");

        assertEquals(Role.ADMIN, auth.signIn("first@example.com", "from-the-settings").role());
        assertTrue(out.contains("first@example.com"), out);
        assertFalse(out.contains("from-the-settings"), out);
    }

    @Test
    void makesARandomPasswordAndShowsItOnce(CapturedOutput log) {
        String out = start(log, " ");

        Matcher password = Pattern.compile("password: (\\S+)").matcher(out);
        assertTrue(password.find(), out);
        assertEquals(Role.ADMIN, auth.signIn("first@example.com", password.group(1)).role());
    }

    @Test
    void makesNoSecondAdmin(CapturedOutput log) {
        admin("Existing Admin", "existing@example.com");

        String out = start(log, "");

        assertEquals(1, accounts.count());
        assertFalse(out.contains("password:"), out);
    }

    @Test
    void saysSoWhenThePasswordInTheSettingsCannotBeUsed(CapturedOutput log) {
        String out = start(log, "short");

        assertEquals(0, accounts.count());
        assertTrue(out.contains("first admin"), out);
        assertTrue(out.contains("at least 8 characters"), out);
    }
}
