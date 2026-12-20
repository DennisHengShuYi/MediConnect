package com.mediconnect.spring.doctor;

import com.mediconnect.api.event.DoctorApprovedEvent;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * UC1.5. Creates the doctor record when an admin approves a doctor in Module 1. It runs inside the transaction
 * of the approval, so the account and the record are both saved, or neither is.
 */
@Component
class DoctorApprovedListener {

    private final DoctorRecordRepository records;

    DoctorApprovedListener(DoctorRecordRepository records) {
        this.records = records;
    }

    @EventListener
    void on(DoctorApprovedEvent event) {
        DoctorRecord record = new DoctorRecord();
        record.setDoctorId(event.doctorId());
        record.setSpecialization(event.specialization());
        record.setQualification(event.qualification());
        record.setLicenceNumber(event.licenceNumber());
        record.setConsultationFee(event.consultationFee());
        records.save(record);
    }
}
