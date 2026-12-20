package com.mediconnect.spring.records;

import com.mediconnect.api.dto.AllergyDto;
import com.mediconnect.api.dto.AllergySeverity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;

/** The table allergy. The OSGi version uses the same table, so change its table script there too. */
@Entity
@Table(name = "allergy", uniqueConstraints = @UniqueConstraint(columnNames = {"patient_id", "name"}))
@Getter
@Setter
class Allergy {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** The id of the patient in the User module. There is no foreign key, because modules do not share tables. */
    @Column(name = "patient_id", nullable = false)
    private Long patientId;

    @Column(nullable = false, length = RecordRules.ALLERGY_NAME_LENGTH)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AllergySeverity severity;

    AllergyDto toDto() {
        return new AllergyDto(id, name, severity);
    }
}
