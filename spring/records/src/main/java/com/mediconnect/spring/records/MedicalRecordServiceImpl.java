package com.mediconnect.spring.records;

import java.util.List;

import com.mediconnect.api.ErrorCode;
import com.mediconnect.api.IMedicalRecordService;
import com.mediconnect.api.MediConnectException;
import com.mediconnect.api.dto.AllergyDto;
import com.mediconnect.api.dto.AllergyRequest;
import com.mediconnect.api.dto.ConsultationRecordDto;
import com.mediconnect.api.dto.MedicalHistoryDto;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Allergies and consultation records. The comments in {@link IMedicalRecordService} name the use case of each method. */
@Service
@Transactional
class MedicalRecordServiceImpl implements IMedicalRecordService {

    private final AllergyRepository allergies;

    MedicalRecordServiceImpl(AllergyRepository allergies) {
        this.allergies = allergies;
    }

    // ---- UC4.1 Record allergies ----

    @Override
    public AllergyDto addAllergy(Long patientId, AllergyRequest request) {
        if (request == null) {
            throw RecordRules.invalid("Please enter the allergy.");
        }
        String name = RecordRules.requireAllergyName(request.name());
        Allergy allergy = new Allergy();
        allergy.setPatientId(patientId);
        allergy.setName(name);
        allergy.setSeverity(RecordRules.requireSeverity(request.severity()));
        if (allergies.existsByPatientIdAndNameIgnoreCase(patientId, name)) {
            throw alreadyRecorded();
        }
        return save(allergy).toDto();
    }

    @Override
    public void removeAllergy(Long patientId, Long allergyId) {
        Allergy allergy = allergies.findByIdAndPatientId(allergyId, patientId)
                .orElseThrow(() -> new MediConnectException(ErrorCode.NOT_FOUND, "This allergy does not exist."));
        allergies.delete(allergy);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AllergyDto> getAllergies(Long patientId) {
        return allergies.findByPatientIdOrderByNameAscIdAsc(patientId).stream().map(Allergy::toDto).toList();
    }

    // ---- Not built yet. Replace each one with the real code, one use case at a time. ----

    @Override
    public MedicalHistoryDto getOwnHistory(Long patientId) {
        throw notBuilt("UC4.2");
    }

    @Override
    public byte[] exportHistoryAsPdf(Long patientId) {
        throw notBuilt("UC4.3");
    }

    @Override
    public ConsultationRecordDto addNotes(Long doctorId, Long appointmentId, String notes) {
        throw notBuilt("UC4.4");
    }

    @Override
    public ConsultationRecordDto updateNotes(Long doctorId, Long recordId, String notes) {
        throw notBuilt("UC4.4");
    }

    @Override
    public ConsultationRecordDto recordDiagnosis(Long doctorId, Long recordId, String diagnosis) {
        throw notBuilt("UC4.5");
    }

    @Override
    public MedicalHistoryDto getPatientHistory(Long doctorId, Long patientId) {
        throw notBuilt("UC4.6");
    }

    /** Two requests can both find the allergy free. The database then refuses the second one. */
    private Allergy save(Allergy allergy) {
        try {
            return allergies.saveAndFlush(allergy);
        } catch (DataIntegrityViolationException e) {
            throw alreadyRecorded();
        }
    }

    private static MediConnectException alreadyRecorded() {
        return new MediConnectException(ErrorCode.CONFLICT, "You have already recorded this allergy.");
    }

    private static UnsupportedOperationException notBuilt(String useCase) {
        return new UnsupportedOperationException(useCase + " is not built yet.");
    }
}
