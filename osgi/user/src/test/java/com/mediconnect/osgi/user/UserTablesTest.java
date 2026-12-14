package com.mediconnect.osgi.user;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;

class UserTablesTest extends UserModuleTestBase {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 14, 9, 30);

    @Test
    void nothingIsSavedWhenLaterWorkFails() {
        assertThrows(IllegalArgumentException.class, () -> tables.inTransaction(connection -> {
            TokenStore.saveSignIn(connection, "first", 1L, NOW);
            throw new IllegalArgumentException("Later work failed");
        }));

        assertEquals(0, count("auth_token"));
    }

    @Test
    void nothingIsSavedWhenLaterSqlFails() {
        assertThrows(IllegalStateException.class, () -> tables.inTransaction(connection -> {
            TokenStore.saveSignIn(connection, "first", 1L, NOW);
            TokenStore.saveSignIn(connection, "first", 1L, NOW);
            return null;
        }));

        assertEquals(0, count("auth_token"));
    }

    /** The connection goes back to the pool, so the next person to use it must not get a half-done setting. */
    @Test
    void theNextWorkIsSavedAfterAFailure() throws SQLException {
        nothingIsSavedWhenLaterWorkFails();

        tables.inTransaction(connection -> {
            TokenStore.saveSignIn(connection, "second", 1L, NOW);
            return null;
        });

        assertEquals(1, count("auth_token"));
        try (Connection connection = database.getConnection()) {
            assertEquals(true, connection.getAutoCommit());
        }
    }
}
