package com.mediconnect.api.dto;

import java.time.LocalDateTime;

/** An appointment. completedAt is null until it is completed. */
public record AppointmentDto(
        Long id,
        Long patientId,
        String patientName,
        Long doctorId,
        String doctorName,
        LocalDateTime startTime,
        String reason,
        AppointmentStatus status,
        boolean needsReschedule,
        String consultationLink,
        LocalDateTime completedAt) {
}
