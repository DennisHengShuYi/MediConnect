package com.mediconnect.spring.records;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;

import com.mediconnect.api.ErrorCode;
import com.mediconnect.api.IAppointmentService;
import com.mediconnect.api.IMedicalRecordService;
import com.mediconnect.api.MediConnectException;
import com.mediconnect.api.dto.AppointmentDto;
import com.mediconnect.api.dto.AppointmentStatus;
import com.mediconnect.api.dto.ConsultationRecordDto;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/** UC4.5. Every test starts with one record that has notes (doctor 10) and no diagnosis. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class DiagnosisServiceTest {

    private static final long DOCTOR = 10;
    private static final long OTHER_DOCTOR = 11;
    private static final long APPOINTMENT = 100;
    private static final LocalDateTime COMPLETED_AT = LocalDateTime.of(2026, 12, 1, 10, 30);

    @Autowired
    IMedicalRecordService records;

    @Autowired
    ConsultationRecordRepository consultationRows;

    /** The mock from RecordsTestApp. */
    @Autowired
    IAppointmentService appointments;

    private ConsultationRecordDto consultation;

    @BeforeEach
    void startWithARecordWithNotes() {
        consultationRows.deleteAll();
        Mockito.reset(appointments);
        when(appointments.getAppointment(APPOINTMENT)).thenReturn(new AppointmentDto(APPOINTMENT, 20L,
                "Test Patient", DOCTOR, "Dr Test", COMPLETED_AT.minusMinutes(30), "Check-up",
                AppointmentStatus.COMPLETED, false, "https://meet.example/abc", COMPLETED_AT));
        consultation = records.addNotes(DOCTOR, APPOINTMENT, "Sore throat for three days.");
    }

    private static MediConnectException assertFails(ErrorCode code, Executable action) {
        MediConnectException e = assertThrows(MediConnectException.class, action);
        assertEquals(code, e.getCode(), e.getMessage());
        return e;
    }

    private String savedDiagnosis() {
        return consultationRows.findById(consultation.id()).orElseThrow().getDiagnosis();
    }

    @Test
    void aDoctorCanRecordTheDiagnosis() {
        assertNull(consultation.diagnosis());

        ConsultationRecordDto diagnosed = records.recordDiagnosis(DOCTOR, consultation.id(), "Viral pharyngitis");

        assertEquals("Viral pharyngitis", diagnosed.diagnosis());
        assertEquals(consultation.id(), diagnosed.id());
        assertEquals("Sore throat for three days.", diagnosed.notes());
        assertEquals("Viral pharyngitis", savedDiagnosis());
    }

    @Test
    void spacesAroundTheDiagnosisAreRemoved() {
        assertEquals("Viral pharyngitis", records.recordDiagnosis(DOCTOR, consultation.id(), "  Viral pharyngitis \n")
                .diagnosis());
    }

    @Test
    void theDiagnosisCanBeChangedLater() {
        records.recordDiagnosis(DOCTOR, consultation.id(), "Viral pharyngitis");

        records.recordDiagnosis(DOCTOR, consultation.id(), "Streptococcal pharyngitis");

        assertEquals("Streptococcal pharyngitis", savedDiagnosis());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\n\n"})
    void theDiagnosisIsRequired(String diagnosis) {
        assertFails(ErrorCode.VALIDATION, () -> records.recordDiagnosis(DOCTOR, consultation.id(), diagnosis));

        assertNull(savedDiagnosis());
    }

    @Test
    void theDiagnosisCanBeAsLongAsTheLimitButNotLonger() {
        records.recordDiagnosis(DOCTOR, consultation.id(), "a".repeat(RecordRules.DIAGNOSIS_LENGTH));

        MediConnectException e = assertFails(ErrorCode.VALIDATION, () -> records.recordDiagnosis(DOCTOR,
                consultation.id(), "b".repeat(RecordRules.DIAGNOSIS_LENGTH + 1)));

        assertTrue(e.getMessage().contains("too long"), e.getMessage());
        assertEquals("a".repeat(RecordRules.DIAGNOSIS_LENGTH), savedDiagnosis());
    }

    @Test
    void aRecordThatDoesNotExistIsNotFound() {
        assertFails(ErrorCode.NOT_FOUND, () -> records.recordDiagnosis(DOCTOR, 999L, "Viral pharyngitis"));
    }

    @Test
    void anotherDoctorCannotRecordTheDiagnosis() {
        assertFails(ErrorCode.FORBIDDEN,
                () -> records.recordDiagnosis(OTHER_DOCTOR, consultation.id(), "Viral pharyngitis"));

        assertNull(savedDiagnosis());
    }

    @Test
    void updatingTheNotesKeepsTheDiagnosis() {
        records.recordDiagnosis(DOCTOR, consultation.id(), "Viral pharyngitis");

        records.updateNotes(DOCTOR, consultation.id(), "Corrected notes");

        assertEquals("Viral pharyngitis", savedDiagnosis());
    }
}
