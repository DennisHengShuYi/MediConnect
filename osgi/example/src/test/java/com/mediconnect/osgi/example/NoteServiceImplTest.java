package com.mediconnect.osgi.example;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.UUID;

import com.mediconnect.api.ErrorCode;
import com.mediconnect.api.MediConnectException;

import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Runs the real SQL in a database in memory. Each test gets its own empty one. */
class NoteServiceImplTest {

    private JdbcDataSource database;
    private Connection keepsDatabaseAlive;
    private INoteService notes;

    @BeforeEach
    void startWithAnEmptyDatabase() throws SQLException {
        database = new JdbcDataSource();
        database.setURL("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL");
        keepsDatabaseAlive = database.getConnection();
        notes = new NoteServiceImpl(database);
    }

    @AfterEach
    void deleteTheDatabase() throws SQLException {
        keepsDatabaseAlive.close();
    }

    @Test
    void createsItsTableOnTheFirstStart() {
        assertEquals(List.of(), notes.listNotes());
    }

    @Test
    void keepsItsNotesWhenItStartsAgain() {
        NoteDto saved = notes.addNote(new NoteRequest("Still here"));

        INoteService restarted = new NoteServiceImpl(database);

        assertEquals(List.of(saved), restarted.listNotes());
    }

    @Test
    void savesANote() {
        NoteDto saved = notes.addNote(new NoteRequest("Bring the old X-ray"));

        assertNotNull(saved.id());
        assertNotNull(saved.createdAt());
        assertEquals("Bring the old X-ray", saved.text());
        assertEquals(saved, notes.getNote(saved.id()));
    }

    @Test
    void savesTextThatLooksLikeSqlExactlyAsTyped() {
        NoteDto first = notes.addNote(new NoteRequest("Keep me"));
        String text = "'); DROP TABLE example_note; -- \"it's\"";

        NoteDto second = notes.addNote(new NoteRequest(text));

        assertEquals(text, second.text());
        assertEquals(List.of(second, first), notes.listNotes());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   "})
    void rejectsAnEmptyNote(String text) {
        assertFailsWith(ErrorCode.VALIDATION, () -> notes.addNote(new NoteRequest(text)));
        assertEquals(List.of(), notes.listNotes());
    }

    @Test
    void savesTheLongestNoteAllowed() {
        String text = "x".repeat(255);

        assertEquals(text, notes.addNote(new NoteRequest(text)).text());
    }

    @Test
    void rejectsANoteThatIsTooLong() {
        assertFailsWith(ErrorCode.VALIDATION, () -> notes.addNote(new NoteRequest("x".repeat(256))));
        assertEquals(List.of(), notes.listNotes());
    }

    @Test
    void listsTheNewestNoteFirst() {
        NoteDto first = notes.addNote(new NoteRequest("First"));
        NoteDto second = notes.addNote(new NoteRequest("Second"));
        NoteDto third = notes.addNote(new NoteRequest("Third"));

        assertEquals(List.of(third, second, first), notes.listNotes());
    }

    @Test
    void failsWhenTheNoteDoesNotExist() {
        assertFailsWith(ErrorCode.NOT_FOUND, () -> notes.getNote(404L));
    }

    @Test
    void removesOnlyThatNote() {
        NoteDto kept = notes.addNote(new NoteRequest("Keep me"));
        NoteDto removed = notes.addNote(new NoteRequest("Remove me"));

        notes.removeNote(removed.id());

        assertEquals(List.of(kept), notes.listNotes());
    }

    @Test
    void failsWhenTheNoteToRemoveDoesNotExist() {
        assertFailsWith(ErrorCode.NOT_FOUND, () -> notes.removeNote(404L));
    }

    @Test
    void reportsADatabaseProblemAsUnexpected() throws SQLException {
        try (Statement statement = keepsDatabaseAlive.createStatement()) {
            statement.execute("DROP TABLE example_note");
        }

        RuntimeException problem = assertThrows(RuntimeException.class, notes::listNotes);

        assertFalse(problem instanceof MediConnectException);
        assertInstanceOf(SQLException.class, problem.getCause());
    }

    private static void assertFailsWith(ErrorCode code, Runnable action) {
        assertEquals(code, assertThrows(MediConnectException.class, action::run).getCode());
    }
}
