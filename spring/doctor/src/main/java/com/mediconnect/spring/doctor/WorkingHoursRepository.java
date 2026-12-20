package com.mediconnect.spring.doctor;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

interface WorkingHoursRepository extends JpaRepository<WorkingHours, Long> {

    List<WorkingHours> findByDoctorId(Long doctorId);

    /** Needs the doctor too, so nobody can change the hours of another doctor. */
    Optional<WorkingHours> findByIdAndDoctorId(Long id, Long doctorId);
}
