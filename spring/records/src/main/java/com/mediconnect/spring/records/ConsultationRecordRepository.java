package com.mediconnect.spring.records;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

interface ConsultationRecordRepository extends JpaRepository<ConsultationRecord, Long> {

    boolean existsByAppointmentId(Long appointmentId);

    /** Newest first. Two records at the same time: the one added last comes first. */
    List<ConsultationRecord> findByPatientIdOrderByConsultedAtDescIdDesc(Long patientId);

    
}
