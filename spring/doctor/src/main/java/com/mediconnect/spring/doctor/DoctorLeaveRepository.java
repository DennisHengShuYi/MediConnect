package com.mediconnect.spring.doctor;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

interface DoctorLeaveRepository extends JpaRepository<DoctorLeave, Long> {

    List<DoctorLeave> findByDoctorIdOrderByStartDate(Long doctorId);

    /** Needs the doctor too, so nobody can cancel the leave of another doctor. */
    Optional<DoctorLeave> findByIdAndDoctorId(Long id, Long doctorId);

    /** Give the same date twice to ask about one day. */
    boolean existsByDoctorIdAndStartDateLessThanEqualAndEndDateGreaterThanEqual(Long doctorId, LocalDate date,
            LocalDate sameDate);
}
