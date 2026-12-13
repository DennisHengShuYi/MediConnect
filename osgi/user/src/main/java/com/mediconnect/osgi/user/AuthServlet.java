package com.mediconnect.osgi.user;

import java.util.List;

import javax.servlet.Servlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import com.mediconnect.api.ErrorCode;
import com.mediconnect.api.IAuthService;
import com.mediconnect.api.IUserService;
import com.mediconnect.api.MediConnectException;
import com.mediconnect.api.dto.RegisterRequest;
import com.mediconnect.osgi.common.JsonServlet;

import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.osgi.service.http.whiteboard.propertytypes.HttpWhiteboardServletName;
import org.osgi.service.http.whiteboard.propertytypes.HttpWhiteboardServletPattern;

/** Everything a person can do before they are signed in, and signing out. */
@Component(service = Servlet.class)
@HttpWhiteboardServletName("AuthServlet")
@HttpWhiteboardServletPattern("/api/auth/*")
public class AuthServlet extends JsonServlet {

    private static final long serialVersionUID = 1L;

    private final transient IUserService users;
    private final transient IAuthService auth;

    @Activate
    public AuthServlet(@Reference(name = "users") IUserService users, @Reference(name = "auth") IAuthService auth) {
        this.users = users;
        this.auth = auth;
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response) {
        List<String> parts = pathParts(request);
        switch (parts.size() == 1 ? parts.get(0) : "") {
            case "register" -> writeJson(response, 201, users.register(readBody(request, RegisterRequest.class)));
            case "sign-in" -> signIn(request, response);
            case "sign-out" -> signOut(request, response);
            case "forgot-password" -> forgotPassword(request, response);
            case "reset-password" -> resetPassword(request, response);
            default -> throw new MediConnectException(ErrorCode.NOT_FOUND, "This address does not exist.");
        }
    }

    /** UC1.2. */
    private void signIn(HttpServletRequest request, HttpServletResponse response) {
        SignInRequest body = readBody(request, SignInRequest.class);
        writeJson(response, 200, auth.signIn(body.email(), body.password()));
    }

    /** UC1.2. */
    private void signOut(HttpServletRequest request, HttpServletResponse response) {
        auth.signOut(requireToken(request));
        response.setStatus(204);
    }

    /** UC1.3. The answer is the same for every address, so nobody can find out which ones are registered. */
    private void forgotPassword(HttpServletRequest request, HttpServletResponse response) {
        auth.requestPasswordReset(readBody(request, ForgotPasswordRequest.class).email());
        writeJson(response, 200, MessageResponse.LINK_REQUESTED);
    }

    /** UC1.3. */
    private void resetPassword(HttpServletRequest request, HttpServletResponse response) {
        ResetPasswordRequest body = readBody(request, ResetPasswordRequest.class);
        auth.resetPassword(body.token(), body.newPassword(), body.confirmPassword());
        response.setStatus(204);
    }
}
