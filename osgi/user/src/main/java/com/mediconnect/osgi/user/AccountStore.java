package com.mediconnect.osgi.user;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import com.mediconnect.api.ErrorCode;
import com.mediconnect.api.MediConnectException;
import com.mediconnect.api.dto.AccountStatus;
import com.mediconnect.api.dto.Role;

/** The SQL for the table user_account. Use it inside {@link UserTables#inTransaction}. */
final class AccountStore {

    private static final String SELECT = "SELECT * FROM user_account ";

    /** The pattern is in lower case, and "!" comes before a "%" or "_" that is meant literally. */
    private static final String MATCHES = "(LOWER(name) LIKE ? ESCAPE '!' OR email LIKE ? ESCAPE '!')";

    private AccountStore() {
    }

    static Optional<Account> find(Connection connection, Long id) throws SQLException {
        return first(select(connection, SELECT + "WHERE id = ?", id));
    }

    static Optional<Account> findByEmail(Connection connection, String email) throws SQLException {
        return first(select(connection, SELECT + "WHERE email = ?", email));
    }

    /**
     * Use this before changing an account. It makes other changes to the same account wait, so two admins
     * cannot both approve a doctor.
     */
    static Optional<Account> findForChange(Connection connection, Long id) throws SQLException {
        return first(select(connection, SELECT + "WHERE id = ? FOR UPDATE", id));
    }

    static List<Account> findAll(Connection connection, Collection<Long> ids) throws SQLException {
        if (ids.isEmpty()) {
            return List.of();
        }
        String marks = String.join(", ", Collections.nCopies(ids.size(), "?"));
        return select(connection, SELECT + "WHERE id IN (" + marks + ") ORDER BY id", ids.toArray());
    }

    static List<Account> findByRoleAndStatus(Connection connection, Role role, AccountStatus status)
            throws SQLException {
        return select(connection, SELECT + "WHERE role = ? AND status = ? ORDER BY id", role.name(), status.name());
    }

    static List<Account> search(Connection connection, String pattern) throws SQLException {
        return select(connection, SELECT + "WHERE " + MATCHES + " ORDER BY name, id", pattern, pattern);
    }

    static List<Account> searchByRole(Connection connection, Role role, String pattern) throws SQLException {
        return select(connection, SELECT + "WHERE role = ? AND " + MATCHES + " ORDER BY name, id",
                role.name(), pattern, pattern);
    }

    static boolean hasAdmin(Connection connection) throws SQLException {
        return !select(connection, SELECT + "WHERE role = ? LIMIT 1", Role.ADMIN.name()).isEmpty();
    }

    /** Saves a new account and returns it with its ID. */
    static Account insert(Connection connection, Account account) throws SQLException {
        String sql = """
                INSERT INTO user_account (name, email, password_hash, contact_number, role, status, date_of_birth,
                    gender, specialization, qualification, licence_number, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""";
        try (PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            set(statement, account.name(), account.email(), account.passwordHash(), account.contactNumber(),
                    account.role().name(), account.status().name(), account.dateOfBirth(),
                    account.gender() == null ? null : account.gender().name(), account.specialization(),
                    account.qualification(), account.licenceNumber(), account.createdAt());
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                keys.next();
                return find(connection, keys.getLong(1)).orElseThrow();
            }
        } catch (SQLIntegrityConstraintViolationException e) {
            throw emailTaken();
        }
    }

    static void updateProfile(Connection connection, Long id, String name, String email, String contactNumber,
            String address) throws SQLException {
        try {
            update(connection, "UPDATE user_account SET name = ?, email = ?, contact_number = ?, address = ? "
                    + "WHERE id = ?", name, email, contactNumber, address, id);
        } catch (SQLIntegrityConstraintViolationException e) {
            throw emailTaken();
        }
    }

    static void setStatus(Connection connection, Long id, AccountStatus status) throws SQLException {
        update(connection, "UPDATE user_account SET status = ? WHERE id = ?", status.name(), id);
    }

    static void reject(Connection connection, Long id, String reason) throws SQLException {
        update(connection, "UPDATE user_account SET status = ?, rejection_reason = ? WHERE id = ?",
                AccountStatus.REJECTED.name(), reason, id);
    }

    static void setPasswordHash(Connection connection, Long id, String hash) throws SQLException {
        update(connection, "UPDATE user_account SET password_hash = ? WHERE id = ?", hash, id);
    }

    /** The database refuses a second account with the same email, even when two requests come together. */
    private static MediConnectException emailTaken() {
        return new MediConnectException(ErrorCode.CONFLICT, "This email address is already registered.");
    }

    static List<Account> select(Connection connection, String sql, Object... values) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            set(statement, values);
            try (ResultSet rows = statement.executeQuery()) {
                List<Account> accounts = new ArrayList<>();
                while (rows.next()) {
                    accounts.add(Account.fromRow(rows));
                }
                return List.copyOf(accounts);
            }
        }
    }

    static void update(Connection connection, String sql, Object... values) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            set(statement, values);
            statement.executeUpdate();
        }
    }

    /** Always pass values with "?", never by joining text into the SQL. */
    static void set(PreparedStatement statement, Object... values) throws SQLException {
        for (int i = 0; i < values.length; i++) {
            statement.setObject(i + 1, values[i]);
        }
    }

    static Optional<Account> first(List<Account> accounts) {
        return accounts.stream().findFirst();
    }
}
