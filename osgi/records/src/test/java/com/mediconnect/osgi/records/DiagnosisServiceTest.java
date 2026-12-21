package com.mediconnect.osgi.records;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
import java.util.UUID;
import javax.sql.DataSource;

import com.mediconnect.api.ErrorCode;
import com.mediconnect.api.IAppointmentService;
import com.mediconnect.api.IMedicalRecordService;
import com.mediconnect.api.IUserService;
import com.mediconnect.api.MediConnectException;
import com.mediconnect.api.dto.AppointmentDto;
import com.mediconnect.api.dto.AppointmentStatus;
import com.mediconnect.api.dto.ConsultationRecordDto;

import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/** UC4.5 with the real SQL in a database in memory. Every test starts with one record with notes (doctor 10). */
class DiagnosisServiceTest {

    private static final long DOCTOR = 10;
    private static final long OTHER_DOCTOR = 11;
    private static final long APPOINTMENT = 100;
    private static final LocalDateTime COMPLETED_AT = LocalDateTime.of(2026, 12, 1, 10, 30);

    private JdbcDataSource database;
    private Connection keepsDatabaseAlive;
    private IMedicalRecordService records;
    private ConsultationRecordDto consultation;

    /**
     * The only place that builds the service. If the constructor of MedicalRecordServiceImpl takes more
     * parameters (for example the user service for UC4.2), change this one method.
     */
    private static IMedicalRecordService newService(DataSource database, IAppointmentService appointments) {
        return new MedicalRecordServiceImpl(database, mock(IUserService.class), appointments);
    }


    @BeforeEach
    void startWithARecordWithNotes() throws SQLException {
        database = new JdbcDataSource();
        database.setURL("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL");
        keepsDatabaseAlive = database.getConnection();
        IAppointmentService appointments = mock(IAppointmentService.class);
        when(appointments.getAppointment(APPOINTMENT)).thenReturn(new AppointmentDto(APPOINTMENT, 20L,
                "Test Patient", DOCTOR, "Dr Test", COMPLETED_AT.minusMinutes(30), "Check-up",
                AppointmentStatus.COMPLETED, false, "https://meet.example/abc", COMPLETED_AT));
        records = newService(database, appointments);
        consultation = records.addNotes(DOCTOR, APPOINTMENT, "Sore throat for three days.");
    }

    @AfterEach
    void deleteTheDatabase() throws SQLException {
        keepsDatabaseAlive.close();
    }

    private static MediConnectException assertFails(ErrorCode code, Executable action) {
        MediConnectException e = assertThrows(MediConnectException.class, action);
        assertEquals(code, e.getCode(), e.getMessage());
        return e;
    }

    private String savedDiagnosis() throws SQLException {
        try (Connection connection = database.getConnection();
                Statement statement = connection.createStatement();
                ResultSet rows = statement
                        .executeQuery("SELECT diagnosis FROM consultation_record WHERE id = " + consultation.id())) {
            rows.next();
            return rows.getString(1);
        }
    }

    @Test
    void aDoctorCanRecordTheDiagnosis() throws SQLException {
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
    void theDiagnosisCanBeChangedLater() throws SQLException {
        records.recordDiagnosis(DOCTOR, consultation.id(), "Viral pharyngitis");

        records.recordDiagnosis(DOCTOR, consultation.id(), "Streptococcal pharyngitis");

        assertEquals("Streptococcal pharyngitis", savedDiagnosis());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\n\n"})
    void theDiagnosisIsRequired(String diagnosis) throws SQLException {
        assertFails(ErrorCode.VALIDATION, () -> records.recordDiagnosis(DOCTOR, consultation.id(), diagnosis));

        assertNull(savedDiagnosis());
    }

    @Test
    void theDiagnosisCanBeAsLongAsTheLimitButNotLonger() throws SQLException {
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
    void anotherDoctorCannotRecordTheDiagnosis() throws SQLException {
        assertFails(ErrorCode.FORBIDDEN,
                () -> records.recordDiagnosis(OTHER_DOCTOR, consultation.id(), "Viral pharyngitis"));

        assertNull(savedDiagnosis());
    }

    @Test
    void updatingTheNotesKeepsTheDiagnosis() throws SQLException {
        records.recordDiagnosis(DOCTOR, consultation.id(), "Viral pharyngitis");

        records.updateNotes(DOCTOR, consultation.id(), "Corrected notes");

        assertEquals("Viral pharyngitis", savedDiagnosis());
    }
}
