package com.mediconnect.api.event;

/** UC1.6, UC2.7. User component to Appointment component, which flags upcoming appointments. */
public record DoctorDeactivatedEvent(
        Long doctorId) {
}
