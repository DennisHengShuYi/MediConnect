package com.mediconnect.spring.records;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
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
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * UC4.4. The Appointment module is made up: appointment 100 is a completed appointment of doctor 10 and
 * patient 20. Every test starts with no records.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class ConsultationNotesServiceTest {

    private static final long DOCTOR = 10;
    private static final long OTHER_DOCTOR = 11;
    private static final long PATIENT = 20;
    private static final long APPOINTMENT = 100;
    private static final LocalDateTime COMPLETED_AT = LocalDateTime.of(2026, 12, 1, 10, 30);

    @Autowired
    IMedicalRecordService records;

    @Autowired
    ConsultationRecordRepository consultationRows;

    /** The mock from RecordsTestApp. */
    @Autowired
    IAppointmentService appointments;

    @BeforeEach
    void startWithACompletedAppointment() {
        consultationRows.deleteAll();
        Mockito.reset(appointments);
        when(appointments.getAppointment(APPOINTMENT))
                .thenReturn(appointment(APPOINTMENT, DOCTOR, AppointmentStatus.COMPLETED, COMPLETED_AT));
    }

    private static AppointmentDto appointment(long id, long doctorId, AppointmentStatus status,
            LocalDateTime completedAt) {
        return new AppointmentDto(id, PATIENT, "Test Patient", doctorId, "Dr Test", COMPLETED_AT.minusMinutes(30),
                "Check-up", status, false, "https://meet.example/abc", completedAt);
    }

    private static MediConnectException assertFails(ErrorCode code, Executable action) {
        MediConnectException e = assertThrows(MediConnectException.class, action);
        assertEquals(code, e.getCode(), e.getMessage());
        return e;
    }

    @Test
    void aDoctorCanAddNotesAfterTheAppointmentIsCompleted() {
        ConsultationRecordDto consultation = records.addNotes(DOCTOR, APPOINTMENT, "Fever for two days. Rest and fluids.");

        assertNotNull(consultation.id());
        assertEquals(APPOINTMENT, consultation.appointmentId());
        assertEquals(DOCTOR, consultation.doctorId());
        assertEquals("Dr Test", consultation.doctorName());
        assertEquals(COMPLETED_AT, consultation.consultedAt());
        assertEquals("Fever for two days. Rest and fluids.", consultation.notes());
        assertNull(consultation.diagnosis());
        assertEquals(1, consultationRows.count());
        assertEquals(PATIENT, consultationRows.findById(consultation.id()).orElseThrow().getPatientId());
    }

    @Test
    void theNotesAreTrimmedButLinesInsideAreKept() {
        ConsultationRecordDto consultation = records.addNotes(DOCTOR, APPOINTMENT, "  Line one\nLine two \n\n");

        assertEquals("Line one\nLine two", consultation.notes());
    }

    @Test
    void theDateFallsBackToTheStartTimeWhenTheAppointmentHasNoCompletionTime() {
        when(appointments.getAppointment(APPOINTMENT))
                .thenReturn(appointment(APPOINTMENT, DOCTOR, AppointmentStatus.COMPLETED, null));

        assertEquals(COMPLETED_AT.minusMinutes(30), records.addNotes(DOCTOR, APPOINTMENT, "Notes").consultedAt());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\n\n"})
    void theNotesAreRequired(String notes) {
        assertFails(ErrorCode.VALIDATION, () -> records.addNotes(DOCTOR, APPOINTMENT, notes));

        assertEquals(0, consultationRows.count());
    }

    @Test
    void theNotesCanBeAsLongAsTheLimitButNotLonger() {
        records.addNotes(DOCTOR, APPOINTMENT, "a".repeat(RecordRules.NOTES_LENGTH));
        consultationRows.deleteAll();

        MediConnectException e = assertFails(ErrorCode.VALIDATION,
                () -> records.addNotes(DOCTOR, APPOINTMENT, "a".repeat(RecordRules.NOTES_LENGTH + 1)));

        assertTrue(e.getMessage().contains("too long"), e.getMessage());
    }

    @Test
    void theAppointmentIsRequired() {
        assertFails(ErrorCode.VALIDATION, () -> records.addNotes(DOCTOR, null, "Notes"));
    }

    @ParameterizedTest
    @EnumSource(value = AppointmentStatus.class, names = "COMPLETED", mode = EnumSource.Mode.EXCLUDE)
    void theAppointmentMustBeCompleted(AppointmentStatus status) {
        when(appointments.getAppointment(APPOINTMENT)).thenReturn(appointment(APPOINTMENT, DOCTOR, status, null));

        assertFails(ErrorCode.CONFLICT, () -> records.addNotes(DOCTOR, APPOINTMENT, "Notes"));

        assertEquals(0, consultationRows.count());
    }

    @Test
    void anotherDoctorCannotAddNotes() {
        assertFails(ErrorCode.FORBIDDEN, () -> records.addNotes(OTHER_DOCTOR, APPOINTMENT, "Notes"));

        assertEquals(0, consultationRows.count());
    }

    @Test
    void anAppointmentThatDoesNotExistIsNotFound() {
        when(appointments.getAppointment(999L)).thenReturn(null);

        assertFails(ErrorCode.NOT_FOUND, () -> records.addNotes(DOCTOR, 999L, "Notes"));
    }

    @Test
    void whatTheAppointmentModuleRefusesIsPassedOn() {
        when(appointments.getAppointment(999L))
                .thenThrow(new MediConnectException(ErrorCode.NOT_FOUND, "No such appointment."));

        assertFails(ErrorCode.NOT_FOUND, () -> records.addNotes(DOCTOR, 999L, "Notes"));
    }

    @Test
    void anAppointmentGetsOnlyOneRecord() {
        records.addNotes(DOCTOR, APPOINTMENT, "First notes");

        assertFails(ErrorCode.CONFLICT, () -> records.addNotes(DOCTOR, APPOINTMENT, "Second notes"));

        assertEquals(1, consultationRows.count());
    }

    @Test
    void aDoctorCanUpdateTheirOwnNotes() {
        ConsultationRecordDto consultation = records.addNotes(DOCTOR, APPOINTMENT, "First notes");

        ConsultationRecordDto updated = records.updateNotes(DOCTOR, consultation.id(), "  Corrected notes ");

        assertEquals(consultation.id(), updated.id());
        assertEquals("Corrected notes", updated.notes());
        assertEquals("Corrected notes", consultationRows.findById(consultation.id()).orElseThrow().getNotes());
    }

    @Test
    void updatedNotesMustStillBeValid() {
        ConsultationRecordDto consultation = records.addNotes(DOCTOR, APPOINTMENT, "First notes");

        assertFails(ErrorCode.VALIDATION, () -> records.updateNotes(DOCTOR, consultation.id(), "  "));

        assertEquals("First notes", consultationRows.findById(consultation.id()).orElseThrow().getNotes());
    }

    @Test
    void aRecordThatDoesNotExistIsNotFound() {
        assertFails(ErrorCode.NOT_FOUND, () -> records.updateNotes(DOCTOR, 999L, "Notes"));
    }

    @Test
    void anotherDoctorCannotUpdateTheNotes() {
        ConsultationRecordDto consultation = records.addNotes(DOCTOR, APPOINTMENT, "First notes");

        assertFails(ErrorCode.FORBIDDEN, () -> records.updateNotes(OTHER_DOCTOR, consultation.id(), "Changed"));

        assertEquals("First notes", consultationRows.findById(consultation.id()).orElseThrow().getNotes());
    }
}
