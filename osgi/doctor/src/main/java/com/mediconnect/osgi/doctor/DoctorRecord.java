package com.mediconnect.osgi.doctor;

import java.math.BigDecimal;

import com.mediconnect.api.dto.AccountStatus;
import com.mediconnect.api.dto.DoctorDto;
import com.mediconnect.api.dto.UserDto;

/** A row of the table doctor_record. The name and the status are in Module 1, under the same ID. */
record DoctorRecord(Long doctorId, String specialization, String qualification, String licenceNumber,
        BigDecimal consultationFee) {

    DoctorDto toDto(UserDto account) {
        return new DoctorDto(doctorId, account.name(), specialization, qualification, licenceNumber,
                consultationFee, account.status() == AccountStatus.ACTIVE);
    }
}
