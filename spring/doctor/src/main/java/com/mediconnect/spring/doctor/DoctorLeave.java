package com.mediconnect.spring.doctor;

import java.time.LocalDate;

import com.mediconnect.api.dto.LeaveDto;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

import lombok.Getter;
import lombok.Setter;

/** The table doctor_leave. The first and the last day are both leave. */
@Entity
@Table(indexes = @Index(name = "doctor_leave_doctor", columnList = "doctorId"))
@Getter
@Setter
class DoctorLeave {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long doctorId;

    @Column(nullable = false)
    private LocalDate startDate;

    @Column(nullable = false)
    private LocalDate endDate;

    @Column(length = DoctorRules.REASON_LENGTH)
    private String reason;

    LeaveDto toDto() {
        return new LeaveDto(id, startDate, endDate, reason);
    }
}
