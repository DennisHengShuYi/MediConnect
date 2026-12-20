package com.mediconnect.osgi.doctor;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.mediconnect.api.ErrorCode;
import com.mediconnect.api.IDoctorService;
import com.mediconnect.api.IUserService;
import com.mediconnect.api.MediConnectException;
import com.mediconnect.api.dto.AccountStatus;
import com.mediconnect.api.dto.AddDoctorRequest;
import com.mediconnect.api.dto.CreateDoctorAccountRequest;
import com.mediconnect.api.dto.DoctorDto;
import com.mediconnect.api.dto.DoctorProfileDto;
import com.mediconnect.api.dto.LeaveDto;
import com.mediconnect.api.dto.LeaveRequest;
import com.mediconnect.api.dto.UpdateDoctorRequest;
import com.mediconnect.api.dto.UserDto;
import com.mediconnect.api.dto.WorkingHoursDto;
import com.mediconnect.api.dto.WorkingHoursRequest;
import com.mediconnect.api.event.EventTopics;
import com.mediconnect.api.event.LeaveBlockedEvent;

import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.osgi.service.event.Event;
import org.osgi.service.event.EventAdmin;

/**
 * Doctor records, working hours and leave. The comments in {@link IDoctorService} name the use case of each
 * method. Names and account status always come from Module 1, through {@link IUserService}.
 */
@Component(service = IDoctorService.class)
public class DoctorServiceImpl implements IDoctorService {

    private final DoctorTables tables;
    private final IUserService users;
    private final EventAdmin events;
    private final Clock clock;

    @Activate
    public DoctorServiceImpl(@Reference(name = "tables") DoctorTables tables,
            @Reference(name = "users") IUserService users, @Reference(name = "events") EventAdmin events) {
        this(tables, users, events, Clock.systemDefaultZone());
    }

    DoctorServiceImpl(DoctorTables tables, IUserService users, EventAdmin events, Clock clock) {
        this.tables = tables;
        this.users = users;
        this.events = events;
        this.clock = clock;
    }

    /** Only what active doctors have, so every choice finds someone. "cardiology" and "Cardiology" are one. */
    @Override
    public List<String> listSpecializations() {
        TreeSet<String> names = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        listDoctors(false).forEach(doctor -> names.add(doctor.specialization()));
        return List.copyOf(names);
    }

    @Override
    public List<DoctorDto> searchBySpecialization(String specialization) {
        String text = DoctorRules.requireText("specialization", specialization, DoctorRules.SPECIALIZATION_LENGTH);
        return toDtos(tables.inTransaction(connection -> DoctorStore.findBySpecialization(connection, text)), false);
    }

    @Override
    public DoctorProfileDto getDoctorProfile(Long doctorId) {
        DoctorDto doctor = tables.inTransaction(connection -> DoctorStore.find(connection, doctorId))
                .map(this::toDto).filter(DoctorDto::active)
                .orElseThrow(() -> new MediConnectException(ErrorCode.NOT_FOUND, "Doctor not available."));
        return new DoctorProfileDto(doctorId, doctor.name(), doctor.specialization(), doctor.qualification(),
                doctor.consultationFee(), getWorkingHours(doctorId));
    }

    @Override
    public List<DoctorDto> listDoctors(boolean includeInactive) {
        return toDtos(tables.inTransaction(DoctorStore::findAll), includeInactive);
    }

    @Override
    public DoctorDto getDoctor(Long doctorId) {
        return toDto(tables.inTransaction(connection -> requireDoctor(connection, doctorId)));
    }

    @Override
    public List<WorkingHoursDto> getWorkingHours(Long doctorId) {
        return tables.inTransaction(connection -> {
            requireDoctor(connection, doctorId);
            return DoctorStore.findHours(connection, doctorId);
        });
    }

