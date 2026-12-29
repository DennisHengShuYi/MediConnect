package com.mediconnect.osgi.records;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.UUID;

import com.mediconnect.api.ErrorCode;
import com.mediconnect.api.IAppointmentService;
import com.mediconnect.api.IMedicalRecordService;
import com.mediconnect.api.IUserService;
import com.mediconnect.api.MediConnectException;
import com.mediconnect.api.dto.AllergyRequest;
import com.mediconnect.api.dto.AllergySeverity;
import com.mediconnect.api.dto.AppointmentDto;
import com.mediconnect.api.dto.AppointmentStatus;
import com.mediconnect.api.dto.Role;
import com.mediconnect.api.dto.UserDto;

import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** UC4.3 with the real SQL in a database in memory. The User and Appointment modules are made up. */
class PdfExportServiceTest {

    private static final long DOCTOR = 10;
    private static final long PATIENT = 20;
    private static final long OTHER_PATIENT = 21;

    private Connection keepsDatabaseAlive;
    private IAppointmentService appointments;
    private IMedicalRecordService records;

    @BeforeEach
    void startWithAnEmptyDatabase() throws SQLException {
        JdbcDataSource database = new JdbcDataSource();
        database.setURL("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL");
        keepsDatabaseAlive = database.getConnection();
        appointments = mock(IAppointmentService.class);
        IUserService users = mock(IUserService.class);
        when(users.getUser(PATIENT)).thenReturn(person(PATIENT, "Test Patient"));
        when(users.getUser(OTHER_PATIENT)).thenReturn(person(OTHER_PATIENT, "Other Patient"));
        records = new MedicalRecordServiceImpl(database, users, appointments);
    }

    @AfterEach
    void deleteTheDatabase() throws SQLException {
        keepsDatabaseAlive.close();
    }

    private static UserDto person(long id, String name) {
        return new UserDto(id, name, null, null, null, Role.PATIENT, null, null, null);
    }

    private void addVisit(long appointmentId, long patientId, String notes) {
        LocalDateTime completedAt = LocalDateTime.of(2026, 12, 1, 10, 30).plusDays(appointmentId);
        when(appointments.getAppointment(appointmentId)).thenReturn(new AppointmentDto(appointmentId, patientId,
                "Test Patient", DOCTOR, "Dr Test", completedAt.minusMinutes(30), "Check-up",
                AppointmentStatus.COMPLETED, false, "https://meet.example/abc", completedAt));
        records.addNotes(DOCTOR, appointmentId, notes);
    }

    private String exported(long patientId) {
        return new String(records.exportHistoryAsPdf(patientId), StandardCharsets.ISO_8859_1);
    }

    @Test
    void aPatientWithRecordsGetsAPdfWithThem() {
        records.addAllergy(PATIENT, new AllergyRequest("Penicillin", AllergySeverity.SEVERE));
        addVisit(100, PATIENT, "Rest and fluids");

        String pdf = exported(PATIENT);

        assertTrue(pdf.startsWith("%PDF-1.4"));
        assertTrue(pdf.contains("(Patient: Test Patient)"));
        assertTrue(pdf.contains("Penicillin"));
        assertTrue(pdf.contains("(Notes: Rest and fluids)"));
        assertTrue(pdf.contains("Dr Test"));
    }

    @Test
    void thePdfHasOnlyTheRecordsOfThisPatient() {
        addVisit(100, PATIENT, "Mine");
        addVisit(101, OTHER_PATIENT, "Theirs");

        String pdf = exported(PATIENT);

        assertTrue(pdf.contains("(Notes: Mine)"));
        assertFalse(pdf.contains("Theirs"));
    }

    @Test
    void aPatientWithoutRecordsGetsNotFound() {
        MediConnectException e = assertThrows(MediConnectException.class, () -> records.exportHistoryAsPdf(PATIENT));

        assertEquals(ErrorCode.NOT_FOUND, e.getCode());
    }

    @Test
    void allergiesAloneAreNotEnoughForAPdf() {
        records.addAllergy(PATIENT, new AllergyRequest("Penicillin", AllergySeverity.SEVERE));

        MediConnectException e = assertThrows(MediConnectException.class, () -> records.exportHistoryAsPdf(PATIENT));

        assertEquals(ErrorCode.NOT_FOUND, e.getCode());
    }
}
