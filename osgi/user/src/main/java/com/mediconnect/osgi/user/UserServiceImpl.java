package com.mediconnect.osgi.user;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;

import com.mediconnect.api.ErrorCode;
import com.mediconnect.api.IUserService;
import com.mediconnect.api.MediConnectException;
import com.mediconnect.api.dto.AccountStatus;
import com.mediconnect.api.dto.CreateAdminRequest;
import com.mediconnect.api.dto.CreateDoctorAccountRequest;
import com.mediconnect.api.dto.Gender;
import com.mediconnect.api.dto.PendingDoctorDto;
import com.mediconnect.api.dto.RegisterRequest;
import com.mediconnect.api.dto.Role;
import com.mediconnect.api.dto.UpdateProfileRequest;
import com.mediconnect.api.dto.UserDto;
import com.mediconnect.api.event.DoctorApprovedEvent;
import com.mediconnect.api.event.DoctorDeactivatedEvent;
import com.mediconnect.api.event.EventTopics;

import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.osgi.service.event.Event;
import org.osgi.service.event.EventAdmin;

/** Accounts and their status. The comments in {@link IUserService} name the use case of each method. */
@Component(service = IUserService.class)
public class UserServiceImpl implements IUserService {

    private final UserTables tables;
    private final PasswordLinkService passwordLinks;
    private final EventAdmin events;
    private final Clock clock;

    @Activate
    public UserServiceImpl(@Reference(name = "tables") UserTables tables,
            @Reference(name = "passwordLinks") PasswordLinkService passwordLinks,
            @Reference(name = "events") EventAdmin events) {
        this(tables, passwordLinks, events, Clock.systemDefaultZone());
    }

    UserServiceImpl(UserTables tables, PasswordLinkService passwordLinks, EventAdmin events, Clock clock) {
        this.tables = tables;
        this.passwordLinks = passwordLinks;
        this.events = events;
        this.clock = clock;
    }

    @Override
    public UserDto register(RegisterRequest request) {
        if (request.role() != Role.PATIENT && request.role() != Role.DOCTOR) {
            throw AccountRules.invalid("Please choose the role patient or doctor.");
        }
        Account account = request.role() == Role.PATIENT ? newPatient(request) : newDoctor(request);
        return tables.inTransaction(connection -> AccountStore.insert(connection, account)).toDto();
    }

    private Account newPatient(RegisterRequest request) {
        Account basics = newAccount(request.name(), request.email(), request.contactNumber(), Role.PATIENT);
        String password = AccountRules.requirePassword(request.password());
        LocalDate dateOfBirth = AccountRules.requireDateOfBirth(request.dateOfBirth(), LocalDate.now(clock));
        Gender gender = AccountRules.requireChoice("gender", request.gender());
        return new Account(null, basics.name(), basics.email(), Passwords.hash(password), basics.contactNumber(),
                null, Role.PATIENT, AccountStatus.ACTIVE, dateOfBirth, gender, null, null, null,
                basics.createdAt());
    }

    private Account newDoctor(RegisterRequest request) {
        Account basics = newAccount(request.name(), request.email(), request.contactNumber(), Role.DOCTOR);
        String password = AccountRules.requirePassword(request.password());
        String specialization = AccountRules.requireText("specialization", request.specialization(),
                AccountRules.SPECIALIZATION_LENGTH);
        String qualification = AccountRules.requireText("qualification", request.qualification(),
                AccountRules.QUALIFICATION_LENGTH);
        String licenceNumber = AccountRules.requireText("licence number", request.licenceNumber(),
                AccountRules.LICENCE_LENGTH);
        return new Account(null, basics.name(), basics.email(), Passwords.hash(password), basics.contactNumber(),
                null, Role.DOCTOR, AccountStatus.PENDING, null, null, specialization, qualification, licenceNumber,
                basics.createdAt());
    }

    @Override
    public UserDto createAdmin(CreateAdminRequest request) {
        Account basics = newAccount(request.name(), request.email(), request.contactNumber(), Role.ADMIN);
        String password = AccountRules.requirePassword(request.password());
        Account account = new Account(null, basics.name(), basics.email(), Passwords.hash(password),
                basics.contactNumber(), null, Role.ADMIN, AccountStatus.ACTIVE, null, null, null, null, null,
                basics.createdAt());
        return tables.inTransaction(connection -> AccountStore.insert(connection, account)).toDto();
    }

    @Override
    public UserDto createDoctorAccount(CreateDoctorAccountRequest request) {
        Account account = newAccount(request.name(), request.email(), request.contactNumber(), Role.DOCTOR);

        record Saved(Account account, Runnable sendLink) {
        }
        Saved saved = tables.inTransaction(connection -> {
            Account doctor = AccountStore.insert(connection, account);
            return new Saved(doctor, passwordLinks.prepareSetPasswordLink(connection, doctor));
        });
        saved.sendLink().run();
        return saved.account().toDto();
    }

    @Override
    public UserDto getUser(Long userId) {
        return tables.inTransaction(connection -> AccountStore.find(connection, userId))
                .orElseThrow(UserServiceImpl::accountNotFound).toDto();
    }

    @Override
    public List<UserDto> getUsers(Collection<Long> userIds) {
        return toDtos(tables.inTransaction(connection -> AccountStore.findAll(connection, userIds)));
    }

