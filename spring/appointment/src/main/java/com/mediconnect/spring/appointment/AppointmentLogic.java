package com.mediconnect.spring.appointment;

import com.mediconnect.api.*;
import com.mediconnect.api.dto.*;
import com.mediconnect.api.event.*;
import java.time.*;
import java.util.*;
import java.util.function.Consumer;
import java.util.function.Supplier;
import static com.mediconnect.api.dto.AppointmentStatus.*;
import static com.mediconnect.api.ErrorCode.*;
import static com.mediconnect.api.dto.NotificationType.*;
import static com.mediconnect.spring.appointment.AppointmentStore.*;

/** Business rules shared by both builds; no framework or other module's implementation classes. */
class AppointmentLogic implements IAppointmentService {
    private final AppointmentStore store;
    private final IUserService users;
    private final Supplier<IDoctorService> doctors;
    private final Consumer<AppointmentCompletedEvent> completed;
    private final Clock clock;
    private static final int MINUTES = 30;
    private static final int REASON_LENGTH = 500;

    AppointmentLogic(AppointmentStore store, IUserService users, Supplier<IDoctorService> doctors,
                     Consumer<AppointmentCompletedEvent> completed, Clock clock) {
        this.store = store; this.users = users; this.doctors = doctors; this.completed = completed; this.clock = clock;
    }

