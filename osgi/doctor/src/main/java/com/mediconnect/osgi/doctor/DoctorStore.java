package com.mediconnect.osgi.doctor;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import com.mediconnect.api.dto.LeaveDto;
import com.mediconnect.api.dto.LeaveRequest;
import com.mediconnect.api.dto.WorkingHoursDto;
import com.mediconnect.api.dto.WorkingHoursRequest;

/** The SQL for this module's three tables. Use it inside {@link DoctorTables#inTransaction}. */
final class DoctorStore {

    private static final String RECORDS = "SELECT * FROM doctor_record ";

    /** Turns one row of a result into an object. */
    @FunctionalInterface
    private interface Row<T> {

        T read(ResultSet row) throws SQLException;
    }

    private DoctorStore() {
    }

    static List<DoctorRecord> findAll(Connection connection) throws SQLException {
        return select(connection, DoctorStore::toRecord, RECORDS);
    }

    /** Finds both "cardiology" and "Cardiology", because doctors type their own specialization. */
    static List<DoctorRecord> findBySpecialization(Connection connection, String specialization)
            throws SQLException {
        return select(connection, DoctorStore::toRecord, RECORDS + "WHERE UPPER(specialization) = UPPER(?)",
                specialization);
    }

    static Optional<DoctorRecord> find(Connection connection, Long doctorId) throws SQLException {
        return select(connection, DoctorStore::toRecord, RECORDS + "WHERE doctor_id = ?", doctorId)
                .stream().findFirst();
    }

    /**
     * Use this before changing a doctor's record, hours or leave. Other changes for the same doctor then wait,
     * so two requests that come together cannot save hours that overlap.
     */
    static Optional<DoctorRecord> findForChange(Connection connection, Long doctorId) throws SQLException {
        return select(connection, DoctorStore::toRecord, RECORDS + "WHERE doctor_id = ? FOR UPDATE", doctorId)
                .stream().findFirst();
    }

    static void insert(Connection connection, DoctorRecord doctor) throws SQLException {
        change(connection, """
                INSERT INTO doctor_record (doctor_id, specialization, qualification, licence_number,
                    consultation_fee)
                VALUES (?, ?, ?, ?, ?)""", doctor.doctorId(), doctor.specialization(), doctor.qualification(),
                doctor.licenceNumber(), doctor.consultationFee());
    }

    static void update(Connection connection, DoctorRecord doctor) throws SQLException {
        change(connection, "UPDATE doctor_record SET specialization = ?, qualification = ?, licence_number = ?, "
                + "consultation_fee = ? WHERE doctor_id = ?", doctor.specialization(), doctor.qualification(),
                doctor.licenceNumber(), doctor.consultationFee(), doctor.doctorId());
    }

    /** From Monday to Sunday, and each day from morning to evening. */
    static List<WorkingHoursDto> findHours(Connection connection, Long doctorId) throws SQLException {
        return select(connection, row -> new WorkingHoursDto(row.getLong("id"),
                DayOfWeek.valueOf(row.getString("day_of_week")), row.getObject("start_time", LocalTime.class),
                row.getObject("end_time", LocalTime.class)),
                "SELECT * FROM working_hours WHERE doctor_id = ?", doctorId).stream()
                .sorted(Comparator.comparing(WorkingHoursDto::day).thenComparing(WorkingHoursDto::startTime))
                .toList();
    }

    static Long insertHours(Connection connection, Long doctorId, WorkingHoursRequest hours) throws SQLException {
        return insertWithNewId(connection,
                "INSERT INTO working_hours (doctor_id, day_of_week, start_time, end_time) VALUES (?, ?, ?, ?)",
                doctorId, hours.day().name(), hours.startTime(), hours.endTime());
    }

    static void updateHours(Connection connection, Long id, WorkingHoursRequest hours) throws SQLException {
        change(connection, "UPDATE working_hours SET day_of_week = ?, start_time = ?, end_time = ? WHERE id = ?",
                hours.day().name(), hours.startTime(), hours.endTime(), id);
    }

    /** Needs the doctor too, so nobody can remove the hours of another doctor. Returns how many were removed. */
    static int deleteHours(Connection connection, Long doctorId, Long id) throws SQLException {
        return change(connection, "DELETE FROM working_hours WHERE id = ? AND doctor_id = ?", id, doctorId);
    }

    static List<LeaveDto> findLeaves(Connection connection, Long doctorId) throws SQLException {
        return select(connection, row -> new LeaveDto(row.getLong("id"),
                row.getObject("start_date", LocalDate.class), row.getObject("end_date", LocalDate.class),
                row.getString("reason")),
                "SELECT * FROM doctor_leave WHERE doctor_id = ? ORDER BY start_date", doctorId);
    }

    static Long insertLeave(Connection connection, Long doctorId, LeaveRequest leave) throws SQLException {
        return insertWithNewId(connection,
                "INSERT INTO doctor_leave (doctor_id, start_date, end_date, reason) VALUES (?, ?, ?, ?)",
                doctorId, leave.startDate(), leave.endDate(), leave.reason());
    }

    /** Needs the doctor too, so nobody can cancel the leave of another doctor. Returns how many were removed. */
    static int deleteLeave(Connection connection, Long doctorId, Long id) throws SQLException {
        return change(connection, "DELETE FROM doctor_leave WHERE id = ? AND doctor_id = ?", id, doctorId);
    }

    static boolean isOnLeave(Connection connection, Long doctorId, LocalDate date) throws SQLException {
        return !select(connection, row -> row.getLong("id"),
                "SELECT id FROM doctor_leave WHERE doctor_id = ? AND start_date <= ? AND end_date >= ?",
                doctorId, date, date).isEmpty();
    }

    private static DoctorRecord toRecord(ResultSet row) throws SQLException {
        return new DoctorRecord(row.getLong("doctor_id"), row.getString("specialization"),
                row.getString("qualification"), row.getString("licence_number"),
                row.getBigDecimal("consultation_fee"));
    }

    private static <T> List<T> select(Connection connection, Row<T> reader, String sql, Object... values)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            set(statement, values);
            try (ResultSet rows = statement.executeQuery()) {
                List<T> found = new ArrayList<>();
                while (rows.next()) {
                    found.add(reader.read(rows));
                }
                return List.copyOf(found);
            }
        }
    }

    private static int change(Connection connection, String sql, Object... values) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            set(statement, values);
            return statement.executeUpdate();
        }
    }

    private static Long insertWithNewId(Connection connection, String sql, Object... values) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            set(statement, values);
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                keys.next();
                return keys.getLong(1);
            }
        }
    }

    /** Always pass values with "?", never by joining text into the SQL. */
    private static void set(PreparedStatement statement, Object... values) throws SQLException {
        for (int i = 0; i < values.length; i++) {
            statement.setObject(i + 1, values[i]);
        }
    }
}
