package com.mediconnect.osgi.records;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import javax.servlet.Servlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import com.mediconnect.api.ErrorCode;
import com.mediconnect.api.IAuthService;
import com.mediconnect.api.IMedicalRecordService;
import com.mediconnect.api.MediConnectException;
import com.mediconnect.api.dto.CurrentUser;
import com.mediconnect.api.dto.Role;
import com.mediconnect.osgi.common.JsonServlet;

import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.osgi.service.http.whiteboard.propertytypes.HttpWhiteboardServletName;
import org.osgi.service.http.whiteboard.propertytypes.HttpWhiteboardServletPattern;

/** The consultation records, under {@code /api/records}. Every method first checks who is asking. */
@Component(service = Servlet.class)
@HttpWhiteboardServletName("RecordServlet")
@HttpWhiteboardServletPattern("/api/records/*")
public class RecordServlet extends JsonServlet {

    private static final long serialVersionUID = 1L;

    private final transient IMedicalRecordService records;
    private final transient IAuthService auth;

    @Activate
    public RecordServlet(@Reference(name = "records") IMedicalRecordService records,
            @Reference(name = "auth") IAuthService auth) {
        this.records = records;
        this.auth = auth;
    }

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) {
        List<String> parts = pathParts(request);
        if (parts.size() == 1 && parts.get(0).equals("me")) {
            CurrentUser patient = requirePatient(request);
            writeJson(response, 200, records.getOwnHistory(patient.userId()));
        } else if (parts.size() == 2 && parts.get(0).equals("me") && parts.get(1).equals("pdf")) {
            CurrentUser patient = requirePatient(request);
            sendPdf(response, records.exportHistoryAsPdf(patient.userId()));
        } else if (parts.size() == 2 && parts.get(0).equals("patient")) {
            CurrentUser doctor = requireDoctor(request);
            writeJson(response, 200, records.getPatientHistory(doctor.userId(), parseId(parts.get(1))));
        } else {
            requireToken(request);
            throw unknownAddress();
        }
    }

    /** UC4.4. The doctor comes from the token, so nobody can add notes as someone else. */
    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response) {
        CurrentUser doctor = requireDoctor(request);
        if (!pathParts(request).isEmpty()) {
            throw unknownAddress();
        }
        AddNotesRequest body = readBody(request, AddNotesRequest.class);
        writeJson(response, 201, records.addNotes(doctor.userId(), body.appointmentId(), body.notes()));
    }

    /** UC4.4 alternative flow. {@code PUT /api/records/7/notes} changes the notes of record 7. */
    @Override
    protected void doPut(HttpServletRequest request, HttpServletResponse response) {
        CurrentUser doctor = requireDoctor(request);
        List<String> parts = pathParts(request);
        if (parts.size() != 2 || !(parts.get(1).equals("notes") || parts.get(1).equals("diagnosis"))) {
            throw unknownAddress();
        }
        Long recordId = parseId(parts.get(0));
        if (parts.get(1).equals("notes")) {
            writeJson(response, 200,
                    records.updateNotes(doctor.userId(), recordId, readBody(request, NotesRequest.class).notes()));
        } else {
            writeJson(response, 200, records.recordDiagnosis(doctor.userId(), recordId,
                    readBody(request, DiagnosisRequest.class).diagnosis()));
        }
    }

    private CurrentUser requirePatient(HttpServletRequest request) {
        return auth.requireRole(requireToken(request), Role.PATIENT);
    }

    private CurrentUser requireDoctor(HttpServletRequest request) {
        return auth.requireRole(requireToken(request), Role.DOCTOR);
    }

    private static MediConnectException unknownAddress() {
        return new MediConnectException(ErrorCode.NOT_FOUND, "This address does not exist.");
    }

    /** A PDF is not JSON, so the bytes are written to the answer directly. */
    private static void sendPdf(HttpServletResponse response, byte[] pdf) {
        response.setContentType("application/pdf");
        response.setHeader("Content-Disposition", "attachment; filename=\"medical-record.pdf\"");
        response.setContentLength(pdf.length);
        try {
            response.getOutputStream().write(pdf);
        } catch (IOException e) {
            throw new UncheckedIOException("Could not send the PDF", e);
        }
    }
}