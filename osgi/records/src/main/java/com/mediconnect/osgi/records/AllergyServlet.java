package com.mediconnect.osgi.records;

import java.util.List;
import javax.servlet.Servlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import com.mediconnect.api.ErrorCode;
import com.mediconnect.api.IAuthService;
import com.mediconnect.api.IMedicalRecordService;
import com.mediconnect.api.MediConnectException;
import com.mediconnect.api.dto.AllergyRequest;
import com.mediconnect.api.dto.CurrentUser;
import com.mediconnect.api.dto.Role;
import com.mediconnect.osgi.common.JsonServlet;

import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.osgi.service.http.whiteboard.propertytypes.HttpWhiteboardServletName;
import org.osgi.service.http.whiteboard.propertytypes.HttpWhiteboardServletPattern;

/**
 * The allergies of the patient who is signed in, under {@code /api/allergies}. Every method first checks who is
 * asking. The name must be different from every other servlet in MediConnect.
 */
@Component(service = Servlet.class)
@HttpWhiteboardServletName("AllergyServlet")
@HttpWhiteboardServletPattern("/api/allergies/*")
public class AllergyServlet extends JsonServlet {

    private static final long serialVersionUID = 1L;

    private final transient IMedicalRecordService records;
    private final transient IAuthService auth;

    @Activate
    public AllergyServlet(@Reference(name = "records") IMedicalRecordService records,
            @Reference(name = "auth") IAuthService auth) {
        this.records = records;
        this.auth = auth;
    }

    /** UC4.1. {@code GET /api/allergies} lists the allergies of the patient. */
    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) {
        CurrentUser patient = requirePatient(request);
        if (!pathParts(request).isEmpty()) {
            throw unknownAddress();
        }
        writeJson(response, 200, records.getAllergies(patient.userId()));
    }

    /** UC4.1. The patient comes from the token, so nobody can add an allergy to someone else. */
    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response) {
        CurrentUser patient = requirePatient(request);
        if (!pathParts(request).isEmpty()) {
            throw unknownAddress();
        }
        writeJson(response, 201, records.addAllergy(patient.userId(), readBody(request, AllergyRequest.class)));
    }

    /** UC4.1 alternative flow. {@code DELETE /api/allergies/7} removes an allergy. */
    @Override
    protected void doDelete(HttpServletRequest request, HttpServletResponse response) {
        CurrentUser patient = requirePatient(request);
        List<String> parts = pathParts(request);
        if (parts.isEmpty()) {
            throw new MediConnectException(ErrorCode.VALIDATION, "The address must end with the ID of an allergy.");
        }
        if (parts.size() > 1) {
            throw unknownAddress();
        }
        records.removeAllergy(patient.userId(), parseId(parts.get(0)));
        response.setStatus(204);
    }

    private CurrentUser requirePatient(HttpServletRequest request) {
        return auth.requireRole(requireToken(request), Role.PATIENT);
    }

    private static MediConnectException unknownAddress() {
        return new MediConnectException(ErrorCode.NOT_FOUND, "This address does not exist.");
    }
}
