package com.mediconnect.osgi.example;

import java.util.List;

import javax.servlet.Servlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import com.mediconnect.api.ErrorCode;
import com.mediconnect.api.MediConnectException;
import com.mediconnect.osgi.common.JsonServlet;

import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.osgi.service.http.whiteboard.propertytypes.HttpWhiteboardServletName;
import org.osgi.service.http.whiteboard.propertytypes.HttpWhiteboardServletPattern;

/**
 * Answers the web requests under {@code /api/example/notes}. The annotations register it with Karaf's web
 * server, like {@code @RestController} in Spring Boot. Only translate between JSON and the service here, and
 * keep the rules in the service.
 *
 * <p>The name must be different from every other servlet in MediConnect. Without its own name, Karaf
 * leaves the servlet out, and its addresses answer 404.
 *
 * <p>This example has no sign-in, because it is not part of MediConnect. In your module, also ask for
 * {@code IAuthService} in the constructor and check the user first in every method:
 * {@code CurrentUser user = auth.requireRole(requireToken(request), Role.PATIENT);}
 */
@Component(service = Servlet.class)
@HttpWhiteboardServletName("NoteServlet")
@HttpWhiteboardServletPattern("/api/example/notes/*")
public class NoteServlet extends JsonServlet {

    private static final long serialVersionUID = 1L;

    private final transient INoteService notes;

    @Activate
    public NoteServlet(@Reference(name = "notes") INoteService notes) {
        this.notes = notes;
    }

    /** {@code GET /api/example/notes} lists the notes, and {@code GET /api/example/notes/7} returns one. */
    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) {
        List<String> parts = pathParts(request);
        switch (parts.size()) {
            case 0 -> writeJson(response, 200, notes.listNotes());
            case 1 -> writeJson(response, 200, notes.getNote(parseId(parts.get(0))));
            default -> throw unknownAddress();
        }
    }

    /** {@code POST /api/example/notes} with {@code {"text": "..."}} adds a note. */
    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response) {
        if (!pathParts(request).isEmpty()) {
            throw unknownAddress();
        }
        writeJson(response, 201, notes.addNote(readBody(request, NoteRequest.class)));
    }

    /** {@code DELETE /api/example/notes/7} deletes a note. */
    @Override
    protected void doDelete(HttpServletRequest request, HttpServletResponse response) {
        List<String> parts = pathParts(request);
        if (parts.isEmpty()) {
            throw new MediConnectException(ErrorCode.VALIDATION, "The address must end with the ID of a note.");
        }
        if (parts.size() > 1) {
            throw unknownAddress();
        }
        notes.removeNote(parseId(parts.get(0)));
        response.setStatus(204);
    }

    private static MediConnectException unknownAddress() {
        return new MediConnectException(ErrorCode.NOT_FOUND, "This address does not exist.");
    }
}
