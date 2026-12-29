package com.mediconnect.osgi.appointment;

import com.mediconnect.api.*;
import com.mediconnect.api.dto.*;
import com.mediconnect.osgi.common.JsonServlet;
import javax.servlet.Servlet;
import javax.servlet.http.*;
import org.osgi.service.component.annotations.*;
import org.osgi.service.http.whiteboard.propertytypes.*;
import java.time.*;
import java.util.List;

@Component(service=Servlet.class)
@HttpWhiteboardServletName("AppointmentServlet")
@HttpWhiteboardServletPattern("/api/appointments/*")
public class AppointmentServlet extends JsonServlet {
    private static final long serialVersionUID=1L;
    private final transient IAppointmentService appointments;
    private final transient IAuthService auth;

    @Activate
    public AppointmentServlet(@Reference(name="appointments") IAppointmentService appointments,
            @Reference(name="auth") IAuthService auth) {
        this.appointments=appointments; this.auth=auth;
    }
    private static MediConnectException unknown() {
        return new MediConnectException(ErrorCode.NOT_FOUND,"This address does not exist.");
    }
    private static MediConnectException invalid() {
        return new MediConnectException(ErrorCode.VALIDATION,"The request is not valid.");
    }
    private static LocalDate date(String text,boolean required) {
        if(text==null && !required) return null;
        try { return LocalDate.parse(text); }
        catch(RuntimeException e) { throw invalid(); }
    }
    private static LocalDateTime time(String text) {
        try { return LocalDateTime.parse(text); }
        catch(RuntimeException e) { throw invalid(); }
    }
    private static AppointmentStatus status(String text) {
        if(text==null || text.isBlank()) return null;
        try { return AppointmentStatus.valueOf(text); }
        catch(IllegalArgumentException e) { throw invalid(); }
    }
    @Override protected void doGet(HttpServletRequest req,HttpServletResponse res) {
        CurrentUser user=auth.requireRole(requireToken(req),Role.PATIENT,Role.DOCTOR);
        List<String> parts=pathParts(req);
        if (parts.isEmpty()) {
            AppointmentStatus filter=status(req.getParameter("status"));
            LocalDate d=date(req.getParameter("date"),false);
            writeJson(res,200,user.role()==Role.PATIENT ? appointments.listForPatient(user.userId(),filter)
                    : appointments.listForDoctor(user.userId(),filter,d));
        } else if(parts.size()==1 && (parts.get(0).equals("availability") || parts.get(0).equals("slots"))) {
            auth.requireRole(requireToken(req),Role.PATIENT);
            String doctor=req.getParameter("doctorId");
            if(doctor==null) throw invalid();
            Long id=parseId(doctor);
            Object result=parts.get(0).equals("slots") ? appointments.getAvailableSlots(id,date(req.getParameter("date"),true))
                    : appointments.checkAvailability(id,time(req.getParameter("startTime")));
            writeJson(res,200,result);
        } else throw unknown();
    }
    @Override protected void doPost(HttpServletRequest req,HttpServletResponse res) {
        List<String> parts=pathParts(req);
        String token=requireToken(req);
        if(parts.isEmpty()) {
            Long patient=auth.requireRole(token,Role.PATIENT).userId();
            writeJson(res,201,appointments.book(patient,readBody(req,BookAppointmentRequest.class)));
            return;
        }
        if(parts.size()!=2) throw unknown();
        Long id=parseId(parts.get(0));
        AppointmentDto a=switch(parts.get(1)) {
            case "cancel" -> appointments.cancel(auth.requireRole(token,Role.PATIENT).userId(),id);
            case "complete" -> appointments.markCompleted(auth.requireRole(token,Role.DOCTOR).userId(),id);
            case "no-show" -> appointments.markNoShow(auth.requireRole(token,Role.DOCTOR).userId(),id);
            default -> throw unknown();
        };
        writeJson(res,200,a);
    }
    public record RescheduleRequest(LocalDateTime startTime) {}
    @Override protected void doPut(HttpServletRequest req,HttpServletResponse res) {
        Long patient=auth.requireRole(requireToken(req),Role.PATIENT).userId();
        List<String> parts=pathParts(req);
        if(parts.size()!=2 || !parts.get(1).equals("reschedule")) throw unknown();
        Long id=parseId(parts.get(0));
        writeJson(res,200,appointments.reschedule(patient,id,readBody(req,RescheduleRequest.class).startTime()));
    }
}