    @Override
    public WorkingHoursDto addWorkingHours(Long doctorId, WorkingHoursRequest request) {
        WorkingHoursRequest range = DoctorRules.requireTimeRange(request);
        return tables.inTransaction(connection -> {
            lockDoctor(connection, doctorId);
            DoctorRules.requireNoOverlap(range, DoctorStore.findHours(connection, doctorId));
            return toDto(DoctorStore.insertHours(connection, doctorId, range), range);
        });
    }

    /** The old time range is left out of the overlap check, because the new one replaces it. */
    @Override
    public WorkingHoursDto updateWorkingHours(Long doctorId, Long workingHoursId, WorkingHoursRequest request) {
        WorkingHoursRequest range = DoctorRules.requireTimeRange(request);
        return tables.inTransaction(connection -> {
            lockDoctor(connection, doctorId);
            Map<Boolean, List<WorkingHoursDto>> hours = DoctorStore.findHours(connection, doctorId).stream()
                    .collect(Collectors.partitioningBy(other -> other.id().equals(workingHoursId)));
            if (hours.get(true).isEmpty()) {
                throw hoursNotFound();
            }
            DoctorRules.requireNoOverlap(range, hours.get(false));
            DoctorStore.updateHours(connection, workingHoursId, range);
            return toDto(workingHoursId, range);
        });
    }

    /** Existing appointments stay, because they belong to Module 3. */
    @Override
    public void removeWorkingHours(Long doctorId, Long workingHoursId) {
        if (tables.inTransaction(connection -> DoctorStore.deleteHours(connection, doctorId, workingHoursId)) == 0) {
            throw hoursNotFound();
        }
    }

    @Override
    public List<LeaveDto> listLeaves(Long doctorId) {
        return tables.inTransaction(connection -> {
            requireDoctor(connection, doctorId);
            return DoctorStore.findLeaves(connection, doctorId);
        });
    }

    /** Module 3 listens for the event, to flag the appointments in these dates (UC2.5a). */
    @Override
    public LeaveDto blockLeave(Long doctorId, LeaveRequest request) {
        DoctorRules.requireLeaveDates(request, LocalDate.now(clock));
        LeaveRequest leave = new LeaveRequest(request.startDate(), request.endDate(),
                DoctorRules.optionalText("reason", request.reason(), DoctorRules.REASON_LENGTH));
        LeaveDto saved = tables.inTransaction(connection -> {
            lockDoctor(connection, doctorId);
            DoctorRules.requireNoOverlap(leave, DoctorStore.findLeaves(connection, doctorId));
            return new LeaveDto(DoctorStore.insertLeave(connection, doctorId, leave), leave.startDate(),
                    leave.endDate(), leave.reason());
        });
        events.sendEvent(new Event(EventTopics.LEAVE_BLOCKED, Map.of(EventTopics.PAYLOAD,
                new LeaveBlockedEvent(doctorId, saved.startDate(), saved.endDate()))));
        return saved;
    }

    @Override
    public void cancelLeave(Long doctorId, Long leaveId) {
        if (tables.inTransaction(connection -> DoctorStore.deleteLeave(connection, doctorId, leaveId)) == 0) {
            throw new MediConnectException(ErrorCode.NOT_FOUND, "This leave does not exist.");
        }
    }

    @Override
    public boolean isOnLeave(Long doctorId, LocalDate date) {
        return tables.inTransaction(connection -> {
            requireDoctor(connection, doctorId);
            return DoctorStore.isOnLeave(connection, doctorId, date);
        });
    }

    /**
     * Module 1 saves the account in its own transaction, so a rollback here cannot undo it. If the record cannot
     * be saved, the account is deactivated instead, and nobody can sign in with it.
     */
    @Override
    public DoctorDto addDoctor(AddDoctorRequest request) {
        DoctorRecord details = check(null, request.specialization(), request.qualification(),
                request.licenceNumber(), request.consultationFee());
        UserDto account = users.createDoctorAccount(
                new CreateDoctorAccountRequest(request.name(), request.email(), request.contactNumber()));
        DoctorRecord doctor = new DoctorRecord(account.id(), details.specialization(), details.qualification(),
                details.licenceNumber(), details.consultationFee());
        try {
            tables.inTransaction(connection -> {
                DoctorStore.insert(connection, doctor);
                return null;
            });
        } catch (RuntimeException e) {
            users.deactivateAccount(account.id(), null);
            throw e;
        }
        return doctor.toDto(account);
    }

