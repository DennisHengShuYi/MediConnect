package com.mediconnect.osgi.user;

import java.util.List;

import javax.servlet.Servlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import com.mediconnect.api.ErrorCode;
import com.mediconnect.api.IAuthService;
import com.mediconnect.api.IUserService;
import com.mediconnect.api.MediConnectException;
import com.mediconnect.api.dto.CreateAdminRequest;
import com.mediconnect.api.dto.CurrentUser;
import com.mediconnect.api.dto.Role;
import com.mediconnect.api.dto.UpdateProfileRequest;
import com.mediconnect.osgi.common.JsonServlet;

import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.osgi.service.http.whiteboard.propertytypes.HttpWhiteboardServletName;
import org.osgi.service.http.whiteboard.propertytypes.HttpWhiteboardServletPattern;

/** Your own profile, and what an admin can do with accounts. Every method first checks who is asking. */
@Component(service = Servlet.class)
@HttpWhiteboardServletName("UserServlet")
@HttpWhiteboardServletPattern("/api/users/*")
public class UserServlet extends JsonServlet {

    private static final long serialVersionUID = 1L;

    private final transient IUserService users;
    private final transient IAuthService auth;

    @Activate
    public UserServlet(@Reference(name = "users") IUserService users, @Reference(name = "auth") IAuthService auth) {
        this.users = users;
        this.auth = auth;
    }

    /** UC1.4 for {@code /me}. Only for an admin: UC1.5 pending doctors, UC1.6 search, UC1.7 patients. */
    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) {
        String address = String.join("/", pathParts(request));
        if (address.equals("me")) {
            writeJson(response, 200, users.getUser(requireUser(request).userId()));
            return;
        }
        requireAdmin(request);
        switch (address) {
            case "" -> writeJson(response, 200, users.searchUsers(request.getParameter("search")));
            case "patients" -> writeJson(response, 200, users.listPatients(request.getParameter("search")));
            case "pending-doctors" -> writeJson(response, 200, users.listPendingDoctors());
            default -> throw unknownAddress();
        }
    }

    /** UC1.4. The account comes from the token, so nobody can change someone else's profile. */
    @Override
    protected void doPut(HttpServletRequest request, HttpServletResponse response) {
        CurrentUser user = requireUser(request);
        if (!pathParts(request).equals(List.of("me"))) {
            throw unknownAddress();
        }
        writeJson(response, 200, users.updateProfile(user.userId(), readBody(request, UpdateProfileRequest.class)));
    }

    /** Only for an admin: {@code /admins} (UC1.1), and {@code /7/approve} and the like (UC1.5 and UC1.6). */
    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response) {
        CurrentUser admin = requireAdmin(request);
        List<String> parts = pathParts(request);
        if (parts.equals(List.of("admins"))) {
            writeJson(response, 201, users.createAdmin(readBody(request, CreateAdminRequest.class)));
        } else if (parts.size() == 2) {
            changeStatus(parts.get(0), parts.get(1), admin, request, response);
        } else {
            throw unknownAddress();
        }
    }

    private void changeStatus(String id, String action, CurrentUser admin, HttpServletRequest request,
            HttpServletResponse response) {
        switch (action) {
            case "approve" -> writeJson(response, 200, users.approveDoctor(parseId(id),
                    readBody(request, ApproveDoctorRequest.class).consultationFee()));
            case "reject" -> writeJson(response, 200, users.rejectDoctor(parseId(id),
                    readBody(request, RejectDoctorRequest.class).reason()));
            case "deactivate" -> {
                users.deactivateAccount(parseId(id), admin.userId());
                response.setStatus(204);
            }
            case "reactivate" -> {
                users.reactivateAccount(parseId(id));
                response.setStatus(204);
            }
            default -> throw unknownAddress();
        }
    }

    private CurrentUser requireUser(HttpServletRequest request) {
        return auth.requireUser(requireToken(request));
    }

    private CurrentUser requireAdmin(HttpServletRequest request) {
        return auth.requireRole(requireToken(request), Role.ADMIN);
    }

    private static MediConnectException unknownAddress() {
        return new MediConnectException(ErrorCode.NOT_FOUND, "This address does not exist.");
    }
}
