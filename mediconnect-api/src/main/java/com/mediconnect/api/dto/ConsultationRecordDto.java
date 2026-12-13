package com.mediconnect.api.dto;

import java.time.LocalDateTime;

/** One consultation. diagnosis is null until UC4.5. */
public record ConsultationRecordDto(
        Long id,
        Long appointmentId,
        Long doctorId,
        String doctorName,
        LocalDateTime consultedAt,
        String notes,
        String diagnosis) {
}
