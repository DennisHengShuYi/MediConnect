package com.mediconnect.api.dto;

/** Needs Reschedule is a separate flag on a BOOKED appointment, not a status. */
public enum AppointmentStatus {
    BOOKED,
    COMPLETED,
    CANCELLED,
    NO_SHOW
}
