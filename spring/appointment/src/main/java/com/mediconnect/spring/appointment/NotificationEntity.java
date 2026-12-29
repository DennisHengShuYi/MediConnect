package com.mediconnect.spring.appointment;

import com.mediconnect.api.dto.NotificationType;
import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name="appointment_notification", indexes=@Index(name="idx_notification_patient", columnList="patient_id,created_at"))
class NotificationEntity {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) Long id;
    @Column(name="patient_id", nullable=false) Long patientId;
    @Enumerated(EnumType.STRING) @Column(nullable=false,length=20) NotificationType type;
    @Column(nullable=false, length=500) String message;
    @Column(name="appointment_id", nullable=false) Long appointmentId;
    @Column(name="created_at", nullable=false) LocalDateTime createdAt;
    @Column(name="is_read", nullable=false) boolean read;

    protected NotificationEntity() {}
    void apply(AppointmentStore.Notice n) {
        patientId=n.patientId(); type=n.type(); message=n.message(); appointmentId=n.appointmentId();
        createdAt=n.createdAt(); read=n.read();
    }
    AppointmentStore.Notice data() {
        return new AppointmentStore.Notice(id, patientId, type, message, appointmentId, createdAt, read);
    }
}
