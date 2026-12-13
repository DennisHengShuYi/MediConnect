package com.mediconnect.osgi.example;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import javax.sql.DataSource;

import com.mediconnect.api.ErrorCode;
import com.mediconnect.api.MediConnectException;

import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

/**
 * Saves notes in the database. {@code @Component} lets other classes ask for an {@link INoteService},
 * like {@code @Service} in Spring Boot.
 */
@Component(service = INoteService.class)
public class NoteServiceImpl implements INoteService {

    private static final int MAX_LENGTH = 255;

    private final DataSource database;

    /**
     * Karaf passes in the shared database. Ask for another module in the same way, without a target. The
     * name is what {@code bundle:diag} shows when something is missing.
     */
    @Activate
    public NoteServiceImpl(@Reference(name = "database", target = "(osgi.jndi.service.name=mediconnect)")
            DataSource database) {
        this.database = database;
        createTable();
    }

    /**
     * Every module creates its own tables when it starts. Use the same table and column names as your
     * Spring Boot version, because both versions use the same database.
     */
    private void createTable() {
        String sql = """
                CREATE TABLE IF NOT EXISTS example_note (
                    id BIGINT AUTO_INCREMENT PRIMARY KEY,
                    text VARCHAR(255) NOT NULL,
                    created_at DATETIME(6) NOT NULL
                )""";
        try (Connection connection = database.getConnection();
                Statement statement = connection.createStatement()) {
            statement.execute(sql);
        } catch (SQLException e) {
            throw new IllegalStateException("Could not create the table example_note", e);
        }
    }

    @Override
    public NoteDto addNote(NoteRequest request) {
        String text = request.text();
        if (text == null || text.isBlank()) {
            throw new MediConnectException(ErrorCode.VALIDATION, "Please enter the text of the note.");
        }
        if (text.length() > MAX_LENGTH) {
            throw new MediConnectException(ErrorCode.VALIDATION,
                    "A note can have at most " + MAX_LENGTH + " characters.");
        }
        return getNote(insert(text));
    }

    /** Always pass values with "?", never by joining text into the SQL. */
    private Long insert(String text) {
        String sql = "INSERT INTO example_note (text, created_at) VALUES (?, ?)";
        try (Connection connection = database.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, text);
            statement.setObject(2, LocalDateTime.now());
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                keys.next();
                return keys.getLong(1);
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Could not save the note", e);
        }
    }

    @Override
    public List<NoteDto> listNotes() {
        String sql = "SELECT id, text, created_at FROM example_note ORDER BY id DESC";
        try (Connection connection = database.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql);
                ResultSet rows = statement.executeQuery()) {
            List<NoteDto> notes = new ArrayList<>();
            while (rows.next()) {
                notes.add(toDto(rows));
            }
            return List.copyOf(notes);
        } catch (SQLException e) {
            throw new IllegalStateException("Could not list the notes", e);
        }
    }

    @Override
    public NoteDto getNote(Long noteId) {
        String sql = "SELECT id, text, created_at FROM example_note WHERE id = ?";
        try (Connection connection = database.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, noteId);
            try (ResultSet rows = statement.executeQuery()) {
                if (!rows.next()) {
                    throw notFound();
                }
                return toDto(rows);
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Could not read the note", e);
        }
    }

    @Override
    public void removeNote(Long noteId) {
        String sql = "DELETE FROM example_note WHERE id = ?";
        try (Connection connection = database.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, noteId);
            if (statement.executeUpdate() == 0) {
                throw notFound();
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Could not delete the note", e);
        }
    }

    private static NoteDto toDto(ResultSet row) throws SQLException {
        return new NoteDto(row.getLong("id"), row.getString("text"),
                row.getObject("created_at", LocalDateTime.class));
    }

    private static MediConnectException notFound() {
        return new MediConnectException(ErrorCode.NOT_FOUND, "This note does not exist.");
    }
}
