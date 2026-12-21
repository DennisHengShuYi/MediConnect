package com.mediconnect.osgi.records;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.sql.Connection;
import java.sql.SQLException;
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
import com.mediconnect.api.dto.MedicalHistoryDto;
import com.mediconnect.api.dto.Role;
import com.mediconnect.api.dto.UserDto;

import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

/** UC4.6 with the real SQL in a database in memory. Doctor 10 has an appointment with patient 20 only. */
class PatientHistoryServiceTest {

    private static final long DOCTOR = 10;
    private static final long OTHER_DOCTOR = 11;
    private static final long PATIENT = 20;
    private static final long OTHER_PATIENT = 21;
    private static final LocalDateTime FIRST_VISIT = LocalDateTime.of(2026, 11, 1, 9, 0);
    private static final LocalDateTime SECOND_VISIT = LocalDateTime.of(2026, 12, 5, 14, 30);

    private Connection keepsDatabaseAlive;
    private IAppointmentService appointments;
    private IUserService users;
    private IMedicalRecordService records;

    @BeforeEach
    void startWithAnEmptyDatabase() throws SQLException {
        JdbcDataSource database = new JdbcDataSource();
        database.setURL("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL");
        keepsDatabaseAlive = database.getConnection();
        appointments = mock(IAppointmentService.class);
        users = mock(IUserService.class);
        when(users.getUser(PATIENT)).thenReturn(person(PATIENT, "Test Patient"));
        when(users.getUser(OTHER_PATIENT)).thenReturn(person(OTHER_PATIENT, "Other Patient"));
        when(appointments.hasAppointment(DOCTOR, PATIENT)).thenReturn(true);
        records = new MedicalRecordServiceImpl(database, users, appointments);
    }

    @AfterEach
    void deleteTheDatabase() throws SQLException {
        keepsDatabaseAlive.close();
    }

    private static UserDto person(long id, String name) {
        return new UserDto(id, name, null, null, null, Role.PATIENT, null, null, null);
    }

    private static MediConnectException assertFails(ErrorCode code, Executable action) {
        MediConnectException e = assertThrows(MediConnectException.class, action);
        assertEquals(code, e.getCode(), e.getMessage());
        return e;
    }

    /** A completed appointment of this patient, with notes written by doctor 10. */
    private void addVisit(long appointmentId, long patientId, LocalDateTime completedAt, String notes) {
        when(appointments.getAppointment(appointmentId)).thenReturn(new AppointmentDto(appointmentId, patientId,
                "Test Patient", DOCTOR, "Dr Test", completedAt.minusMinutes(30), "Check-up",
                AppointmentStatus.COMPLETED, false, "https://meet.example/abc", completedAt));
        records.addNotes(DOCTOR, appointmentId, notes);
    }

    @Test
    void aDoctorWithAnAppointmentSeesTheHistory() {
        records.addAllergy(PATIENT, new AllergyRequest("Peanuts", AllergySeverity.SEVERE));
        records.addAllergy(PATIENT, new AllergyRequest("Aspirin", AllergySeverity.MILD));
        addVisit(100, PATIENT, FIRST_VISIT, "First visit");
        addVisit(101, PATIENT, SECOND_VISIT, "Second visit");

        MedicalHistoryDto history = records.getPatientHistory(DOCTOR, PATIENT);

        assertEquals(PATIENT, history.patientId());
        assertEquals("Test Patient", history.patientName());
        assertEquals(List.of("Aspirin", "Peanuts"), history.allergies().stream().map(AllergyDto::name).toList());
        assertEquals(List.of("Second visit", "First visit"),
                history.records().stream().map(ConsultationRecordDto::notes).toList());
    }

    @Test
    void aDoctorWithoutAnAppointmentWithThePatientIsForbidden() {
        records.addAllergy(OTHER_PATIENT, new AllergyRequest("Latex", AllergySeverity.MODERATE));

        assertFails(ErrorCode.FORBIDDEN, () -> records.getPatientHistory(DOCTOR, OTHER_PATIENT));

        verify(users, never()).getUser(OTHER_PATIENT);
    }

    @Test
    void anotherDoctorIsForbiddenEvenForThePatientOfDoctor10() {
        assertFails(ErrorCode.FORBIDDEN, () -> records.getPatientHistory(OTHER_DOCTOR, PATIENT));
    }

    @Test
    void thePatientIsRequired() {
        assertFails(ErrorCode.VALIDATION, () -> records.getPatientHistory(DOCTOR, null));
    }

    @Test
    void aPatientWithNothingRecordedHasAnEmptyHistory() {
        MedicalHistoryDto history = records.getPatientHistory(DOCTOR, PATIENT);

        assertEquals(List.of(), history.allergies());
        assertEquals(List.of(), history.records());
    }

    @Test
    void anAccountTheUserModuleRefusesIsPassedOn() {
        when(appointments.hasAppointment(DOCTOR, 99L)).thenReturn(true);
        when(users.getUser(99L)).thenThrow(new MediConnectException(ErrorCode.NOT_FOUND, "No such user."));

        assertFails(ErrorCode.NOT_FOUND, () -> records.getPatientHistory(DOCTOR, 99L));
    }

    @Test
    void withoutTheAppointmentModuleTheDoctorAddressFailsClearly() {
        JdbcDataSource noAppointmentsDb = new JdbcDataSource();
        noAppointmentsDb.setURL("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1");
        IMedicalRecordService withoutAppointments = new MedicalRecordServiceImpl(noAppointmentsDb, users);
        assertThrows(IllegalStateException.class, () -> withoutAppointments.getPatientHistory(DOCTOR, PATIENT));
    }
}
