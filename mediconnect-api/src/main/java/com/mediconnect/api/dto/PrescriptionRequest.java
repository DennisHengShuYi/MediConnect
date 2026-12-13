package com.mediconnect.api.dto;

/** UC5.1. */
public record PrescriptionRequest(
        Long appointmentId,
        String medicineName,
        String dosage,
        String duration) {
}
