package com.mediconnect.api.dto;

import java.time.LocalDate;

/** UC2.5. Both dates are included. reason is optional. */
public record LeaveRequest(
        LocalDate startDate,
        LocalDate endDate,
        String reason) {
}
