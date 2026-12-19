package com.mediconnect.spring.records;

import java.time.LocalDateTime;

import com.mediconnect.api.dto.ConsultationRecordDto;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/**
 * The table consultation_record: one row for each appointment that has notes. The OSGi version uses the same
 * table, so change its table script there too. The ids and the doctor's name come from the Appointment module
 * and are copied here, because a module never reads the tables of another module.
 */
@Entity
@Table(name = "consultation_record")
@Getter
@Setter
class ConsultationRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** One record for each appointment. */
    @Column(name = "appointment_id", nullable = false, unique = true)
    private Long appointmentId;

    @Column(name = "patient_id", nullable = false)
    private Long patientId;

    @Column(name = "doctor_id", nullable = false)
    private Long doctorId;

    /** The name at the time of the consultation. */
    @Column(name = "doctor_name", length = RecordRules.PERSON_NAME_LENGTH)
    private String doctorName;

    @Column(name = "consulted_at", nullable = false)
    private LocalDateTime consultedAt;

    @Column(nullable = false, length = RecordRules.NOTES_LENGTH)
    private String notes;

    /** Empty until UC4.5. */
    @Column(length = RecordRules.DIAGNOSIS_LENGTH)
    private String diagnosis;

    ConsultationRecordDto toDto() {
        return new ConsultationRecordDto(id, appointmentId, doctorId, doctorName, consultedAt, notes, diagnosis);
    }
}
