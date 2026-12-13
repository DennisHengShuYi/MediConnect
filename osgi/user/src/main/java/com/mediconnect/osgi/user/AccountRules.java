package com.mediconnect.osgi.user;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Locale;
import java.util.regex.Pattern;

import com.mediconnect.api.ErrorCode;
import com.mediconnect.api.MediConnectException;

/**
 * Checks what people type. Each method returns the value to save, or fails with VALIDATION and a message
 * that names the field. The Spring Boot version has the same class, so keep them the same.
 */
final class AccountRules {

    static final int NAME_LENGTH = 100;
    static final int EMAIL_LENGTH = 254;
    static final int ADDRESS_LENGTH = 255;
    static final int SPECIALIZATION_LENGTH = 100;
    static final int QUALIFICATION_LENGTH = 100;
    static final int LICENCE_LENGTH = 50;
    static final int REASON_LENGTH = 255;

    private static final int SHORTEST_PASSWORD = 8;
    /** BCrypt ignores everything after this many bytes. */
    private static final int LONGEST_PASSWORD_BYTES = 72;

    private static final Pattern EMAIL = Pattern.compile("[^\\s@]+@[^\\s@]+\\.[^\\s@]+");
    private static final Pattern CONTACT_NUMBER = Pattern.compile("[0-9]{10}");

    private static final BigDecimal LOWEST_FEE = new BigDecimal("200.00");
    private static final BigDecimal HIGHEST_FEE = new BigDecimal("2000.00");

    private AccountRules() {
    }

    static String requireText(String field, String value, int maxLength) {
        String text = optionalText(field, value, maxLength);
        if (text == null) {
            throw invalid("Please enter the " + field + ".");
        }
        return text;
    }

    /** Returns null when the value is empty. */
    static String optionalText(String field, String value, int maxLength) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String text = value.strip();
        if (text.length() > maxLength) {
            throw invalid("The " + field + " can have at most " + maxLength + " characters.");
        }
        return text;
    }

    /** In lower case, so the same address cannot be registered twice. */
    static String requireEmail(String value) {
        String email = requireText("email address", value, EMAIL_LENGTH).toLowerCase(Locale.ROOT);
        if (!EMAIL.matcher(email).matches()) {
            throw invalid("The email address is not valid.");
        }
        return email;
    }

    static String requirePassword(String value) {
        if (value == null || value.isBlank()) {
            throw invalid("Please enter a password.");
        }
        if (value.length() < SHORTEST_PASSWORD) {
            throw invalid("The password must have at least " + SHORTEST_PASSWORD + " characters.");
        }
        if (value.getBytes(StandardCharsets.UTF_8).length > LONGEST_PASSWORD_BYTES) {
            throw invalid("The password is too long. Use at most " + LONGEST_PASSWORD_BYTES
                    + " characters, or fewer if it has symbols or non-English letters.");
        }
        return value;
    }

    static String requireContactNumber(String value) {
        if (value == null || !CONTACT_NUMBER.matcher(value.strip()).matches()) {
            throw invalid("The contact number must be exactly 10 digits.");
        }
        return value.strip();
    }

    static LocalDate requireDateOfBirth(LocalDate value, LocalDate today) {
        LocalDate date = requireChoice("date of birth", value);
        if (date.isAfter(today)) {
            throw invalid("The date of birth cannot be in the future.");
        }
        return date;
    }

    static <T> T requireChoice(String field, T value) {
        if (value == null) {
            throw invalid("Please enter the " + field + ".");
        }
        return value;
    }

    /** Returns RM 200 when the fee is left empty. */
    static BigDecimal feeOrDefault(BigDecimal value) {
        if (value == null) {
            return LOWEST_FEE;
        }
        if (value.compareTo(LOWEST_FEE) < 0 || value.compareTo(HIGHEST_FEE) > 0) {
            throw invalid("The consultation fee must be between RM 200 and RM 2,000.");
        }
        if (value.stripTrailingZeros().scale() > 2) {
            throw invalid("The consultation fee can have at most 2 decimal places.");
        }
        return value;
    }

    /** Turns a search into a pattern for SQL LIKE, with "!" before each character LIKE treats specially. */
    static String toSearchPattern(String keyword) {
        String text = keyword == null ? "" : keyword.strip().toLowerCase(Locale.ROOT);
        return "%" + text.replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
    }

    static MediConnectException invalid(String message) {
        return new MediConnectException(ErrorCode.VALIDATION, message);
    }
}
