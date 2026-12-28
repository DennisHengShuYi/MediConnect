package com.mediconnect.osgi.appointment;

import com.mediconnect.api.dto.*;
import javax.sql.DataSource;
import java.sql.*;
import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;

final class JdbcAppointmentStore implements AppointmentStore {
    private final DataSource database;
    JdbcAppointmentStore(DataSource database) {
        this.database = database;
        try (Connection c=database.getConnection(); Statement s=c.createStatement()) {
            s.execute("""
                CREATE TABLE IF NOT EXISTS appointment_guard (id BIGINT PRIMARY KEY)
                """);
            s.execute("""
                CREATE TABLE IF NOT EXISTS appointment (
                    id BIGINT AUTO_INCREMENT PRIMARY KEY,
                    patient_id BIGINT NOT NULL, doctor_id BIGINT NOT NULL,
                    start_time DATETIME(6) NOT NULL, reason VARCHAR(500) NOT NULL,
                    status VARCHAR(20) NOT NULL, needs_reschedule BOOLEAN NOT NULL,
                    consultation_link VARCHAR(255) NOT NULL, completed_at DATETIME(6),
                    reminded BOOLEAN NOT NULL
                )
                """);
            s.execute("""
                CREATE TABLE IF NOT EXISTS appointment_notification (
                    id BIGINT AUTO_INCREMENT PRIMARY KEY, patient_id BIGINT NOT NULL,
                    type VARCHAR(20) NOT NULL, message VARCHAR(500) NOT NULL,
                    appointment_id BIGINT NOT NULL, created_at DATETIME(6) NOT NULL,
                    is_read BOOLEAN NOT NULL
                )
                """);
        } catch (SQLException e) { throw failure(e); }
    }

    private static IllegalStateException failure(SQLException e) {
        return new IllegalStateException("Could not access appointment data.", e);
    }
    public <T> T read(Function<Session,T> work) {
        try (Connection c=database.getConnection()) {
            return work.apply(new JdbcSession(c));
        } catch (SQLException e) { throw failure(e); }
    }
    public <T> T write(Function<Session,T> work) {
        try (Connection c=database.getConnection()) {
            c.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);
            c.setAutoCommit(false);
            try (Statement s=c.createStatement()) {
                s.executeUpdate("INSERT INTO appointment_guard (id) VALUES (1) ON DUPLICATE KEY UPDATE id=id");
                T value = work.apply(new JdbcSession(c));
                c.commit();
                return value;
            } catch (SQLException | RuntimeException e) {
                try { c.rollback(); } catch (SQLException rollback) { e.addSuppressed(rollback); }
                if (e instanceof SQLException sql) throw failure(sql);
                throw (RuntimeException)e;
            }
        } catch (SQLException e) { throw failure(e); }
    }
    private static void bind(PreparedStatement p, Object... values) throws SQLException {
        for (int i=0;i<values.length;i++) p.setObject(i+1, values[i]);
    }
    private static LocalDateTime dateTime(ResultSet r, String column) throws SQLException {
        Timestamp t=r.getTimestamp(column);
        return t==null ? null : t.toLocalDateTime();
    }
    private static long insert(Connection c, String sql, Object... values) throws SQLException {
        try (PreparedStatement p=c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            bind(p,values);
            p.executeUpdate();
            try (ResultSet r=p.getGeneratedKeys()) {
                if (r.next()) return r.getLong(1);
                throw new SQLException("No generated ID.");
            }
        }
    }
    private static void update(Connection c, String sql, Object... values) throws SQLException {
        try (PreparedStatement p=c.prepareStatement(sql)) {
            bind(p,values);
            p.executeUpdate();
        }
    }
    private record JdbcSession(Connection c) implements Session {
        public List<Appointment> appointments() {
            try (PreparedStatement p=c.prepareStatement("SELECT * FROM appointment"); ResultSet r=p.executeQuery()) {
                List<Appointment> result=new ArrayList<>();
                while(r.next()) result.add(new Appointment(r.getLong("id"), r.getLong("patient_id"),
                        r.getLong("doctor_id"),dateTime(r,"start_time"),r.getString("reason"),
                        AppointmentStatus.valueOf(r.getString("status")),r.getBoolean("needs_reschedule"),
                        r.getString("consultation_link"),dateTime(r,"completed_at"),r.getBoolean("reminded")));
                return result;
            } catch (SQLException e) { throw failure(e); }
        }
        public Appointment save(Appointment a) {
            try {
                if (a.id()==null) {
                    long id=insert(c,"""
                        INSERT INTO appointment (patient_id,doctor_id,start_time,reason,status,needs_reschedule,
                          consultation_link,completed_at,reminded) VALUES (?,?,?,?,?,?,?,?,?)
                        """, a.patientId(),a.doctorId(),a.startTime(),a.reason(),a.status().name(),a.needsReschedule(),
                        a.link(),a.completedAt(),a.reminded());
                    return new Appointment(id,a.patientId(),a.doctorId(),a.startTime(),a.reason(),a.status(),
                            a.needsReschedule(),a.link(),a.completedAt(),a.reminded());
                }
                update(c,"""
                    UPDATE appointment SET start_time=?,status=?,needs_reschedule=?,completed_at=?,reminded=? WHERE id=?
                    """,a.startTime(),a.status().name(),a.needsReschedule(),a.completedAt(),a.reminded(),a.id());
                return a;
            } catch(SQLException e) { throw failure(e); }
        }
        public List<Notice> notifications(Long patientId) {
            try (PreparedStatement p=c.prepareStatement("SELECT * FROM appointment_notification WHERE patient_id=?")) {
                bind(p,patientId);
                try(ResultSet r=p.executeQuery()) {
                    List<Notice> result=new ArrayList<>();
                    while(r.next()) result.add(new Notice(r.getLong("id"),r.getLong("patient_id"),
                            NotificationType.valueOf(r.getString("type")),r.getString("message"),
                            r.getLong("appointment_id"),dateTime(r,"created_at"),r.getBoolean("is_read")));
                    return result;
                }
            } catch(SQLException e) { throw failure(e); }
        }
        public Notice save(Notice n) {
            try {
                if (n.id()==null) {
                    long id=insert(c,"""
                        INSERT INTO appointment_notification (patient_id,type,message,appointment_id,created_at,is_read)
                        VALUES (?,?,?,?,?,?)
                        """,n.patientId(),n.type().name(),n.message(),n.appointmentId(),n.createdAt(),n.read());
                    return new Notice(id,n.patientId(),n.type(),n.message(),n.appointmentId(),n.createdAt(),n.read());
                }
                update(c,"UPDATE appointment_notification SET is_read=? WHERE id=?",n.read(),n.id());
                return n;
            } catch(SQLException e) { throw failure(e); }
        }
    }
}
