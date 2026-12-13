package com.mediconnect.api.event;

import java.time.LocalDate;

/** UC2.5. Doctor component to Appointment component, which flags clashing appointments. Both dates are included. */
public record LeaveBlockedEvent(
        Long doctorId,
        LocalDate startDate,
        LocalDate endDate) {
}
