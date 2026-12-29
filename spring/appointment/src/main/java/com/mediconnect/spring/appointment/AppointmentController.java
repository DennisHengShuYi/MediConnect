package com.mediconnect.spring.appointment;

import com.mediconnect.api.*;
import com.mediconnect.api.dto.*;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;
import java.time.*;
import java.util.List;

@RestController
@RequestMapping("/api/appointments")
class AppointmentController {
    private final IAppointmentService appointments;
    private final IAuthService auth;
    AppointmentController(IAppointmentService appointments,IAuthService auth) {
        this.appointments=appointments; this.auth=auth;
    }
    static String token(String header) {
        if (header==null || !header.regionMatches(true,0,"Bearer ",0,7) || header.substring(7).isBlank())
            throw new MediConnectException(ErrorCode.UNAUTHENTICATED,"Please sign in.");
        return header.substring(7).strip();
    }
    @GetMapping
    List<AppointmentDto> list(@RequestHeader(HttpHeaders.AUTHORIZATION) String header,
            @RequestParam(required=false) AppointmentStatus status,
            @RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate date) {
        CurrentUser user=auth.requireRole(token(header),Role.PATIENT,Role.DOCTOR);
        return user.role()==Role.PATIENT ? appointments.listForPatient(user.userId(),status)
                : appointments.listForDoctor(user.userId(),status,date);
    }
    @GetMapping("/availability")
    AvailabilityDto availability(@RequestHeader(HttpHeaders.AUTHORIZATION) String header,
            @RequestParam Long doctorId,
            @RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE_TIME) LocalDateTime startTime) {
        auth.requireRole(token(header),Role.PATIENT);
        return appointments.checkAvailability(doctorId,startTime);
    }
    @GetMapping("/slots")
    List<LocalDateTime> slots(@RequestHeader(HttpHeaders.AUTHORIZATION) String header,
            @RequestParam Long doctorId, @RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate date) {
        auth.requireRole(token(header),Role.PATIENT);
        return appointments.getAvailableSlots(doctorId,date);
    }
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    AppointmentDto book(@RequestHeader(HttpHeaders.AUTHORIZATION) String header,@RequestBody BookAppointmentRequest body) {
        return appointments.book(auth.requireRole(token(header),Role.PATIENT).userId(),body);
    }
    record RescheduleRequest(LocalDateTime startTime) {}
    @PutMapping("/{id}/reschedule")
    AppointmentDto reschedule(@RequestHeader(HttpHeaders.AUTHORIZATION) String header,@PathVariable Long id,
            @RequestBody RescheduleRequest body) {
        return appointments.reschedule(auth.requireRole(token(header),Role.PATIENT).userId(),id,body.startTime());
    }
    @PostMapping("/{id}/cancel")
    AppointmentDto cancel(@RequestHeader(HttpHeaders.AUTHORIZATION) String header,@PathVariable Long id) {
        return appointments.cancel(auth.requireRole(token(header),Role.PATIENT).userId(),id);
    }
    @PostMapping("/{id}/complete")
    AppointmentDto complete(@RequestHeader(HttpHeaders.AUTHORIZATION) String header,@PathVariable Long id) {
        return appointments.markCompleted(auth.requireRole(token(header),Role.DOCTOR).userId(),id);
    }
    @PostMapping("/{id}/no-show")
    AppointmentDto noShow(@RequestHeader(HttpHeaders.AUTHORIZATION) String header,@PathVariable Long id) {
        return appointments.markNoShow(auth.requireRole(token(header),Role.DOCTOR).userId(),id);
    }
}
