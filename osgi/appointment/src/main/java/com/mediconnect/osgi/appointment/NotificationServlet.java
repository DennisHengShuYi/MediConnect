package com.mediconnect.osgi.appointment;

import com.mediconnect.api.*;
import com.mediconnect.api.dto.Role;
import com.mediconnect.osgi.common.JsonServlet;
import javax.servlet.Servlet;
import javax.servlet.http.*;
import org.osgi.service.component.annotations.*;
import org.osgi.service.http.whiteboard.propertytypes.*;
import java.util.List;

@Component(service=Servlet.class)
@HttpWhiteboardServletName("NotificationServlet")
@HttpWhiteboardServletPattern("/api/notifications/*")
public class NotificationServlet extends JsonServlet {
    private static final long serialVersionUID=1L;
    private final transient IAppointmentService appointments;
    private final transient IAuthService auth;
    @Activate
    public NotificationServlet(@Reference(name="appointments") IAppointmentService appointments,
            @Reference(name="auth") IAuthService auth) {
        this.appointments=appointments; this.auth=auth;
    }
    @Override protected void doGet(HttpServletRequest req,HttpServletResponse res) {
        Long patient=auth.requireRole(requireToken(req),Role.PATIENT).userId();
        if(!pathParts(req).isEmpty()) throw new MediConnectException(ErrorCode.NOT_FOUND,"This address does not exist.");
        writeJson(res,200,appointments.listNotifications(patient));
    }
    @Override protected void doPost(HttpServletRequest req,HttpServletResponse res) {
        Long patient=auth.requireRole(requireToken(req),Role.PATIENT).userId();
        List<String> parts=pathParts(req);
        if(parts.size()!=2 || !parts.get(1).equals("open"))
            throw new MediConnectException(ErrorCode.NOT_FOUND,"This address does not exist.");
        writeJson(res,200,appointments.openNotification(patient,parseId(parts.get(0))));
    }
}
