package com.mediconnect.api.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** A bill. paidAt is null while the status is UNPAID. */
public record BillDto(
        Long id,
        Long appointmentId,
        LocalDateTime appointmentTime,
        Long patientId,
        String patientName,
        String doctorName,
        BigDecimal amount,
        BillStatus status,
        LocalDateTime paidAt) {
}
