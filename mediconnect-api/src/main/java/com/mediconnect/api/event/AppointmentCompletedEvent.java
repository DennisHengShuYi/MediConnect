package com.mediconnect.api.event;

import java.time.LocalDateTime;

/** UC3.5. Appointment component to Billing component, which creates the bill. */
public record AppointmentCompletedEvent(
        Long appointmentId,
        Long patientId,
        Long doctorId,
        LocalDateTime completedAt) {
}
