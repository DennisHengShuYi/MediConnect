package com.mediconnect.osgi.user;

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
 * tables, so change UserAccount, AuthToken and PasswordResetToken there too. Without the indexes on user_id,
 * changing one person's rows would make MySQL lock the rows of everyone.
 */
@Component(service = UserTables.class)
public class UserTables {

    private static final List<String> TABLES = List.of("""
            CREATE TABLE IF NOT EXISTS user_account (
                id BIGINT AUTO_INCREMENT PRIMARY KEY,
                name VARCHAR(100) NOT NULL,
                email VARCHAR(254) NOT NULL UNIQUE,
                password_hash VARCHAR(60),
                contact_number VARCHAR(10) NOT NULL,
                address VARCHAR(255),
                role VARCHAR(20) NOT NULL,
                status VARCHAR(20) NOT NULL,
                date_of_birth DATE,
                gender VARCHAR(20),
                specialization VARCHAR(100),
                qualification VARCHAR(100),
                licence_number VARCHAR(50),
                rejection_reason VARCHAR(255),
                created_at DATETIME(6) NOT NULL
            )""", """
            CREATE TABLE IF NOT EXISTS auth_token (
                id BIGINT AUTO_INCREMENT PRIMARY KEY,
                token_hash VARCHAR(64) NOT NULL UNIQUE,
                user_id BIGINT NOT NULL,
                created_at DATETIME(6) NOT NULL,
                INDEX auth_token_user (user_id)
            )""", """
            CREATE TABLE IF NOT EXISTS password_reset_token (
                id BIGINT AUTO_INCREMENT PRIMARY KEY,
                token_hash VARCHAR(64) NOT NULL UNIQUE,
                user_id BIGINT NOT NULL,
                created_at DATETIME(6) NOT NULL,
                expires_at DATETIME(6) NOT NULL,
                used_at DATETIME(6),
                sent_at DATETIME(6),
                INDEX password_reset_token_user (user_id)
            )""");

    /** Several SQL statements that belong together. */
    @FunctionalInterface
    interface Work<T> {

        T run(Connection connection) throws SQLException;
    }

    private final DataSource database;

    @Activate
    public UserTables(@Reference(name = "database", target = "(osgi.jndi.service.name=mediconnect)")
            DataSource database) {
        this.database = database;
        try (Connection connection = database.getConnection();
                Statement statement = connection.createStatement()) {
            for (String table : TABLES) {
                statement.execute(table);
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Could not create the tables of the User module", e);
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
            throw new IllegalStateException("The database of the User module failed", e);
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
