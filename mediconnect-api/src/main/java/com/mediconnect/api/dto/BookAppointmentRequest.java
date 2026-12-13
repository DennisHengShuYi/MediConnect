package com.mediconnect.api.dto;

import java.time.LocalDateTime;

/** UC3.1. Every appointment is 30 minutes. */
public record BookAppointmentRequest(
        Long doctorId,
        LocalDateTime startTime,
        String reason) {
}
