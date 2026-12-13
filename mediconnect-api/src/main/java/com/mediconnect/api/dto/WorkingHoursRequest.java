package com.mediconnect.api.dto;

import java.time.DayOfWeek;
import java.time.LocalTime;

/** UC2.4. */
public record WorkingHoursRequest(
        DayOfWeek day,
        LocalTime startTime,
        LocalTime endTime) {
}
