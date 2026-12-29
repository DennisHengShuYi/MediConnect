package com.mediconnect.spring.records;

import java.util.List;

import com.mediconnect.api.ErrorCode;
import com.mediconnect.api.IAppointmentService;
import com.mediconnect.api.IMedicalRecordService;
import com.mediconnect.api.IUserService;
import com.mediconnect.api.MediConnectException;
import com.mediconnect.api.dto.AllergyDto;
import com.mediconnect.api.dto.AllergyRequest;
import com.mediconnect.api.dto.AppointmentDto;
import com.mediconnect.api.dto.AppointmentStatus;
import com.mediconnect.api.dto.ConsultationRecordDto;
import com.mediconnect.api.dto.MedicalHistoryDto;
import com.mediconnect.api.dto.UserDto;
import java.time.LocalDate;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Allergies and consultation records. The comments in {@link IMedicalRecordService} name the use case of each method. */
@Service
@Transactional
class MedicalRecordServiceImpl implements IMedicalRecordService {

    private final AllergyRepository allergies;
    private final ConsultationRecordRepository consultations;
    private final IUserService users;

    /**
     * The Appointment module is not built yet, so the app has no IAppointmentService and would not start if this
     * class needed one. An ObjectProvider looks for it only when a method uses it. When Module 3 is merged, change
     * this to a normal constructor parameter: {@code IAppointmentService appointments}.
     */
    private final ObjectProvider<IAppointmentService> appointments;

    MedicalRecordServiceImpl(AllergyRepository allergies, ConsultationRecordRepository consultations,
            IUserService users, ObjectProvider<IAppointmentService> appointments) {
        this.allergies = allergies;
        this.consultations = consultations;
        this.users = users;
        this.appointments = appointments;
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

    // ---- UC4.4 Add consultation notes ----

    @Override
    public ConsultationRecordDto addNotes(Long doctorId, Long appointmentId, String notes) {
        if (appointmentId == null) {
            throw RecordRules.invalid("Please choose the appointment.");
        }
        String text = RecordRules.requireNotes(notes);
        AppointmentDto appointment = findAppointment(appointmentId);
        if (!doctorId.equals(appointment.doctorId())) {
            throw new MediConnectException(ErrorCode.FORBIDDEN, "This is not your appointment.");
        }
        if (appointment.status() != AppointmentStatus.COMPLETED) {
            throw new MediConnectException(ErrorCode.CONFLICT,
                    "You can add notes only after the appointment is completed.");
        }
        if (consultations.existsByAppointmentId(appointmentId)) {
            throw notesAlreadyAdded();
        }
        ConsultationRecord consultation = new ConsultationRecord();
        consultation.setAppointmentId(appointmentId);
        consultation.setPatientId(appointment.patientId());
        consultation.setDoctorId(doctorId);
        consultation.setDoctorName(appointment.doctorName());
        consultation.setConsultedAt(
                appointment.completedAt() != null ? appointment.completedAt() : appointment.startTime());
        consultation.setNotes(text);
        return save(consultation).toDto();
    }

    @Override
    public ConsultationRecordDto updateNotes(Long doctorId, Long recordId, String notes) {
        String text = RecordRules.requireNotes(notes);
        ConsultationRecord consultation = consultations.findById(recordId)
                .orElseThrow(() -> new MediConnectException(ErrorCode.NOT_FOUND, "This record does not exist."));
        if (!doctorId.equals(consultation.getDoctorId())) {
            throw new MediConnectException(ErrorCode.FORBIDDEN, "This is not your record.");
        }
        consultation.setNotes(text);
        return consultation.toDto();
    }

        // ---- UC4.3 Download the medical record as a PDF ----

    @Override
    @Transactional(readOnly = true)  
    public byte[] exportHistoryAsPdf(Long patientId) {
        MedicalHistoryDto history = getOwnHistory(patientId);
        if (history.records().isEmpty()) {
            throw new MediConnectException(ErrorCode.NOT_FOUND, "You have no medical records to download.");
        }
        return HistoryPdf.create(history, LocalDate.now());
    }

        // ---- UC4.5 Record diagnosis ----

    @Override
    public ConsultationRecordDto recordDiagnosis(Long doctorId, Long recordId, String diagnosis) {
        String value = RecordRules.requireDiagnosis(diagnosis);
        ConsultationRecord consultation = consultations.findById(recordId)
                .orElseThrow(() -> new MediConnectException(ErrorCode.NOT_FOUND, "This record does not exist."));
        if (!doctorId.equals(consultation.getDoctorId())) {
            throw new MediConnectException(ErrorCode.FORBIDDEN, "This is not your record.");
        }
        consultation.setDiagnosis(value);
        return consultations.saveAndFlush(consultation).toDto();
    }

    /** Asks the Appointment module. It fails with NOT_FOUND itself when the appointment does not exist. */
    private AppointmentDto findAppointment(Long appointmentId) {
        IAppointmentService service = appointments.getIfAvailable();
        if (service == null) {
            throw new IllegalStateException("The Appointment module is not available.");
        }
        AppointmentDto appointment = service.getAppointment(appointmentId);
        if (appointment == null) {
            throw new MediConnectException(ErrorCode.NOT_FOUND, "This appointment does not exist.");
        }
        return appointment;
    }

        // ---- UC4.6 View patient record history ----

    @Override
    @Transactional(readOnly = true)
    public MedicalHistoryDto getOwnHistory(Long patientId) {
        return historyOf(patientId);
    }

    // ---- UC4.6 View a patient's past records ----

    @Override
    @Transactional(readOnly = true)
    public MedicalHistoryDto getPatientHistory(Long doctorId, Long patientId) {
        if (patientId == null) {
            throw RecordRules.invalid("Please choose the patient.");
        }
        IAppointmentService service = appointments.getIfAvailable();
        if (service == null) {
            throw new IllegalStateException("The Appointment module is not available.");
        }
        if (!service.hasAppointment(doctorId, patientId)) {
            throw new MediConnectException(ErrorCode.FORBIDDEN, "You do not have an appointment with this patient.");
        }
        return historyOf(patientId);
    }

    private MedicalHistoryDto historyOf(Long patientId) {
        UserDto patient = users.getUser(patientId);
        List<ConsultationRecordDto> history = consultations
                .findByPatientIdOrderByConsultedAtDescIdDesc(patientId).stream().map(ConsultationRecord::toDto)
                .toList();
        return new MedicalHistoryDto(patientId, patient.name(), getAllergies(patientId), history);
    }

    /** Two requests can both find the allergy free. The database then refuses the second one. */
    private Allergy save(Allergy allergy) {
        try {
            return allergies.saveAndFlush(allergy);
        } catch (DataIntegrityViolationException e) {
            throw alreadyRecorded();
        }
    }

    /** The same, for two doctors adding notes to the same appointment at the same moment. */
    private ConsultationRecord save(ConsultationRecord consultation) {
        try {
            return consultations.saveAndFlush(consultation);
        } catch (DataIntegrityViolationException e) {
            throw notesAlreadyAdded();
        }
    }

    private static MediConnectException alreadyRecorded() {
        return new MediConnectException(ErrorCode.CONFLICT, "You have already recorded this allergy.");
    }

    private static MediConnectException notesAlreadyAdded() {
        return new MediConnectException(ErrorCode.CONFLICT,
                "Notes are already added for this appointment. Update them instead.");
    }

    private static UnsupportedOperationException notBuilt(String useCase) {
        return new UnsupportedOperationException(useCase + " is not built yet.");
    }
}
