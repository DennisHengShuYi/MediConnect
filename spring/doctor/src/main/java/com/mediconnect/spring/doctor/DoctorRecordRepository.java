package com.mediconnect.spring.doctor;

import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface DoctorRecordRepository extends JpaRepository<DoctorRecord, Long> {

    /** Finds both "cardiology" and "Cardiology", because doctors type their own specialization. */
    List<DoctorRecord> findBySpecializationIgnoreCase(String specialization);

    /**
     * Use this before changing a doctor's record, hours or leave. Other changes for the same doctor then wait,
     * so two requests that come together cannot save hours that overlap.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from DoctorRecord d where d.doctorId = :doctorId")
    Optional<DoctorRecord> findForChange(@Param("doctorId") Long doctorId);
}
