package com.mediconnect.osgi.user;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.Optional;

import com.mediconnect.api.dto.AccountStatus;

/**
 * The SQL for the tables auth_token and password_reset_token. Use it inside {@link UserTables#inTransaction}.
 * Both tables hold only hashes, see {@link Tokens}.
 */
final class TokenStore {

    private TokenStore() {
    }

    static void saveSignIn(Connection connection, String tokenHash, Long userId, LocalDateTime now)
            throws SQLException {
        AccountStore.update(connection, "INSERT INTO auth_token (token_hash, user_id, created_at) VALUES (?, ?, ?)",
                tokenHash, userId, now);
    }

    /** The person who signed in with this token, if their account is still active. */
    static Optional<Account> findActiveUser(Connection connection, String tokenHash) throws SQLException {
        return AccountStore.first(AccountStore.select(connection, """
                SELECT u.* FROM user_account u JOIN auth_token t ON t.user_id = u.id
                WHERE t.token_hash = ? AND u.status = ?""", tokenHash, AccountStatus.ACTIVE.name()));
    }

    static void deleteSignIn(Connection connection, String tokenHash) throws SQLException {
        AccountStore.update(connection, "DELETE FROM auth_token WHERE token_hash = ?", tokenHash);
    }

    /** Signs the person out on every device. */
    static void deleteAllSignIns(Connection connection, Long userId) throws SQLException {
        AccountStore.update(connection, "DELETE FROM auth_token WHERE user_id = ?", userId);
    }

    /** Returns the ID of the saved link. */
    static Long saveLink(Connection connection, String tokenHash, Long userId, LocalDateTime now,
            LocalDateTime expiresAt) throws SQLException {
        String sql = "INSERT INTO password_reset_token (token_hash, user_id, created_at, expires_at) "
                + "VALUES (?, ?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            AccountStore.set(statement, tokenHash, userId, now, expiresAt);
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                keys.next();
                return keys.getLong(1);
            }
        }
    }

    static Optional<Long> findLinkOwner(Connection connection, String tokenHash) throws SQLException {
        return findOwner(connection, "SELECT user_id FROM password_reset_token WHERE token_hash = ?", tokenHash);
    }

    /** "FOR UPDATE" reads the newest state, even if another request has just used the link. */
    static boolean linkCanBeUsed(Connection connection, String tokenHash, LocalDateTime now) throws SQLException {
        return findOwner(connection, "SELECT user_id FROM password_reset_token "
                + "WHERE token_hash = ? AND used_at IS NULL AND expires_at > ? FOR UPDATE", tokenHash, now).isPresent();
    }

    /** After a reset, no older link of the same person works either. */
    static void useAllLinks(Connection connection, Long userId, LocalDateTime now) throws SQLException {
        AccountStore.update(connection,
                "UPDATE password_reset_token SET used_at = ? WHERE user_id = ? AND used_at IS NULL", now, userId);
    }

    static void saveSendingTime(Connection connection, Long linkId, LocalDateTime now) throws SQLException {
        AccountStore.update(connection, "UPDATE password_reset_token SET sent_at = ? WHERE id = ?", now, linkId);
    }

    private static Optional<Long> findOwner(Connection connection, String sql, Object... values)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            AccountStore.set(statement, values);
            try (ResultSet rows = statement.executeQuery()) {
                return rows.next() ? Optional.of(rows.getLong(1)) : Optional.empty();
            }
        }
    }
}
