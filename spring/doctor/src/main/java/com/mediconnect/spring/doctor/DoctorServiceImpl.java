package com.mediconnect.spring.doctor;

import java.math.BigDecimal;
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
import com.mediconnect.api.event.LeaveBlockedEvent;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Doctor records, working hours and leave. The comments in {@link IDoctorService} name the use case of each
 * method. Names and account status always come from Module 1, through {@link IUserService}.
 */
@Service
@Transactional
class DoctorServiceImpl implements IDoctorService {

    private final DoctorRecordRepository records;
    private final WorkingHoursRepository workingHours;
    private final DoctorLeaveRepository leaves;
    private final IUserService users;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    DoctorServiceImpl(DoctorRecordRepository records, WorkingHoursRepository workingHours,
            DoctorLeaveRepository leaves, IUserService users, ApplicationEventPublisher events,
            ObjectProvider<Clock> clock) {
        this.records = records;
        this.workingHours = workingHours;
        this.leaves = leaves;
        this.users = users;
        this.events = events;
        this.clock = clock.getIfUnique(Clock::systemDefaultZone);
    }

    /** Only what active doctors have, so every choice finds someone. "cardiology" and "Cardiology" are one. */
    @Override
    @Transactional(readOnly = true)
    public List<String> listSpecializations() {
        TreeSet<String> names = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        listDoctors(false).forEach(doctor -> names.add(doctor.specialization()));
        return List.copyOf(names);
    }

    @Override
    @Transactional(readOnly = true)
    public List<DoctorDto> searchBySpecialization(String specialization) {
        String text = DoctorRules.requireText("specialization", specialization, DoctorRules.SPECIALIZATION_LENGTH);
        return toDtos(records.findBySpecializationIgnoreCase(text), false);
    }

    @Override
    @Transactional(readOnly = true)
    public DoctorProfileDto getDoctorProfile(Long doctorId) {
        DoctorDto doctor = records.findById(doctorId).map(this::toDto).filter(DoctorDto::active)
                .orElseThrow(() -> new MediConnectException(ErrorCode.NOT_FOUND, "Doctor not available."));
        return new DoctorProfileDto(doctorId, doctor.name(), doctor.specialization(), doctor.qualification(),
                doctor.consultationFee(), hoursOf(doctorId));
    }

    @Override
    @Transactional(readOnly = true)
    public List<DoctorDto> listDoctors(boolean includeInactive) {
        return toDtos(records.findAll(), includeInactive);
    }

    @Override
    @Transactional(readOnly = true)
    public DoctorDto getDoctor(Long doctorId) {
        return records.findById(doctorId).map(this::toDto).orElseThrow(DoctorServiceImpl::doctorNotFound);
    }

    @Override
    @Transactional(readOnly = true)
    public List<WorkingHoursDto> getWorkingHours(Long doctorId) {
        requireDoctor(doctorId);
        return hoursOf(doctorId);
    }

    @Override
    public WorkingHoursDto addWorkingHours(Long doctorId, WorkingHoursRequest request) {
        WorkingHoursRequest range = DoctorRules.requireTimeRange(request);
        lockDoctor(doctorId);
        DoctorRules.requireNoOverlap(range, hoursOf(doctorId));
        WorkingHours hours = new WorkingHours();
        hours.setDoctorId(doctorId);
        return save(hours, range);
    }

    /** The old time range is left out of the overlap check, because the new one replaces it. */
    @Override
    public WorkingHoursDto updateWorkingHours(Long doctorId, Long workingHoursId, WorkingHoursRequest request) {
        WorkingHoursRequest range = DoctorRules.requireTimeRange(request);
        lockDoctor(doctorId);
        WorkingHours hours = findHours(doctorId, workingHoursId);
        DoctorRules.requireNoOverlap(range,
                hoursOf(doctorId).stream().filter(other -> !other.id().equals(workingHoursId)).toList());
        return save(hours, range);
    }

    /** Existing appointments stay, because they belong to Module 3. */
    @Override
    public void removeWorkingHours(Long doctorId, Long workingHoursId) {
        lockDoctor(doctorId);
        workingHours.delete(findHours(doctorId, workingHoursId));
    }

    @Override
    @Transactional(readOnly = true)
    public List<LeaveDto> listLeaves(Long doctorId) {
        requireDoctor(doctorId);
        return leavesOf(doctorId);
    }

    /** Module 3 listens for the event, to flag the appointments in these dates (UC2.5a). */
    @Override
    public LeaveDto blockLeave(Long doctorId, LeaveRequest request) {
        DoctorRules.requireLeaveDates(request, LocalDate.now(clock));
        String reason = DoctorRules.optionalText("reason", request.reason(), DoctorRules.REASON_LENGTH);
        lockDoctor(doctorId);
        DoctorRules.requireNoOverlap(request, leavesOf(doctorId));
        DoctorLeave leave = new DoctorLeave();
        leave.setDoctorId(doctorId);
        leave.setStartDate(request.startDate());
        leave.setEndDate(request.endDate());
        leave.setReason(reason);
        LeaveDto saved = leaves.save(leave).toDto();
        events.publishEvent(new LeaveBlockedEvent(doctorId, saved.startDate(), saved.endDate()));
        return saved;
    }

