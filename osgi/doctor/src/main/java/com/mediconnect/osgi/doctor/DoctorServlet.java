package com.mediconnect.osgi.doctor;

import java.util.List;

import javax.servlet.Servlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import com.mediconnect.api.ErrorCode;
import com.mediconnect.api.IAuthService;
import com.mediconnect.api.IDoctorService;
import com.mediconnect.api.MediConnectException;
import com.mediconnect.api.dto.AddDoctorRequest;
import com.mediconnect.api.dto.CurrentUser;
import com.mediconnect.api.dto.LeaveRequest;
import com.mediconnect.api.dto.Role;
import com.mediconnect.api.dto.UpdateDoctorRequest;
import com.mediconnect.api.dto.WorkingHoursRequest;
import com.mediconnect.osgi.common.JsonServlet;

import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.osgi.service.http.whiteboard.propertytypes.HttpWhiteboardServletName;
import org.osgi.service.http.whiteboard.propertytypes.HttpWhiteboardServletPattern;

/**
 * Finding doctors, a doctor's own hours and leave, and what an admin can do with doctor records. Every method
 * first checks who is asking. "me" in an address is the doctor who is signed in, so no doctor can change the
 * hours or leave of another doctor.
 */
@Component(service = Servlet.class)
@HttpWhiteboardServletName("DoctorServlet")
@HttpWhiteboardServletPattern("/api/doctors/*")
public class DoctorServlet extends JsonServlet {

    private static final long serialVersionUID = 1L;

    private static final String HOURS = "me/working-hours";
    private static final String LEAVES = "me/leaves";

    private final transient IDoctorService doctors;
    private final transient IAuthService auth;

    @Activate
    public DoctorServlet(@Reference(name = "doctors") IDoctorService doctors,
            @Reference(name = "auth") IAuthService auth) {
        this.doctors = doctors;
        this.auth = auth;
    }

    /**
     * UC2.3 for the list, or UC2.1 with a specialization. {@code /specializations} is UC2.1,
     * {@code /7/profile} is UC2.2, {@code /7} is UC2.7, and "me" is UC2.4 and UC2.5.
     */
    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) {
        List<String> parts = pathParts(request);
        String address = String.join("/", parts);
        if (address.equals(HOURS)) {
            writeJson(response, 200, doctors.getWorkingHours(requireDoctor(request)));
        } else if (address.equals(LEAVES)) {
            writeJson(response, 200, doctors.listLeaves(requireDoctor(request)));
        } else if (address.isEmpty()) {
            listDoctors(request, response);
        } else if (address.equals("specializations")) {
            requireRole(request, Role.PATIENT, Role.ADMIN);
            writeJson(response, 200, doctors.listSpecializations());
        } else if (parts.size() == 2 && parts.get(1).equals("profile")) {
            requireRole(request, Role.PATIENT, Role.ADMIN);
            writeJson(response, 200, doctors.getDoctorProfile(parseId(parts.get(0))));
        } else {
            requireRole(request, Role.ADMIN);
            writeJson(response, 200, doctors.getDoctor(onlyId(parts)));
        }
    }

    /** Only an admin's list has doctors who are not active. */
    private void listDoctors(HttpServletRequest request, HttpServletResponse response) {
        CurrentUser user = requireRole(request, Role.PATIENT, Role.ADMIN);
        String specialization = request.getParameter("specialization");
        writeJson(response, 200, specialization == null ? doctors.listDoctors(user.role() == Role.ADMIN)
                : doctors.searchBySpecialization(specialization));
    }

    /** UC2.4 and UC2.5 for the doctor who is signed in, and UC2.6 for an admin. */
    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response) {
        switch (String.join("/", pathParts(request))) {
            case HOURS -> {
                Long doctorId = requireDoctor(request);
                writeJson(response, 201,
                        doctors.addWorkingHours(doctorId, readBody(request, WorkingHoursRequest.class)));
            }
            case LEAVES -> {
                Long doctorId = requireDoctor(request);
                writeJson(response, 201, doctors.blockLeave(doctorId, readBody(request, LeaveRequest.class)));
            }
            case "" -> {
                requireRole(request, Role.ADMIN);
                writeJson(response, 201, doctors.addDoctor(readBody(request, AddDoctorRequest.class)));
            }
            default -> throw unknownAddress();
        }
    }

    /** UC2.4 for {@code /me/working-hours/3}, and UC2.7 for {@code /7}. */
    @Override
    protected void doPut(HttpServletRequest request, HttpServletResponse response) {
        List<String> parts = pathParts(request);
        if (isOneOf(HOURS, parts)) {
            Long doctorId = requireDoctor(request);
            writeJson(response, 200, doctors.updateWorkingHours(doctorId, parseId(parts.get(2)),
                    readBody(request, WorkingHoursRequest.class)));
        } else {
            requireRole(request, Role.ADMIN);
            writeJson(response, 200,
                    doctors.updateDoctor(onlyId(parts), readBody(request, UpdateDoctorRequest.class)));
        }
    }

    /** UC2.4 for {@code /me/working-hours/3}, UC2.5 for {@code /me/leaves/4}, and UC2.7 for {@code /7}. */
    @Override
    protected void doDelete(HttpServletRequest request, HttpServletResponse response) {
        List<String> parts = pathParts(request);
        if (isOneOf(HOURS, parts)) {
            doctors.removeWorkingHours(requireDoctor(request), parseId(parts.get(2)));
        } else if (isOneOf(LEAVES, parts)) {
            doctors.cancelLeave(requireDoctor(request), parseId(parts.get(2)));
        } else {
            CurrentUser admin = requireRole(request, Role.ADMIN);
            doctors.removeDoctor(onlyId(parts), admin.userId());
        }
        response.setStatus(204);
    }

    /** True for {@code me/working-hours/3} when the list is {@code me/working-hours}. */
    private static boolean isOneOf(String list, List<String> parts) {
        return parts.size() == 3 && String.join("/", parts.subList(0, 2)).equals(list);
    }

    private Long onlyId(List<String> parts) {
        if (parts.size() != 1) {
            throw unknownAddress();
        }
        return parseId(parts.get(0));
    }

    private Long requireDoctor(HttpServletRequest request) {
        return requireRole(request, Role.DOCTOR).userId();
    }

    private CurrentUser requireRole(HttpServletRequest request, Role... roles) {
        return auth.requireRole(requireToken(request), roles);
    }

    private static MediConnectException unknownAddress() {
        return new MediConnectException(ErrorCode.NOT_FOUND, "This address does not exist.");
    }
}
