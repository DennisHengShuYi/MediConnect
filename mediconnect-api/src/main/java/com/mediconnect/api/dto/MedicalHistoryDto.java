package com.mediconnect.api.dto;

import java.util.List;

/** UC4.2, UC4.6. Newest record first. */
public record MedicalHistoryDto(
        Long patientId,
        String patientName,
        List<AllergyDto> allergies,
        List<ConsultationRecordDto> records) {
}
