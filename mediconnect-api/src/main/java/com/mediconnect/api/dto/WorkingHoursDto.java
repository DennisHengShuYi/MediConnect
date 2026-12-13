package com.mediconnect.api.dto;

import java.time.DayOfWeek;
import java.time.LocalTime;

/** One working time range. A doctor can have several on the same day. */
public record WorkingHoursDto(
        Long id,
        DayOfWeek day,
        LocalTime startTime,
        LocalTime endTime) {
}
