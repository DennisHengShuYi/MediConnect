package com.mediconnect.osgi.records;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import com.mediconnect.api.ErrorCode;
import com.mediconnect.api.IAppointmentService;
import com.mediconnect.api.IMedicalRecordService;
import com.mediconnect.api.IUserService;
import com.mediconnect.api.MediConnectException;
import com.mediconnect.api.dto.AllergyDto;
import com.mediconnect.api.dto.AllergyRequest;
import com.mediconnect.api.dto.AllergySeverity;
import com.mediconnect.api.dto.AppointmentDto;
import com.mediconnect.api.dto.AppointmentStatus;
import com.mediconnect.api.dto.ConsultationRecordDto;

import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Runs the real SQL in a database in memory. Each test gets its own empty one. The Appointment module is made
 * up: appointment 100 is a completed appointment of doctor 10 and patient 20.
 */
class MedicalRecordServiceImplTest {

    private static final long DOCTOR = 10;
    private static final long OTHER_DOCTOR = 11;
    private static final long PATIENT = 20;
    private static final long OTHER_PATIENT = 21;
    private static final long APPOINTMENT = 100;
    private static final LocalDateTime COMPLETED_AT = LocalDateTime.of(2026, 12, 1, 10, 30);

    private JdbcDataSource database;
    private Connection keepsDatabaseAlive;
    private IAppointmentService appointments;
    private IMedicalRecordService records;

    @BeforeEach
    void startWithAnEmptyDatabase() throws SQLException {
        database = new JdbcDataSource();
        database.setURL("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL");
        keepsDatabaseAlive = database.getConnection();
        appointments = mock(IAppointmentService.class);
        when(appointments.getAppointment(APPOINTMENT))
                .thenReturn(appointment(APPOINTMENT, DOCTOR, AppointmentStatus.COMPLETED, COMPLETED_AT));
        records = new MedicalRecordServiceImpl(database, mock(IUserService.class), appointments);

    }

