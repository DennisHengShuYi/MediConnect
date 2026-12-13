package com.mediconnect.api.dto;

import java.math.BigDecimal;

/** UC2.7. Name and contact details belong to the account (UC1.4). */
public record UpdateDoctorRequest(
        String specialization,
        String qualification,
        String licenceNumber,
        BigDecimal consultationFee) {
}
