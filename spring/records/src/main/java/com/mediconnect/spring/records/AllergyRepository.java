package com.mediconnect.spring.records;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

interface AllergyRepository extends JpaRepository<Allergy, Long> {

    /** "penicillin" and "Penicillin" are the same allergy. */
    boolean existsByPatientIdAndNameIgnoreCase(Long patientId, String name);

    List<Allergy> findByPatientIdOrderByNameAscIdAsc(Long patientId);

    /** Looks in this patient's allergies only, so nobody can remove the allergy of someone else. */
    Optional<Allergy> findByIdAndPatientId(Long id, Long patientId);
}