    @AfterEach
    void deleteTheDatabase() throws SQLException {
        keepsDatabaseAlive.close();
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

    private AllergyDto add(long patientId, String name, AllergySeverity severity) {
        return records.addAllergy(patientId, new AllergyRequest(name, severity));
    }

    private int count(String table) throws SQLException {
        try (Connection connection = database.getConnection();
                Statement statement = connection.createStatement();
                ResultSet rows = statement.executeQuery("SELECT COUNT(*) FROM " + table)) {
            rows.next();
            return rows.getInt(1);
        }
    }

    // ---- start ----

    @Test
    void keepsItsDataWhenItStartsAgain() {
        AllergyDto saved = add(PATIENT, "Penicillin", AllergySeverity.SEVERE);

        IMedicalRecordService restarted = new MedicalRecordServiceImpl(database, mock(IUserService.class), appointments);

        assertEquals(List.of(saved), restarted.getAllergies(PATIENT));
    }

    @Test
    void theAllergiesWorkWithoutTheAppointmentModule() {
        IMedicalRecordService withoutAppointments = new MedicalRecordServiceImpl(database, mock(IUserService.class));

        assertEquals("Penicillin", withoutAppointments.addAllergy(PATIENT,
                new AllergyRequest("Penicillin", AllergySeverity.MILD)).name());
        assertThrows(IllegalStateException.class, () -> withoutAppointments.addNotes(DOCTOR, APPOINTMENT, "Notes"));
    }

    // ---- UC4.1 ----

    @Test
    void aPatientCanRecordAnAllergy() {
        AllergyDto allergy = add(PATIENT, "Penicillin", AllergySeverity.SEVERE);

        assertNotNull(allergy.id());
        assertEquals("Penicillin", allergy.name());
        assertEquals(AllergySeverity.SEVERE, allergy.severity());
        assertEquals(List.of(allergy), records.getAllergies(PATIENT));
    }

    @Test
    void spacesAroundTheNameAreRemoved() {
        assertEquals("Penicillin", add(PATIENT, "  Penicillin  ", AllergySeverity.MILD).name());
    }

    @Test
    void savesTextThatLooksLikeSqlExactlyAsTyped() throws SQLException {
        add(PATIENT, "Keep me", AllergySeverity.MILD);
        String name = "'); DROP TABLE allergy; -- \"it's\"";

        AllergyDto saved = add(PATIENT, name, AllergySeverity.MILD);

        assertEquals(name, saved.name());
        assertEquals(2, count("allergy"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"Penicillin", "PENICILLIN", "penicillin", " Penicillin "})
    void theSameAllergyTwiceIsAConflict(String secondTime) {
        add(PATIENT, "Penicillin", AllergySeverity.SEVERE);

        assertFails(ErrorCode.CONFLICT, () -> add(PATIENT, secondTime, AllergySeverity.MILD));

        assertEquals(1, records.getAllergies(PATIENT).size());
    }

    @Test
    void twoPatientsCanHaveTheSameAllergy() {
        add(PATIENT, "Penicillin", AllergySeverity.SEVERE);
        add(OTHER_PATIENT, "Penicillin", AllergySeverity.MILD);

        assertEquals(AllergySeverity.SEVERE, records.getAllergies(PATIENT).get(0).severity());
        assertEquals(AllergySeverity.MILD, records.getAllergies(OTHER_PATIENT).get(0).severity());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "   "})
    void theNameIsRequired(String name) {
        assertFails(ErrorCode.VALIDATION, () -> add(PATIENT, name, AllergySeverity.MILD));
    }

    @Test
    void theSeverityIsRequired() {
        assertFails(ErrorCode.VALIDATION, () -> add(PATIENT, "Penicillin", null));
    }

    @Test
    void thereMustBeAnAllergy() {
        assertFails(ErrorCode.VALIDATION, () -> records.addAllergy(PATIENT, null));
    }

    @Test
    void theNameCanBeAsLongAsTheLimitButNotLonger() {
        add(PATIENT, "a".repeat(RecordRules.ALLERGY_NAME_LENGTH), AllergySeverity.MILD);

        MediConnectException e = assertFails(ErrorCode.VALIDATION,
                () -> add(PATIENT, "b".repeat(RecordRules.ALLERGY_NAME_LENGTH + 1), AllergySeverity.MILD));

        assertTrue(e.getMessage().contains("too long"), e.getMessage());
    }

    @Test
    void aPatientOnlySeesTheirOwnAllergiesSortedByName() {
        add(PATIENT, "Peanuts", AllergySeverity.SEVERE);
        add(PATIENT, "Aspirin", AllergySeverity.MILD);
        add(OTHER_PATIENT, "Latex", AllergySeverity.MODERATE);

        List<String> names = records.getAllergies(PATIENT).stream().map(AllergyDto::name).toList();

        assertEquals(List.of("Aspirin", "Peanuts"), names);
        assertEquals(List.of(), records.getAllergies(99L));
    }

    @Test
    void aPatientCanRemoveAnAllergyAndRecordItAgain() {
        AllergyDto allergy = add(PATIENT, "Penicillin", AllergySeverity.SEVERE);

        records.removeAllergy(PATIENT, allergy.id());

        assertEquals(List.of(), records.getAllergies(PATIENT));
        add(PATIENT, "Penicillin", AllergySeverity.SEVERE);
    }

    @Test
    void anAllergyThatIsAlreadyRemovedIsNotFound() {
        AllergyDto allergy = add(PATIENT, "Penicillin", AllergySeverity.SEVERE);
        records.removeAllergy(PATIENT, allergy.id());

        assertFails(ErrorCode.NOT_FOUND, () -> records.removeAllergy(PATIENT, allergy.id()));
    }

    @Test
    void aPatientCannotRemoveTheAllergyOfSomeoneElse() {
        AllergyDto allergy = add(PATIENT, "Penicillin", AllergySeverity.SEVERE);

        assertFails(ErrorCode.NOT_FOUND, () -> records.removeAllergy(OTHER_PATIENT, allergy.id()));

        assertEquals(1, records.getAllergies(PATIENT).size());
    }

    // ---- UC4.4 ----

    @Test
    void aDoctorCanAddNotesAfterTheAppointmentIsCompleted() throws SQLException {
        ConsultationRecordDto consultation = records.addNotes(DOCTOR, APPOINTMENT, "Fever for two days. Rest and fluids.");

        assertNotNull(consultation.id());
        assertEquals(APPOINTMENT, consultation.appointmentId());
        assertEquals(DOCTOR, consultation.doctorId());
        assertEquals("Dr Test", consultation.doctorName());
        assertEquals(COMPLETED_AT, consultation.consultedAt());
        assertEquals("Fever for two days. Rest and fluids.", consultation.notes());
        assertNull(consultation.diagnosis());
        assertEquals(1, count("consultation_record"));
    }

    @Test
    void theNotesAreTrimmedButLinesInsideAreKept() {
        assertEquals("Line one\nLine two", records.addNotes(DOCTOR, APPOINTMENT, "  Line one\nLine two \n\n").notes());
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
    void theNotesAreRequired(String notes) throws SQLException {
        assertFails(ErrorCode.VALIDATION, () -> records.addNotes(DOCTOR, APPOINTMENT, notes));

        assertEquals(0, count("consultation_record"));
    }

    @Test
    void theNotesCanBeAsLongAsTheLimitButNotLonger() throws SQLException {
        records.addNotes(DOCTOR, APPOINTMENT, "a".repeat(RecordRules.NOTES_LENGTH));
        assertEquals(1, count("consultation_record"));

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
    void theAppointmentMustBeCompleted(AppointmentStatus status) throws SQLException {
        when(appointments.getAppointment(APPOINTMENT)).thenReturn(appointment(APPOINTMENT, DOCTOR, status, null));

        assertFails(ErrorCode.CONFLICT, () -> records.addNotes(DOCTOR, APPOINTMENT, "Notes"));

        assertEquals(0, count("consultation_record"));
    }

    @Test
    void anotherDoctorCannotAddNotes() throws SQLException {
        assertFails(ErrorCode.FORBIDDEN, () -> records.addNotes(OTHER_DOCTOR, APPOINTMENT, "Notes"));

        assertEquals(0, count("consultation_record"));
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
    void anAppointmentGetsOnlyOneRecord() throws SQLException {
        records.addNotes(DOCTOR, APPOINTMENT, "First notes");

        assertFails(ErrorCode.CONFLICT, () -> records.addNotes(DOCTOR, APPOINTMENT, "Second notes"));

        assertEquals(1, count("consultation_record"));
    }

    @Test
    void aDoctorCanUpdateTheirOwnNotes() {
        ConsultationRecordDto consultation = records.addNotes(DOCTOR, APPOINTMENT, "First notes");

        ConsultationRecordDto updated = records.updateNotes(DOCTOR, consultation.id(), "  Corrected notes ");

        assertEquals(consultation.id(), updated.id());
        assertEquals("Corrected notes", updated.notes());
        assertEquals(DOCTOR, updated.doctorId());
        assertEquals(COMPLETED_AT, updated.consultedAt());
    }

    @Test
    void updatedNotesAreSaved() throws SQLException {
        ConsultationRecordDto consultation = records.addNotes(DOCTOR, APPOINTMENT, "First notes");

        records.updateNotes(DOCTOR, consultation.id(), "Corrected notes");

        assertEquals("Corrected notes", savedNotes(consultation.id()));
    }

    @Test
    void updatedNotesMustStillBeValid() throws SQLException {
        ConsultationRecordDto consultation = records.addNotes(DOCTOR, APPOINTMENT, "First notes");

        assertFails(ErrorCode.VALIDATION, () -> records.updateNotes(DOCTOR, consultation.id(), "  "));

        assertEquals("First notes", savedNotes(consultation.id()));
    }

    @Test
    void aRecordThatDoesNotExistIsNotFound() {
        assertFails(ErrorCode.NOT_FOUND, () -> records.updateNotes(DOCTOR, 999L, "Notes"));
    }

    @Test
    void anotherDoctorCannotUpdateTheNotes() throws SQLException {
        ConsultationRecordDto consultation = records.addNotes(DOCTOR, APPOINTMENT, "First notes");

        assertFails(ErrorCode.FORBIDDEN, () -> records.updateNotes(OTHER_DOCTOR, consultation.id(), "Changed"));

        assertEquals("First notes", savedNotes(consultation.id()));
    }

    private String savedNotes(Long recordId) throws SQLException {
        try (Connection connection = database.getConnection();
                Statement statement = connection.createStatement();
                ResultSet rows = statement.executeQuery("SELECT notes FROM consultation_record WHERE id = " + recordId)) {
            rows.next();
            return rows.getString(1);
        }
    }
}
