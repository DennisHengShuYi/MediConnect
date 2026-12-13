package com.mediconnect.api.dto;

import java.time.LocalDateTime;

/** UC5.2. */
public record PrescriptionDto(
        Long id,
        Long appointmentId,
        Long patientId,
        Long doctorId,
        String doctorName,
        String medicineName,
        String dosage,
        String duration,
        LocalDateTime issuedAt) {
}
