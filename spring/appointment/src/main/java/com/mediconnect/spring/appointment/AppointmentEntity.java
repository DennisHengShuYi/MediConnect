package com.mediconnect.spring.appointment;

import com.mediconnect.api.dto.AppointmentStatus;
import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "appointment", indexes = {
    @Index(name = "idx_appointment_doctor", columnList = "doctor_id,start_time"),
    @Index(name = "idx_appointment_patient", columnList = "patient_id,start_time")
})
class AppointmentEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) Long id;
    @Column(name="patient_id", nullable=false) Long patientId;
    @Column(name="doctor_id", nullable=false) Long doctorId;
    @Column(name="start_time", nullable=false) LocalDateTime startTime;
    @Column(nullable=false, length=500) String reason;
    @Enumerated(EnumType.STRING) @Column(nullable=false, length=20) AppointmentStatus status;
    @Column(name="needs_reschedule", nullable=false) boolean needsReschedule;
    @Column(name="consultation_link", nullable=false, length=255) String link;
    @Column(name="completed_at") LocalDateTime completedAt;
    @Column(nullable=false) boolean reminded;

    protected AppointmentEntity() {}
    void apply(AppointmentStore.Appointment a) {
        patientId=a.patientId(); doctorId=a.doctorId(); startTime=a.startTime(); reason=a.reason();
        status=a.status(); needsReschedule=a.needsReschedule(); link=a.link(); completedAt=a.completedAt(); reminded=a.reminded();
    }
    AppointmentStore.Appointment data() {
        return new AppointmentStore.Appointment(id, patientId, doctorId, startTime, reason, status,
                needsReschedule, link, completedAt, reminded);
    }
}
