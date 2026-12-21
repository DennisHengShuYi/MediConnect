package com.mediconnect.osgi.records;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import javax.sql.DataSource;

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
import com.mediconnect.api.dto.UserDto;

import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.osgi.service.component.annotations.ReferenceCardinality;
import org.osgi.service.component.annotations.ReferencePolicy;

/**
 * Allergies and consultation records. {@code @Component} lets other classes ask for an
 * {@link IMedicalRecordService}, like {@code @Service} in Spring Boot. The comments in the interface name the
 * use case of each method.
 */
@Component(service = IMedicalRecordService.class)
public class MedicalRecordServiceImpl implements IMedicalRecordService {

    /** The tables of the Spring Boot version: the class Allergy is allergy, and the field patientId is patient_id. */
    private static final List<String> TABLES = List.of("""
            CREATE TABLE IF NOT EXISTS allergy (
                id BIGINT AUTO_INCREMENT PRIMARY KEY,
                patient_id BIGINT NOT NULL,
                name VARCHAR(100) NOT NULL,
                severity VARCHAR(20) NOT NULL,
                UNIQUE (patient_id, name)
            )""", """
            CREATE TABLE IF NOT EXISTS consultation_record (
                id BIGINT AUTO_INCREMENT PRIMARY KEY,
                appointment_id BIGINT NOT NULL UNIQUE,
                patient_id BIGINT NOT NULL,
                doctor_id BIGINT NOT NULL,
                doctor_name VARCHAR(100),
                consulted_at DATETIME(6) NOT NULL,
                notes VARCHAR(5000) NOT NULL,
                diagnosis VARCHAR(1000)
            )""");

    private final DataSource database;
    private final IUserService users;

    /**
     * The Appointment module is not built yet. A normal reference would keep this whole component waiting for it,
     * and the allergies would not work either. An optional, dynamic reference starts this component without it
     * and fills the field in when the Appointment module appears. When Module 3 is merged, ask for it in the
     * constructor like the database: {@code @Reference(name = "appointments") IAppointmentService appointments}.
     */
    @Reference(name = "appointments", cardinality = ReferenceCardinality.OPTIONAL,
            policy = ReferencePolicy.DYNAMIC)
    private volatile IAppointmentService appointments;

    /** Karaf passes in the shared database and user service, and creates the tables when the module starts. */
    @Activate
    public MedicalRecordServiceImpl(
            @Reference(name = "database", target = "(osgi.jndi.service.name=mediconnect)") DataSource database,
            @Reference(name = "users") IUserService users) {
        this.database = database;
        this.users = users;
        createTables();
    }

    /** For tests that pass in both the user service and appointment service. Karaf uses the @Activate constructor. */
    MedicalRecordServiceImpl(DataSource database, IUserService users, IAppointmentService appointments) {
        this.database = database;
        this.users = users;
        this.appointments = appointments;
        createTables();
    }

