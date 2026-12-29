package com.mediconnect.spring.doctor;

import java.time.DayOfWeek;
import java.time.LocalTime;

import com.mediconnect.api.dto.WorkingHoursDto;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

import lombok.Getter;
import lombok.Setter;

/** The table working_hours. Each row is one time range on one day, and a doctor can have several. */
@Entity
@Table(indexes = @Index(name = "working_hours_doctor", columnList = "doctorId"))
@Getter
@Setter
class WorkingHours {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long doctorId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private DayOfWeek dayOfWeek;

    @Column(nullable = false)
    private LocalTime startTime;

    @Column(nullable = false)
    private LocalTime endTime;

    WorkingHoursDto toDto() {
        return new WorkingHoursDto(id, dayOfWeek, startTime, endTime);
    }
}
