package com.mediconnect.spring.doctor;

import java.math.BigDecimal;

import com.mediconnect.api.dto.DoctorDto;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;

import lombok.Getter;
import lombok.Setter;

/**
 * The table doctor_record. The ID is the account ID from Module 1, which also owns the name and the status, so
 * they are not saved here. The OSGi version uses the same table, so change DoctorTables there too.
 */
@Entity
@Getter
@Setter
class DoctorRecord {

    @Id
    private Long doctorId;

    @Column(nullable = false, length = DoctorRules.SPECIALIZATION_LENGTH)
    private String specialization;

    @Column(nullable = false, length = DoctorRules.QUALIFICATION_LENGTH)
    private String qualification;

    @Column(nullable = false, length = DoctorRules.LICENCE_LENGTH)
    private String licenceNumber;

    @Column(nullable = false, precision = 7, scale = 2)
    private BigDecimal consultationFee;

    DoctorDto toDto(String name, boolean active) {
        return new DoctorDto(doctorId, name, specialization, qualification, licenceNumber, consultationFee, active);
    }
}
