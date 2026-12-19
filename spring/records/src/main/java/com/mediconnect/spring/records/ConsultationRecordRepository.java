package com.mediconnect.spring.records;

import org.springframework.data.jpa.repository.JpaRepository;

interface ConsultationRecordRepository extends JpaRepository<ConsultationRecord, Long> {

    boolean existsByAppointmentId(Long appointmentId);
}
