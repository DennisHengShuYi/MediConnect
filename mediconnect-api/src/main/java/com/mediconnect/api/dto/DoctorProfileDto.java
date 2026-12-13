package com.mediconnect.api.dto;

import java.math.BigDecimal;
import java.util.List;

/** UC2.2. What a patient sees before booking. */
public record DoctorProfileDto(
        Long doctorId,
        String name,
        String specialization,
        String qualification,
        BigDecimal consultationFee,
        List<WorkingHoursDto> workingHours) {
}
