package com.mediconnect.api.dto;

/** UC1.5. A doctor waiting for approval. */
public record PendingDoctorDto(
        Long doctorId,
        String name,
        String email,
        String specialization,
        String qualification,
        String licenceNumber) {
}