    private void createTables() {
        try (Connection connection = database.getConnection(); Statement statement = connection.createStatement()) {
            for (String table : TABLES) {
                statement.execute(table);
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Could not create the tables of the Records module", e);
        }
    }

    // ---- UC4.1 Record allergies ----

    @Override
    public AllergyDto addAllergy(Long patientId, AllergyRequest request) {
        if (request == null) {
            throw RecordRules.invalid("Please enter the allergy.");
        }
        String name = RecordRules.requireAllergyName(request.name());
        AllergySeverity severity = RecordRules.requireSeverity(request.severity());
        try (Connection connection = database.getConnection()) {
            if (exists(connection, "SELECT 1 FROM allergy WHERE patient_id = ? AND LOWER(name) = LOWER(?)",
                    patientId, name)) {
                throw alreadyRecorded();
            }
            long id = insert(connection, "INSERT INTO allergy (patient_id, name, severity) VALUES (?, ?, ?)",
                    patientId, name, severity.name());
            return new AllergyDto(id, name, severity);
        } catch (SQLIntegrityConstraintViolationException e) {
            // Two requests can both find the allergy free. The database then refuses the second one.
            throw alreadyRecorded();
        } catch (SQLException e) {
            throw new IllegalStateException("Could not save the allergy", e);
        }
    }

    @Override
    public void removeAllergy(Long patientId, Long allergyId) {
        // Looks in this patient's allergies only, so nobody can remove the allergy of someone else.
        String sql = "DELETE FROM allergy WHERE id = ? AND patient_id = ?";
        try (Connection connection = database.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            bind(statement, allergyId, patientId);
            if (statement.executeUpdate() == 0) {
                throw new MediConnectException(ErrorCode.NOT_FOUND, "This allergy does not exist.");
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Could not remove the allergy", e);
        }
    }

    @Override
    public List<AllergyDto> getAllergies(Long patientId) {
        String sql = "SELECT id, name, severity FROM allergy WHERE patient_id = ? ORDER BY name, id";
        try (Connection connection = database.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            bind(statement, patientId);
            try (ResultSet rows = statement.executeQuery()) {
                List<AllergyDto> allergies = new ArrayList<>();
                while (rows.next()) {
                    allergies.add(new AllergyDto(rows.getLong("id"), rows.getString("name"),
                            AllergySeverity.valueOf(rows.getString("severity"))));
                }
                return List.copyOf(allergies);
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Could not read the allergies", e);
        }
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
        LocalDateTime consultedAt = appointment.completedAt() != null ? appointment.completedAt()
                : appointment.startTime();
        try (Connection connection = database.getConnection()) {
            if (exists(connection, "SELECT 1 FROM consultation_record WHERE appointment_id = ?", appointmentId)) {
                throw notesAlreadyAdded();
            }
            long id = insert(connection, """
                    INSERT INTO consultation_record
                        (appointment_id, patient_id, doctor_id, doctor_name, consulted_at, notes)
                    VALUES (?, ?, ?, ?, ?, ?)""", appointmentId, appointment.patientId(), doctorId,
                    appointment.doctorName(), consultedAt, text);
            return new ConsultationRecordDto(id, appointmentId, doctorId, appointment.doctorName(), consultedAt,
                    text, null);
        } catch (SQLIntegrityConstraintViolationException e) {
            // Two doctors adding notes to the same appointment at the same moment.
            throw notesAlreadyAdded();
        } catch (SQLException e) {
            throw new IllegalStateException("Could not save the notes", e);
        }
    }

    @Override
    public ConsultationRecordDto updateNotes(Long doctorId, Long recordId, String notes) {
        String text = RecordRules.requireNotes(notes);
        try (Connection connection = database.getConnection()) {
            ConsultationRecordDto existing = findRecord(connection, recordId);
            if (!doctorId.equals(existing.doctorId())) {
                throw new MediConnectException(ErrorCode.FORBIDDEN, "This is not your record.");
            }
            try (PreparedStatement statement = connection
                    .prepareStatement("UPDATE consultation_record SET notes = ? WHERE id = ?")) {
                bind(statement, text, recordId);
                statement.executeUpdate();
            }
            return new ConsultationRecordDto(existing.id(), existing.appointmentId(), existing.doctorId(),
                    existing.doctorName(), existing.consultedAt(), text, existing.diagnosis());
        } catch (SQLException e) {
            throw new IllegalStateException("Could not update the notes", e);
        }
    }

    // ---- UC4.2 View own record history ----

    @Override
    public MedicalHistoryDto getOwnHistory(Long patientId) {
        return historyOf(patientId);
    }

    // ---- UC4.5 Record diagnosis ----

    @Override
    public ConsultationRecordDto recordDiagnosis(Long doctorId, Long recordId, String diagnosis) {
        String value = RecordRules.requireDiagnosis(diagnosis);
        try (Connection connection = database.getConnection()) {
            ConsultationRecordDto existing = findRecord(connection, recordId);
            if (!doctorId.equals(existing.doctorId())) {
                throw new MediConnectException(ErrorCode.FORBIDDEN, "This is not your record.");
            }
            try (PreparedStatement statement = connection
                    .prepareStatement("UPDATE consultation_record SET diagnosis = ? WHERE id = ?")) {
                bind(statement, value, recordId);
                statement.executeUpdate();
            }
            return new ConsultationRecordDto(existing.id(), existing.appointmentId(), existing.doctorId(),
                    existing.doctorName(), existing.consultedAt(), existing.notes(), value);
        } catch (SQLException e) {
            throw new IllegalStateException("Could not save the diagnosis", e);
        }
    }

    // ---- UC4.6 View a patient's past records ----

    @Override
    public MedicalHistoryDto getPatientHistory(Long doctorId, Long patientId) {
        if (patientId == null) {
            throw RecordRules.invalid("Please choose the patient.");
        }
        IAppointmentService service = appointments;
        if (service == null) {
            throw new IllegalStateException("The Appointment module is not available.");
        }
        if (!service.hasAppointment(doctorId, patientId)) {
            throw new MediConnectException(ErrorCode.FORBIDDEN, "You do not have an appointment with this patient.");
        }
        return historyOf(patientId);
    }

    // ---- UC4.3 Download the medical record as a PDF ----

    @Override
    public byte[] exportHistoryAsPdf(Long patientId) {
        MedicalHistoryDto history = getOwnHistory(patientId);
        if (history.records().isEmpty()) {
            throw new MediConnectException(ErrorCode.NOT_FOUND, "You have no medical records to download.");
        }
        return HistoryPdf.create(history, LocalDate.now());
    }

    // ---- helpers ----

    private MedicalHistoryDto historyOf(Long patientId) {
        UserDto patient = users.getUser(patientId);
        List<AllergyDto> patientAllergies = getAllergies(patientId);
        String sql = """
                SELECT id, appointment_id, doctor_id, doctor_name, consulted_at, notes, diagnosis
                FROM consultation_record WHERE patient_id = ? ORDER BY consulted_at DESC, id DESC""";
        try (Connection connection = database.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            bind(statement, patientId);
            try (ResultSet rows = statement.executeQuery()) {
                List<ConsultationRecordDto> history = new ArrayList<>();
                while (rows.next()) {
                    history.add(toConsultation(rows));
                }
                return new MedicalHistoryDto(patientId, patient.name(), patientAllergies, List.copyOf(history));
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Could not read the history", e);
        }
    }

    /** Asks the Appointment module. It fails with NOT_FOUND itself when the appointment does not exist. */
    private AppointmentDto findAppointment(Long appointmentId) {
        IAppointmentService service = appointments;
        if (service == null) {
            throw new IllegalStateException("The Appointment module is not available.");
        }
        AppointmentDto appointment = service.getAppointment(appointmentId);
        if (appointment == null) {
            throw new MediConnectException(ErrorCode.NOT_FOUND, "This appointment does not exist.");
        }
        return appointment;
    }

    private static ConsultationRecordDto findRecord(Connection connection, Long recordId) throws SQLException {
        String sql = """
                SELECT id, appointment_id, doctor_id, doctor_name, consulted_at, notes, diagnosis
                FROM consultation_record WHERE id = ?""";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            bind(statement, recordId);
            try (ResultSet rows = statement.executeQuery()) {
                if (!rows.next()) {
                    throw new MediConnectException(ErrorCode.NOT_FOUND, "This record does not exist.");
                }
                return toConsultation(rows);
            }
        }
    }

    private static ConsultationRecordDto toConsultation(ResultSet rows) throws SQLException {
        return new ConsultationRecordDto(rows.getLong("id"), rows.getLong("appointment_id"),
                rows.getLong("doctor_id"), rows.getString("doctor_name"),
                rows.getObject("consulted_at", LocalDateTime.class), rows.getString("notes"),
                rows.getString("diagnosis"));
    }

    /** Always pass values with "?", never by joining text into the SQL. */
    private static void bind(PreparedStatement statement, Object... values) throws SQLException {
        for (int i = 0; i < values.length; i++) {
            statement.setObject(i + 1, values[i]);
        }
    }

    private static boolean exists(Connection connection, String sql, Object... values) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            bind(statement, values);
            try (ResultSet rows = statement.executeQuery()) {
                return rows.next();
            }
        }
    }

    private static long insert(Connection connection, String sql, Object... values) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            bind(statement, values);
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                keys.next();
                return keys.getLong(1);
            }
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
