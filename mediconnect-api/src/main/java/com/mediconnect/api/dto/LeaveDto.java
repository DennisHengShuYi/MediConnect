package com.mediconnect.api.dto;

import java.time.LocalDate;

/** A saved leave. Both dates are included. */
public record LeaveDto(
        Long id,
        LocalDate startDate,
        LocalDate endDate,
        String reason) {
}
