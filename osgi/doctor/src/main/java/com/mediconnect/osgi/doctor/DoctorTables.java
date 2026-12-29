package com.mediconnect.osgi.doctor;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;

import javax.sql.DataSource;

import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

/**
 * Creates this module's tables when it starts, and runs its SQL. The Spring Boot version uses the same
 * tables, so change DoctorRecord, WorkingHours and DoctorLeave there too.
 */
@Component(service = DoctorTables.class)
public class DoctorTables {

    private static final List<String> TABLES = List.of("""
            CREATE TABLE IF NOT EXISTS doctor_record (
                doctor_id BIGINT PRIMARY KEY,
                specialization VARCHAR(100) NOT NULL,
                qualification VARCHAR(100) NOT NULL,
                licence_number VARCHAR(50) NOT NULL,
                consultation_fee DECIMAL(7, 2) NOT NULL
            )""", """
            CREATE TABLE IF NOT EXISTS working_hours (
                id BIGINT AUTO_INCREMENT PRIMARY KEY,
                doctor_id BIGINT NOT NULL,
                day_of_week VARCHAR(20) NOT NULL,
                start_time TIME(6) NOT NULL,
                end_time TIME(6) NOT NULL,
                INDEX working_hours_doctor (doctor_id)
            )""", """
            CREATE TABLE IF NOT EXISTS doctor_leave (
                id BIGINT AUTO_INCREMENT PRIMARY KEY,
                doctor_id BIGINT NOT NULL,
                start_date DATE NOT NULL,
                end_date DATE NOT NULL,
                reason VARCHAR(255),
                INDEX doctor_leave_doctor (doctor_id)
            )""");

    /** Several SQL statements that belong together. */
    @FunctionalInterface
    interface Work<T> {

        T run(Connection connection) throws SQLException;
    }

    private final DataSource database;

    @Activate
    public DoctorTables(@Reference(name = "database", target = "(osgi.jndi.service.name=mediconnect)")
            DataSource database) {
        this.database = database;
        try (Connection connection = database.getConnection();
                Statement statement = connection.createStatement()) {
            for (String table : TABLES) {
                statement.execute(table);
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Could not create the tables of the Doctor module", e);
        }
    }

    /** Saves all of the work, or nothing if any of it fails. Like {@code @Transactional} in Spring Boot. */
    <T> T inTransaction(Work<T> work) {
        try (Connection connection = database.getConnection()) {
            connection.setAutoCommit(false);
            try {
                T result = work.run(connection);
                connection.commit();
                return result;
            } catch (SQLException | RuntimeException e) {
                undo(connection, e);
                throw e;
            } finally {
                connection.setAutoCommit(true);
            }
        } catch (SQLException e) {
            throw new IllegalStateException("The database of the Doctor module failed", e);
        }
    }

    private static void undo(Connection connection, Exception reason) {
        try {
            connection.rollback();
        } catch (SQLException e) {
            reason.addSuppressed(e);
        }
    }
}