    private LocalDateTime now() { return LocalDateTime.now(clock); }
    private static MediConnectException error(ErrorCode code, String message) {
        return new MediConnectException(code, message);
    }
    private static void require(boolean condition, ErrorCode code, String message) {
        if (!condition) throw error(code, message);
    }
    private IDoctorService doctorService() {
        IDoctorService service = doctors.get();
        require(service != null, CONFLICT, "Doctor service is not available.");
        return service;
    }
    private static void id(Long id) {
        require(id != null && id > 0, VALIDATION, "The ID must be a positive number.");
    }
    private static void time(LocalDateTime time) {
        require(time != null, VALIDATION, "Please select an appointment time.");
    }
    private static Appointment find(Session s, Long id) {
        id(id);
        return s.appointments().stream().filter(a -> a.id().equals(id)).findFirst()
                .orElseThrow(() -> error(NOT_FOUND, "This appointment does not exist."));
    }
    private static boolean overlaps(LocalDateTime start, LocalDateTime other) {
        return start.isBefore(other.plusMinutes(MINUTES)) && other.isBefore(start.plusMinutes(MINUTES));
    }
    private boolean isFree(List<Appointment> all, Long doctor, Long patient, LocalDateTime start, Long exclude) {
        return all.stream().noneMatch(a -> a.status() == BOOKED && !Objects.equals(a.id(), exclude)
                && (a.doctorId().equals(doctor) || Objects.equals(a.patientId(), patient))
                && overlaps(start, a.startTime()));
    }
    private List<LocalDateTime> workingSlots(IDoctorService doctor, Long doctorId, LocalDate date) {
        List<LocalDateTime> result = new ArrayList<>();
        for (WorkingHoursDto range : doctor.getWorkingHours(doctorId)) {
            if (range.day() != date.getDayOfWeek()) continue;
            LocalDateTime start = date.atTime(range.startTime());
            LocalDateTime end = date.atTime(range.endTime());
            while (!start.plusMinutes(MINUTES).isAfter(end)) {
                result.add(start);
                start = start.plusMinutes(MINUTES);
            }
        }
        return result.stream().distinct().sorted().toList();
    }
    private AvailabilityDto availability(Session s, Long doctorId, Long patientId,
                                         LocalDateTime start, Long exclude) {
        id(doctorId); time(start);
        if (!start.isAfter(now())) return new AvailabilityDto(false, "Select a future time.");
        IDoctorService doctor = doctorService();
        DoctorDto profile = doctor.getDoctor(doctorId);
        if (!profile.active()) return new AvailabilityDto(false, "This doctor is not active.");
        if (doctor.isOnLeave(doctorId, start.toLocalDate()))
            return new AvailabilityDto(false, "The doctor is on leave.");
        if (!workingSlots(doctor, doctorId, start.toLocalDate()).contains(start))
            return new AvailabilityDto(false, "The time is outside the doctor's available 30-minute slots.");
        if (!isFree(s.appointments(), doctorId, patientId, start, exclude))
            return new AvailabilityDto(false, "The time slot is already booked.");
        return new AvailabilityDto(true, null);
    }
    private AppointmentDto dto(Appointment a) {
        return new AppointmentDto(a.id(), a.patientId(), users.getUser(a.patientId()).name(),
                a.doctorId(), users.getUser(a.doctorId()).name(), a.startTime(), a.reason(), a.status(),
                a.needsReschedule(), a.link(), a.completedAt());
    }
    private NotificationDto dto(Notice n) {
        return new NotificationDto(n.id(), n.type(), n.message(), n.appointmentId(), n.createdAt(), n.read());
    }
    private Appointment change(Appointment a, LocalDateTime start, AppointmentStatus status,
                               boolean flag, LocalDateTime completedAt, boolean reminded) {
        return new Appointment(a.id(), a.patientId(), a.doctorId(), start, a.reason(), status,
                flag, a.link(), completedAt, reminded);
    }
    @Override
    public AppointmentDto book(Long patientId, BookAppointmentRequest request) {
        id(patientId);
        require(request != null, VALIDATION, "Please enter booking details.");
        String reason = request.reason() == null ? "" : request.reason().strip();
        require(!reason.isEmpty() && reason.length() <= REASON_LENGTH, VALIDATION,
                "Enter an appointment reason of 1 to 500 characters.");
        return store.write(s -> {
            AvailabilityDto available = availability(s, request.doctorId(), patientId, request.startTime(), null);
            require(available.available(), CONFLICT, available.reason());
            String link = "/appointment/consultation.html?room=" + UUID.randomUUID();
            return dto(s.save(new Appointment(null, patientId, request.doctorId(), request.startTime(),
                    reason, BOOKED, false, link, null, false)));
        });
    }
    @Override
    public AvailabilityDto checkAvailability(Long doctorId, LocalDateTime startTime) {
        return store.read(s -> availability(s, doctorId, null, startTime, null));
    }
    @Override
    public List<LocalDateTime> getAvailableSlots(Long doctorId, LocalDate date) {
        id(doctorId);
        require(date != null, VALIDATION, "Please select a date.");
        return store.read(s -> {
            IDoctorService doctor = doctorService();
            if (!doctor.getDoctor(doctorId).active() || doctor.isOnLeave(doctorId, date)) return List.of();
            List<Appointment> all = s.appointments();
            return workingSlots(doctor, doctorId, date).stream().filter(t -> t.isAfter(now()))
                    .filter(t -> isFree(all, doctorId, null, t, null)).toList();
        });
    }
    @Override
    public AppointmentDto reschedule(Long patientId, Long appointmentId, LocalDateTime newStartTime) {
        return store.write(s -> {
            Appointment a = find(s, appointmentId);
            require(a.patientId().equals(patientId), FORBIDDEN, "This appointment belongs to another patient.");
            require(a.status() == BOOKED && (a.startTime().isAfter(now()) || a.needsReschedule()),
                    CONFLICT, "Only an upcoming or flagged booking can be rescheduled.");
            AvailabilityDto available = availability(s, a.doctorId(), patientId, newStartTime, a.id());
            require(available.available(), CONFLICT, available.reason());
            return dto(s.save(change(a, newStartTime, BOOKED, false, null, false)));
        });
    }
    @Override
    public AppointmentDto cancel(Long patientId, Long appointmentId) {
        return store.write(s -> {
            Appointment a = find(s, appointmentId);
            require(a.patientId().equals(patientId), FORBIDDEN, "This appointment belongs to another patient.");
            require(a.status() == BOOKED && (a.startTime().isAfter(now()) || a.needsReschedule()),
                    CONFLICT, "Only an upcoming or flagged booking can be cancelled.");
            return dto(s.save(change(a, a.startTime(), CANCELLED, false, null, a.reminded())));
        });
    }
    private List<AppointmentDto> list(Session s, Long user, boolean patient, AppointmentStatus status, LocalDate date) {
        return s.appointments().stream()
                .filter(a -> (patient ? a.patientId() : a.doctorId()).equals(user))
                .filter(a -> status == null || a.status() == status)
                .filter(a -> date == null || a.startTime().toLocalDate().equals(date))
                .sorted(Comparator.comparing(Appointment::startTime).reversed().thenComparing(Appointment::id))
                .map(this::dto).toList();
    }
    @Override public List<AppointmentDto> listForPatient(Long patientId, AppointmentStatus status) {
        return store.read(s -> list(s, patientId, true, status, null));
    }
    @Override public List<AppointmentDto> listForDoctor(Long doctorId, AppointmentStatus status, LocalDate date) {
        return store.read(s -> list(s, doctorId, false, status, date));
    }
    private AppointmentDto mark(Long doctorId, Long appointmentId, AppointmentStatus status) {
        AppointmentDto result = store.write(s -> {
            Appointment a = find(s, appointmentId);
            require(a.doctorId().equals(doctorId), FORBIDDEN, "This appointment belongs to another doctor.");
            require(a.status() == BOOKED && !a.needsReschedule(), CONFLICT, "This appointment cannot be marked.");
            require(!a.startTime().isAfter(now()), CONFLICT, "The appointment has not started.");
            return dto(s.save(change(a, a.startTime(), status, false, status == COMPLETED ? now() : null, a.reminded())));
        });
        // The store has committed before Billing is notified.
        if (status == COMPLETED) completed.accept(new AppointmentCompletedEvent(result.id(), result.patientId(),
                result.doctorId(), result.completedAt()));
        return result;
    }
    @Override public AppointmentDto markCompleted(Long doctorId, Long appointmentId) {
        return mark(doctorId, appointmentId, COMPLETED);
    }
    @Override public AppointmentDto markNoShow(Long doctorId, Long appointmentId) {
        return mark(doctorId, appointmentId, NO_SHOW);
    }
    @Override public AppointmentDto getAppointment(Long appointmentId) {
        return store.read(s -> dto(find(s, appointmentId)));
    }
    @Override public boolean hasAppointment(Long doctorId, Long patientId) {
        return store.read(s -> s.appointments().stream().anyMatch(a -> a.doctorId().equals(doctorId)
                && a.patientId().equals(patientId) && a.status() != CANCELLED));
    }
    @Override public Map<AppointmentStatus, Long> countByStatus(LocalDate from, LocalDate to) {
        require(from == null || to == null || !from.isAfter(to), VALIDATION, "The date range is invalid.");
        return store.read(s -> {
            Map<AppointmentStatus, Long> counts = new EnumMap<>(AppointmentStatus.class);
            for (AppointmentStatus status : AppointmentStatus.values()) counts.put(status, 0L);
            for (Appointment a : s.appointments()) {
                LocalDate d = a.startTime().toLocalDate();
                if ((from == null || !d.isBefore(from)) && (to == null || !d.isAfter(to)))
                    counts.merge(a.status(), 1L, Long::sum);
            }
            return counts;
        });
    }
    @Override public List<NotificationDto> listNotifications(Long patientId) {
        return store.read(s -> s.notifications(patientId).stream()
                .sorted(Comparator.comparing(Notice::createdAt).reversed().thenComparing(Notice::id, Comparator.reverseOrder()))
                .map(this::dto).toList());
    }
    @Override public NotificationDto openNotification(Long patientId, Long notificationId) {
        id(notificationId);
        return store.write(s -> {
            Notice n = s.notifications(patientId).stream().filter(x -> x.id().equals(notificationId)).findFirst()
                    .orElseThrow(() -> error(NOT_FOUND, "This notification does not exist."));
            return dto(s.save(new Notice(n.id(), n.patientId(), n.type(), n.message(), n.appointmentId(), n.createdAt(), true)));
        });
    }
    private void notify(Session s, Appointment a, NotificationType type, String message, LocalDateTime now) {
        s.save(new Notice(null, a.patientId(), type, message, a.id(), now, false));
    }
    void sendReminders() {
        store.write(s -> {
            LocalDateTime now = now();
            for (Appointment a : s.appointments()) {
                if (a.status() == BOOKED && !a.needsReschedule() && !a.reminded() &&
                        a.startTime().isAfter(now) && !a.startTime().isAfter(now.plusHours(24))) {
                    notify(s, a, REMINDER, "Appointment reminder: your consultation is on " + a.startTime(), now);
                    s.save(change(a, a.startTime(), BOOKED, false, null, true));
                }
            }
            return null;
        });
    }
    void flagAppointments(Long doctorId, LocalDate from, LocalDate to) {
        store.write(s -> {
            LocalDateTime now = now();
            for (Appointment a : s.appointments()) {
                LocalDate d = a.startTime().toLocalDate();
                if (a.status() == BOOKED && !a.needsReschedule() && a.doctorId().equals(doctorId)
                        && a.startTime().isAfter(now) && (from == null || !d.isBefore(from))
                        && (to == null || !d.isAfter(to))) {
                    s.save(change(a, a.startTime(), BOOKED, true, null, a.reminded()));
                    notify(s, a, NEEDS_RESCHEDULE,
                            "Your doctor is unavailable for the appointment on " + a.startTime()
                            + ". Please reschedule or cancel.", now);
                }
            }
            return null;
        });
    }
}
