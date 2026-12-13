package com.mediconnect.api.dto;

import java.math.BigDecimal;

/** UC2.6. consultationFee is between 200 and 2000. */
public record AddDoctorRequest(
        String name,
        String email,
        String contactNumber,
        String specialization,
        String qualification,
        String licenceNumber,
        BigDecimal consultationFee) {
}
