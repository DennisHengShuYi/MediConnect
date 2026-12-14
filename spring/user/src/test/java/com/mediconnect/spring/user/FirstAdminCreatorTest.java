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

    private void start(String password) {
        new FirstAdminCreator(users, accounts,
                new UserSettings("first@example.com", password, "", 30, "")).run(null);
    }

    @Test
    void usesThePasswordFromTheSettingsAndKeepsItOutOfTheLog(CapturedOutput log) {
        start("from-the-settings");

        assertEquals(Role.ADMIN, auth.signIn("first@example.com", "from-the-settings").role());
        assertTrue(log.getOut().contains("first@example.com"), log.getOut());
        assertFalse(log.getOut().contains("from-the-settings"), log.getOut());
    }

    @Test
    void makesARandomPasswordAndShowsItOnce(CapturedOutput log) {
        start(" ");

        Matcher password = Pattern.compile("password: (\\S+)").matcher(log.getOut());
        assertTrue(password.find(), log.getOut());
        assertEquals(Role.ADMIN, auth.signIn("first@example.com", password.group(1)).role());
    }

    @Test
    void makesNoSecondAdmin(CapturedOutput log) {
        admin("Existing Admin", "existing@example.com");

        start("");

        assertEquals(1, accounts.count());
        assertFalse(log.getOut().contains("password:"), log.getOut());
    }

    @Test
    void saysSoWhenThePasswordInTheSettingsCannotBeUsed(CapturedOutput log) {
        start("short");

        assertEquals(0, accounts.count());
        assertTrue(log.getOut().contains("first admin"), log.getOut());
        assertTrue(log.getOut().contains("at least 8 characters"), log.getOut());
    }
}
