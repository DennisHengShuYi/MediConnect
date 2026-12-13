package com.mediconnect.api;

import com.mediconnect.api.dto.AllergyDto;
import com.mediconnect.api.dto.AllergyRequest;
import com.mediconnect.api.dto.ConsultationRecordDto;
import com.mediconnect.api.dto.MedicalHistoryDto;

import java.util.List;

/** Consultation records and allergies. Provided by the Records component. */
public interface IMedicalRecordService {

    /** UC4.1. Fails with CONFLICT if the allergy is already recorded. */
    AllergyDto addAllergy(Long patientId, AllergyRequest request);

    /** UC4.1 alternative flow. */
    void removeAllergy(Long patientId, Long allergyId);

    /** UC4.1, UC5.1a. Called by the Billing component. */
    List<AllergyDto> getAllergies(Long patientId);

    /** UC4.2. Newest record first. */
    MedicalHistoryDto getOwnHistory(Long patientId);

    /** UC4.3. The content of the PDF file. Fails with NOT_FOUND if the patient has no records. */
    byte[] exportHistoryAsPdf(Long patientId);

    /** UC4.4. The appointment must be Completed and belong to the doctor. */
    ConsultationRecordDto addNotes(Long doctorId, Long appointmentId, String notes);

    /** UC4.4 alternative flow. */
    ConsultationRecordDto updateNotes(Long doctorId, Long recordId, String notes);

    /** UC4.5. */
    ConsultationRecordDto recordDiagnosis(Long doctorId, Long recordId, String diagnosis);

    /** UC4.6. Fails with FORBIDDEN if the doctor has no appointment with the patient. */
    MedicalHistoryDto getPatientHistory(Long doctorId, Long patientId);
}
