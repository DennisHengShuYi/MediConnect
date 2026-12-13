package com.mediconnect.api.dto;

import java.math.BigDecimal;

/** A doctor record. name and active come from the account in the User component. */
public record DoctorDto(
        Long doctorId,
        String name,
        String specialization,
        String qualification,
        String licenceNumber,
        BigDecimal consultationFee,
        boolean active) {
}
