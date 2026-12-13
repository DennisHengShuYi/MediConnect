package com.mediconnect.api.event;

import java.math.BigDecimal;

/** UC1.5. User component to Doctor component, which creates the doctor record. */
public record DoctorApprovedEvent(
        Long doctorId,
        String specialization,
        String qualification,
        String licenceNumber,
        BigDecimal consultationFee) {
}