    @Override
    public void cancelLeave(Long doctorId, Long leaveId) {
        lockDoctor(doctorId);
        leaves.delete(leaves.findByIdAndDoctorId(leaveId, doctorId)
                .orElseThrow(() -> new MediConnectException(ErrorCode.NOT_FOUND, "This leave does not exist.")));
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isOnLeave(Long doctorId, LocalDate date) {
        requireDoctor(doctorId);
        return leaves.existsByDoctorIdAndStartDateLessThanEqualAndEndDateGreaterThanEqual(doctorId, date, date);
    }

    /** Module 1 checks the name, email and contact number, and creates the account in this transaction. */
    @Override
    public DoctorDto addDoctor(AddDoctorRequest request) {
        DoctorRecord record = new DoctorRecord();
        fillIn(record, request.specialization(), request.qualification(), request.licenceNumber(),
                request.consultationFee());
        UserDto account = users.createDoctorAccount(
                new CreateDoctorAccountRequest(request.name(), request.email(), request.contactNumber()));
        record.setDoctorId(account.id());
        return records.save(record).toDto(account.name(), isActive(account));
    }

    @Override
    public DoctorDto updateDoctor(Long doctorId, UpdateDoctorRequest request) {
        DoctorRecord record = lockDoctor(doctorId);
        UserDto account = requireNotRemoved(doctorId);
        fillIn(record, request.specialization(), request.qualification(), request.licenceNumber(),
                request.consultationFee());
        return record.toDto(account.name(), true);
    }

    /** The record stays, because old appointments and bills still need the name and the fee. */
    @Override
    public void removeDoctor(Long doctorId, Long adminId) {
        lockDoctor(doctorId);
        requireNotRemoved(doctorId);
        users.deactivateAccount(doctorId, adminId);
    }

    private static void fillIn(DoctorRecord record, String specialization, String qualification,
            String licenceNumber, BigDecimal consultationFee) {
        record.setSpecialization(DoctorRules.requireText("specialization", specialization,
                DoctorRules.SPECIALIZATION_LENGTH));
        record.setQualification(DoctorRules.requireText("qualification", qualification,
                DoctorRules.QUALIFICATION_LENGTH));
        record.setLicenceNumber(DoctorRules.requireText("licence number", licenceNumber,
                DoctorRules.LICENCE_LENGTH));
        record.setConsultationFee(DoctorRules.requireFee(consultationFee));
    }

    private WorkingHoursDto save(WorkingHours hours, WorkingHoursRequest range) {
        hours.setDayOfWeek(range.day());
        hours.setStartTime(range.startTime());
        hours.setEndTime(range.endTime());
        return workingHours.save(hours).toDto();
    }

    private WorkingHours findHours(Long doctorId, Long workingHoursId) {
        return workingHours.findByIdAndDoctorId(workingHoursId, doctorId).orElseThrow(
                () -> new MediConnectException(ErrorCode.NOT_FOUND, "These working hours do not exist."));
    }

    /** From Monday to Sunday, and each day from morning to evening. */
    private List<WorkingHoursDto> hoursOf(Long doctorId) {
        return workingHours.findByDoctorId(doctorId).stream().map(WorkingHours::toDto)
                .sorted(Comparator.comparing(WorkingHoursDto::day).thenComparing(WorkingHoursDto::startTime))
                .toList();
    }

    private List<LeaveDto> leavesOf(Long doctorId) {
        return leaves.findByDoctorIdOrderByStartDate(doctorId).stream().map(DoctorLeave::toDto).toList();
    }

    private void requireDoctor(Long doctorId) {
        if (!records.existsById(doctorId)) {
            throw doctorNotFound();
        }
    }

    /** Call this before reading the hours or leave, so they are still the newest ones when the wait is over. */
    private DoctorRecord lockDoctor(Long doctorId) {
        return records.findForChange(doctorId).orElseThrow(DoctorServiceImpl::doctorNotFound);
    }

    private UserDto requireNotRemoved(Long doctorId) {
        UserDto account = users.getUser(doctorId);
        if (!isActive(account)) {
            throw new MediConnectException(ErrorCode.CONFLICT, "This doctor has already been removed.");
        }
        return account;
    }

    private DoctorDto toDto(DoctorRecord record) {
        UserDto account = users.getUser(record.getDoctorId());
        return record.toDto(account.name(), isActive(account));
    }

    /** Asks Module 1 for all the accounts in one call, and sorts the doctors by name. */
    private List<DoctorDto> toDtos(List<DoctorRecord> found, boolean includeInactive) {
        Map<Long, UserDto> accounts = users.getUsers(found.stream().map(DoctorRecord::getDoctorId).toList())
                .stream().collect(Collectors.toMap(UserDto::id, Function.identity()));
        return found.stream()
                .map(record -> {
                    UserDto account = accounts.get(record.getDoctorId());
                    return record.toDto(account.name(), isActive(account));
                })
                .filter(doctor -> includeInactive || doctor.active())
                .sorted(Comparator.comparing(DoctorDto::name, String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(DoctorDto::doctorId))
                .toList();
    }

    private static boolean isActive(UserDto account) {
        return account.status() == AccountStatus.ACTIVE;
    }

    private static MediConnectException doctorNotFound() {
        return new MediConnectException(ErrorCode.NOT_FOUND, "This doctor does not exist.");
    }
}
