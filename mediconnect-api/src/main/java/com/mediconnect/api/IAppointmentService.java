package com.mediconnect.api;

import com.mediconnect.api.dto.AppointmentDto;
import com.mediconnect.api.dto.AppointmentStatus;
import com.mediconnect.api.dto.AvailabilityDto;
import com.mediconnect.api.dto.BookAppointmentRequest;
import com.mediconnect.api.dto.NotificationDto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Appointments and in-app notifications. Provided by the Appointment component.
 * Also listens for LeaveBlockedEvent and DoctorDeactivatedEvent to flag appointments (UC2.5a),
 * and runs the hourly reminder job (UC3.6). Neither needs a method here.
 */
public interface IAppointmentService {

    /** UC3.1, UC3.1b. Fails with CONFLICT and the reason if the slot is not available. */
    AppointmentDto book(Long patientId, BookAppointmentRequest request);

    /** UC3.1a. */
    AvailabilityDto checkAvailability(Long doctorId, LocalDateTime startTime);

    /** UC3.1, UC3.2. Start times of the free 30-minute slots on that date. */
    List<LocalDateTime> getAvailableSlots(Long doctorId, LocalDate date);

    /** UC3.2. Keeps the link, and clears the Needs Reschedule flag and the reminded mark. */
    AppointmentDto reschedule(Long patientId, Long appointmentId, LocalDateTime newStartTime);

    /** UC3.3. */
    AppointmentDto cancel(Long patientId, Long appointmentId);

    /** UC3.4. A null status returns all of the patient's appointments. */
    List<AppointmentDto> listForPatient(Long patientId, AppointmentStatus status);

    /** UC3.4, UC3.5. A null status or date means no filter on it. */
    List<AppointmentDto> listForDoctor(Long doctorId, AppointmentStatus status, LocalDate date);

    /** UC3.5. Publishes AppointmentCompletedEvent. */
    AppointmentDto markCompleted(Long doctorId, Long appointmentId);

    /** UC3.5 alternative flow. */
    AppointmentDto markNoShow(Long doctorId, Long appointmentId);

    /** UC4.4, UC5.1. Called by the Records and Billing components to check the doctor and the status. */
    AppointmentDto getAppointment(Long appointmentId);

    /** UC4.6. Ignores cancelled appointments. Called by the Records component. */
    boolean hasAppointment(Long doctorId, Long patientId);

    /** UC5.5. A null date means no limit. Every status is in the map. Called by the Billing component. */
    Map<AppointmentStatus, Long> countByStatus(LocalDate from, LocalDate to);

    /** UC3.7. Newest first. */
    List<NotificationDto> listNotifications(Long patientId);

    /** UC3.7. Marks the notification as read and returns it. */
    NotificationDto openNotification(Long patientId, Long notificationId);
}