    @Override
    public DoctorDto updateDoctor(Long doctorId, UpdateDoctorRequest request) {
        UserDto account = requireNotRemoved(doctorId);
        DoctorRecord doctor = check(doctorId, request.specialization(), request.qualification(),
                request.licenceNumber(), request.consultationFee());
        tables.inTransaction(connection -> {
            DoctorStore.update(connection, doctor);
            return null;
        });
        return doctor.toDto(account);
    }

    /** The record stays, because old appointments and bills still need the name and the fee. */
    @Override
    public void removeDoctor(Long doctorId, Long adminId) {
        requireNotRemoved(doctorId);
        users.deactivateAccount(doctorId, adminId);
    }

    private static DoctorRecord check(Long doctorId, String specialization, String qualification,
            String licenceNumber, BigDecimal consultationFee) {
        return new DoctorRecord(doctorId,
                DoctorRules.requireText("specialization", specialization, DoctorRules.SPECIALIZATION_LENGTH),
                DoctorRules.requireText("qualification", qualification, DoctorRules.QUALIFICATION_LENGTH),
                DoctorRules.requireText("licence number", licenceNumber, DoctorRules.LICENCE_LENGTH),
                DoctorRules.requireFee(consultationFee));
    }

    private static WorkingHoursDto toDto(Long id, WorkingHoursRequest range) {
        return new WorkingHoursDto(id, range.day(), range.startTime(), range.endTime());
    }

    private static DoctorRecord requireDoctor(Connection connection, Long doctorId) throws SQLException {
        return DoctorStore.find(connection, doctorId).orElseThrow(DoctorServiceImpl::doctorNotFound);
    }

    /** Call this before reading the hours or leave, so they are still the newest ones when the wait is over. */
    private static void lockDoctor(Connection connection, Long doctorId) throws SQLException {
        DoctorStore.findForChange(connection, doctorId).orElseThrow(DoctorServiceImpl::doctorNotFound);
    }

    private UserDto requireNotRemoved(Long doctorId) {
        tables.inTransaction(connection -> requireDoctor(connection, doctorId));
        UserDto account = users.getUser(doctorId);
        if (account.status() != AccountStatus.ACTIVE) {
            throw new MediConnectException(ErrorCode.CONFLICT, "This doctor has already been removed.");
        }
        return account;
    }

    private DoctorDto toDto(DoctorRecord doctor) {
        return doctor.toDto(users.getUser(doctor.doctorId()));
    }

    /** Asks Module 1 for all the accounts in one call, and sorts the doctors by name. */
    private List<DoctorDto> toDtos(List<DoctorRecord> found, boolean includeInactive) {
        Map<Long, UserDto> accounts = users.getUsers(found.stream().map(DoctorRecord::doctorId).toList())
                .stream().collect(Collectors.toMap(UserDto::id, Function.identity()));
        return found.stream()
                .map(doctor -> doctor.toDto(accounts.get(doctor.doctorId())))
                .filter(doctor -> includeInactive || doctor.active())
                .sorted(Comparator.comparing(DoctorDto::name, String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(DoctorDto::doctorId))
                .toList();
    }

    private static MediConnectException doctorNotFound() {
        return new MediConnectException(ErrorCode.NOT_FOUND, "This doctor does not exist.");
    }

    private static MediConnectException hoursNotFound() {
        return new MediConnectException(ErrorCode.NOT_FOUND, "These working hours do not exist.");
    }
}
