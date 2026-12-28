package com.mediconnect.spring.appointment;

import com.mediconnect.api.dto.*;
import java.time.LocalDateTime;
import java.util.List;
import java.util.function.Function;

/** Owns only Module 3 data. A write locks the shared guard row until commit. */
interface AppointmentStore {
    <T> T read(Function<Session,T> work);
    <T> T write(Function<Session,T> work);

    record Appointment(Long id, Long patientId, Long doctorId, LocalDateTime startTime, String reason,
                       AppointmentStatus status, boolean needsReschedule, String link,
                       LocalDateTime completedAt, boolean reminded) {}
    record Notice(Long id, Long patientId, NotificationType type, String message,
                  Long appointmentId, LocalDateTime createdAt, boolean read) {}

    interface Session {
        List<Appointment> appointments();
        Appointment save(Appointment appointment);
        List<Notice> notifications(Long patientId);
        Notice save(Notice notification);
    }
}
