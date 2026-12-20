package com.mediconnect.osgi.doctor;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.TextStyle;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;

import com.mediconnect.api.ErrorCode;
import com.mediconnect.api.MediConnectException;
import com.mediconnect.api.dto.LeaveDto;
import com.mediconnect.api.dto.LeaveRequest;
import com.mediconnect.api.dto.WorkingHoursDto;
import com.mediconnect.api.dto.WorkingHoursRequest;

/**
 * Checks what people type in this module. The require methods fail with a message that says what is wrong. The
 * Spring Boot version has the same class, so keep them the same.
 */
final class DoctorRules {

    static final int SPECIALIZATION_LENGTH = 100;
    static final int QUALIFICATION_LENGTH = 100;
    static final int LICENCE_LENGTH = 50;
    static final int REASON_LENGTH = 255;

    private static final BigDecimal LOWEST_FEE = new BigDecimal("200.00");
    private static final BigDecimal HIGHEST_FEE = new BigDecimal("2000.00");

    private DoctorRules() {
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

    static BigDecimal requireFee(BigDecimal value) {
        if (value == null) {
            throw invalid("Please enter the consultation fee.");
        }
        if (value.compareTo(LOWEST_FEE) < 0 || value.compareTo(HIGHEST_FEE) > 0) {
            throw invalid("The consultation fee must be between RM 200 and RM 2,000.");
        }
        if (value.stripTrailingZeros().scale() > 2) {
            throw invalid("The consultation fee can have at most 2 decimal places.");
        }
        return value;
    }

    /** UC2.4. The end is after the start, so a time range never goes past midnight. Seconds are left out. */
    static WorkingHoursRequest requireTimeRange(WorkingHoursRequest request) {
        if (request.day() == null) {
            throw invalid("Please choose the day.");
        }
        if (request.startTime() == null || request.endTime() == null) {
            throw invalid("Please enter the start time and the end time.");
        }
        WorkingHoursRequest range = new WorkingHoursRequest(request.day(),
                request.startTime().truncatedTo(ChronoUnit.MINUTES),
                request.endTime().truncatedTo(ChronoUnit.MINUTES));
        if (!range.startTime().isBefore(range.endTime())) {
            throw invalid("The start time must be before the end time.");
        }
        return range;
    }

    /** UC2.4. 09:00 to 12:00 and 12:00 to 15:00 do not overlap, because one ends when the other starts. */
    static void requireNoOverlap(WorkingHoursRequest wanted, List<WorkingHoursDto> existing) {
        for (WorkingHoursDto other : existing) {
            boolean overlaps = other.day() == wanted.day()
                    && wanted.startTime().isBefore(other.endTime())
                    && other.startTime().isBefore(wanted.endTime());
            if (overlaps) {
                throw new MediConnectException(ErrorCode.CONFLICT, "These hours overlap your hours on "
                        + nameOf(other.day()) + " from " + other.startTime() + " to " + other.endTime() + ".");
            }
        }
    }

    /** UC2.5. Leave can start today, and can be one day long. */
    static void requireLeaveDates(LeaveRequest request, LocalDate today) {
        if (request.startDate() == null || request.endDate() == null) {
            throw invalid("Please enter the start date and the end date.");
        }
        if (request.startDate().isBefore(today)) {
            throw invalid("The start date cannot be in the past.");
        }
        if (request.endDate().isBefore(request.startDate())) {
            throw invalid("The end date cannot be before the start date.");
        }
    }

    /** UC2.5. The first and the last day are both leave, so leaves that share one day overlap. */
    static void requireNoOverlap(LeaveRequest wanted, List<LeaveDto> existing) {
        for (LeaveDto other : existing) {
            boolean overlaps = !wanted.startDate().isAfter(other.endDate())
                    && !other.startDate().isAfter(wanted.endDate());
            if (overlaps) {
                throw new MediConnectException(ErrorCode.CONFLICT, "These dates overlap your leave from "
                        + other.startDate() + " to " + other.endDate() + ".");
            }
        }
    }

    private static MediConnectException invalid(String message) {
        return new MediConnectException(ErrorCode.VALIDATION, message);
    }

    private static String nameOf(DayOfWeek day) {
        return day.getDisplayName(TextStyle.FULL, Locale.ENGLISH);
    }
}
