package com.mediconnect.api;

import com.mediconnect.api.dto.PrescriptionDto;
import com.mediconnect.api.dto.PrescriptionRequest;

import java.util.List;

/** Prescriptions. Provided by the Billing component. */
public interface IPrescriptionService {

    /** UC5.1, UC5.1a. Fails with CONFLICT and the allergy name if the medicine matches an allergy. */
    PrescriptionDto addPrescription(Long doctorId, PrescriptionRequest request);

    /** UC5.2. */
    List<PrescriptionDto> listForPatient(Long patientId);
}
