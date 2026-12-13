package com.mediconnect.osgi.example;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.io.BufferedReader;
import java.io.PrintWriter;
import java.io.StringReader;
import java.io.StringWriter;
import java.time.LocalDateTime;
import java.util.List;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import com.mediconnect.api.ErrorCode;
import com.mediconnect.api.MediConnectException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Checks the web class alone. The service is a fake, so no server or database is needed. */
@ExtendWith(MockitoExtension.class)
class NoteServletTest {

    private static final NoteDto NOTE = new NoteDto(7L, "Bring the old X-ray", LocalDateTime.of(2026, 12, 14, 9, 30));
    private static final String NOTE_JSON =
            "{\"id\":7,\"text\":\"Bring the old X-ray\",\"createdAt\":\"2026-12-14T09:30:00\"}";

    @Mock
    private INoteService notes;

    @Mock
    private HttpServletRequest request;

    @Mock
    private HttpServletResponse response;

    @InjectMocks
    private NoteServlet servlet;

    private final StringWriter answer = new StringWriter();

    @BeforeEach
    void captureTheAnswer() throws Exception {
        lenient().when(response.getWriter()).thenReturn(new PrintWriter(answer, true));
    }

    @Test
    void listsTheNotes() throws Exception {
        when(notes.listNotes()).thenReturn(List.of(NOTE));

        send("GET", null);

        assertAnswer(200, "[" + NOTE_JSON + "]");
    }

    @Test
    void returnsOneNote() throws Exception {
        when(notes.getNote(7L)).thenReturn(NOTE);

        send("GET", "/7");

        assertAnswer(200, NOTE_JSON);
    }

    @Test
    void answers404WhenTheNoteDoesNotExist() throws Exception {
        when(notes.getNote(8L)).thenThrow(new MediConnectException(ErrorCode.NOT_FOUND, "This note does not exist."));

        send("GET", "/8");

        assertAnswer(404, "{\"code\":\"NOT_FOUND\",\"message\":\"This note does not exist.\"}");
    }

    @Test
    void addsANote() throws Exception {
        when(request.getReader()).thenReturn(
                new BufferedReader(new StringReader("{\"text\":\"Bring the old X-ray\"}")));
        when(notes.addNote(new NoteRequest("Bring the old X-ray"))).thenReturn(NOTE);

        send("POST", null);

        assertAnswer(201, NOTE_JSON);
    }

    @Test
    void removesANote() throws Exception {
        send("DELETE", "/7");

        verify(notes).removeNote(7L);
        assertAnswer(204, "");
    }

    @Test
    void doesNotRemoveWithoutAnId() throws Exception {
        send("DELETE", null);

        verifyNoInteractions(notes);
        assertAnswer(400, "{\"code\":\"VALIDATION\",\"message\":\"The address must end with the ID of a note.\"}");
    }

    @Test
    void doesNotAddToAnAddressWithAnId() throws Exception {
        send("POST", "/7");

        verifyNoInteractions(notes);
        assertAnswer(404, "{\"code\":\"NOT_FOUND\",\"message\":\"This address does not exist.\"}");
    }

    @Test
    void rejectsAnAddressWithTooManyParts() throws Exception {
        send("GET", "/7/comments");

        verifyNoInteractions(notes);
        assertAnswer(404, "{\"code\":\"NOT_FOUND\",\"message\":\"This address does not exist.\"}");
    }

    private void send(String method, String path) throws Exception {
        when(request.getMethod()).thenReturn(method);
        when(request.getPathInfo()).thenReturn(path);
        servlet.service(request, response);
    }

    private void assertAnswer(int status, String json) {
        verify(response).setStatus(status);
        assertEquals(json, answer.toString());
    }
}
