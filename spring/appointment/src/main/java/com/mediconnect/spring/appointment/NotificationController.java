package com.mediconnect.spring.appointment;

import com.mediconnect.api.*;
import com.mediconnect.api.dto.*;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import static com.mediconnect.spring.appointment.AppointmentController.token;

@RestController
@RequestMapping("/api/notifications")
class NotificationController {
    private final IAppointmentService appointments;
    private final IAuthService auth;
    NotificationController(IAppointmentService appointments,IAuthService auth) {
        this.appointments=appointments; this.auth=auth;
    }
    @GetMapping
    List<NotificationDto> list(@RequestHeader(HttpHeaders.AUTHORIZATION) String header) {
        return appointments.listNotifications(auth.requireRole(token(header),Role.PATIENT).userId());
    }
    @PostMapping("/{id}/open")
    NotificationDto open(@RequestHeader(HttpHeaders.AUTHORIZATION) String header,@PathVariable Long id) {
        return appointments.openNotification(auth.requireRole(token(header),Role.PATIENT).userId(),id);
    }
}