    @Override
    public UserDto updateProfile(Long userId, UpdateProfileRequest request) {
        String name = AccountRules.requireText("name", request.name(), AccountRules.NAME_LENGTH);
        String email = AccountRules.requireEmail(request.email());
        String contactNumber = AccountRules.requireContactNumber(request.contactNumber());
        String address = AccountRules.optionalText("address", request.address(), AccountRules.ADDRESS_LENGTH);

        return tables.inTransaction(connection -> {
            AccountStore.updateProfile(connection, userId, name, email, contactNumber, address);
            return AccountStore.find(connection, userId);
        }).orElseThrow(UserServiceImpl::accountNotFound).toDto();
    }

    @Override
    public List<PendingDoctorDto> listPendingDoctors() {
        return tables.inTransaction(connection ->
                AccountStore.findByRoleAndStatus(connection, Role.DOCTOR, AccountStatus.PENDING)).stream()
                .map(Account::toPendingDoctorDto).toList();
    }

    @Override
    public UserDto approveDoctor(Long doctorId, BigDecimal consultationFee) {
        BigDecimal fee = AccountRules.feeOrDefault(consultationFee);
        Account doctor = tables.inTransaction(connection -> {
            requirePendingDoctor(connection, doctorId);
            AccountStore.setStatus(connection, doctorId, AccountStatus.ACTIVE);
            return AccountStore.find(connection, doctorId).orElseThrow();
        });
        send(EventTopics.DOCTOR_APPROVED, new DoctorApprovedEvent(doctorId, doctor.specialization(),
                doctor.qualification(), doctor.licenceNumber(), fee));
        return doctor.toDto();
    }

    @Override
    public UserDto rejectDoctor(Long doctorId, String reason) {
        String text = AccountRules.requireText("reason", reason, AccountRules.REASON_LENGTH);
        return tables.inTransaction(connection -> {
            requirePendingDoctor(connection, doctorId);
            AccountStore.reject(connection, doctorId, text);
            return AccountStore.find(connection, doctorId).orElseThrow();
        }).toDto();
    }

    @Override
    public List<UserDto> searchUsers(String keyword) {
        String pattern = AccountRules.toSearchPattern(keyword);
        return toDtos(tables.inTransaction(connection -> AccountStore.search(connection, pattern)));
    }

    @Override
    public void deactivateAccount(Long userId, Long adminId) {
        if (userId.equals(adminId)) {
            throw new MediConnectException(ErrorCode.FORBIDDEN, "You cannot deactivate your own account.");
        }
        Account account = tables.inTransaction(connection -> {
            Account found = requireStatus(connection, userId, AccountStatus.ACTIVE,
                    "Only an active account can be deactivated.");
            AccountStore.setStatus(connection, userId, AccountStatus.DEACTIVATED);
            TokenStore.deleteAllSignIns(connection, userId);
            return found;
        });
        if (account.role() == Role.DOCTOR) {
            send(EventTopics.DOCTOR_DEACTIVATED, new DoctorDeactivatedEvent(userId));
        }
    }

    @Override
    public void reactivateAccount(Long userId) {
        tables.inTransaction(connection -> {
            requireStatus(connection, userId, AccountStatus.DEACTIVATED,
                    "Only a deactivated account can be reactivated.");
            AccountStore.setStatus(connection, userId, AccountStatus.ACTIVE);
            return null;
        });
    }

    @Override
    public List<UserDto> listPatients(String keyword) {
        String pattern = AccountRules.toSearchPattern(keyword);
        return toDtos(tables.inTransaction(connection ->
                AccountStore.searchByRole(connection, Role.PATIENT, pattern)));
    }

    /** What every new account has. It has no password yet. */
    private Account newAccount(String name, String email, String contactNumber, Role role) {
        return new Account(null, AccountRules.requireText("name", name, AccountRules.NAME_LENGTH),
                AccountRules.requireEmail(email), null, AccountRules.requireContactNumber(contactNumber), null, role,
                AccountStatus.ACTIVE, null, null, null, null, null, LocalDateTime.now(clock));
    }

    private static void requirePendingDoctor(Connection connection, Long doctorId) throws SQLException {
        Account doctor = AccountStore.findForChange(connection, doctorId)
                .filter(account -> account.role() == Role.DOCTOR)
                .orElseThrow(() -> new MediConnectException(ErrorCode.NOT_FOUND, "This doctor does not exist."));
        if (doctor.status() != AccountStatus.PENDING) {
            throw new MediConnectException(ErrorCode.CONFLICT, "This doctor has already been approved or rejected.");
        }
    }

    private static Account requireStatus(Connection connection, Long userId, AccountStatus status, String message)
            throws SQLException {
        Account account = AccountStore.findForChange(connection, userId)
                .orElseThrow(UserServiceImpl::accountNotFound);
        if (account.status() != status) {
            throw new MediConnectException(ErrorCode.CONFLICT, message);
        }
        return account;
    }

    /**
     * Sent after saving. sendEvent waits until every module has handled it, so a new doctor is in the doctor
     * list before the admin gets an answer. If a module fails, Karaf writes that to the log.
     */
    private void send(String topic, Object event) {
        events.sendEvent(new Event(topic, Map.of(EventTopics.PAYLOAD, event)));
    }

    private static List<UserDto> toDtos(List<Account> accounts) {
        return accounts.stream().map(Account::toDto).toList();
    }

    private static MediConnectException accountNotFound() {
        return new MediConnectException(ErrorCode.NOT_FOUND, "This account does not exist.");
    }
}
