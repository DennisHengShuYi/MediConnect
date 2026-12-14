package com.mediconnect.spring.user;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

import com.mediconnect.api.ErrorCode;
import com.mediconnect.api.IUserService;
import com.mediconnect.api.MediConnectException;
import com.mediconnect.api.dto.AccountStatus;
import com.mediconnect.api.dto.CreateAdminRequest;
import com.mediconnect.api.dto.CreateDoctorAccountRequest;
import com.mediconnect.api.dto.PendingDoctorDto;
import com.mediconnect.api.dto.RegisterRequest;
import com.mediconnect.api.dto.Role;
import com.mediconnect.api.dto.UpdateProfileRequest;
import com.mediconnect.api.dto.UserDto;
import com.mediconnect.api.event.DoctorApprovedEvent;
import com.mediconnect.api.event.DoctorDeactivatedEvent;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Accounts and their status. The comments in {@link IUserService} name the use case of each method. */
@Service
@Transactional
class UserServiceImpl implements IUserService {

    private final UserAccountRepository accounts;
    private final AuthTokenRepository authTokens;
    private final PasswordLinkService passwordLinks;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    UserServiceImpl(UserAccountRepository accounts, AuthTokenRepository authTokens,
            PasswordLinkService passwordLinks, ApplicationEventPublisher events, ObjectProvider<Clock> clock) {
        this.accounts = accounts;
        this.authTokens = authTokens;
        this.passwordLinks = passwordLinks;
        this.events = events;
        this.clock = clock.getIfUnique(Clock::systemDefaultZone);
    }

    @Override
    public UserDto register(RegisterRequest request) {
        if (request.role() != Role.PATIENT && request.role() != Role.DOCTOR) {
            throw AccountRules.invalid("Please choose the role patient or doctor.");
        }
        UserAccount account = newAccount(request.name(), request.email(), request.contactNumber(), request.role());
        account.setPasswordHash(Passwords.hash(AccountRules.requirePassword(request.password())));
        if (request.role() == Role.PATIENT) {
            account.setDateOfBirth(AccountRules.requireDateOfBirth(request.dateOfBirth(), LocalDate.now(clock)));
            account.setGender(AccountRules.requireChoice("gender", request.gender()));
        } else {
            account.setStatus(AccountStatus.PENDING);
            account.setSpecialization(AccountRules.requireText("specialization", request.specialization(),
                    AccountRules.SPECIALIZATION_LENGTH));
            account.setQualification(AccountRules.requireText("qualification", request.qualification(),
                    AccountRules.QUALIFICATION_LENGTH));
            account.setLicenceNumber(AccountRules.requireText("licence number", request.licenceNumber(),
                    AccountRules.LICENCE_LENGTH));
        }
        return saveNew(account).toDto();
    }

    @Override
    public UserDto createAdmin(CreateAdminRequest request) {
        UserAccount account = newAccount(request.name(), request.email(), request.contactNumber(), Role.ADMIN);
        account.setPasswordHash(Passwords.hash(AccountRules.requirePassword(request.password())));
        return saveNew(account).toDto();
    }

    @Override
    public UserDto createDoctorAccount(CreateDoctorAccountRequest request) {
        UserAccount account = saveNew(
                newAccount(request.name(), request.email(), request.contactNumber(), Role.DOCTOR));
        passwordLinks.sendSetPasswordLink(account);
        return account.toDto();
    }

    @Override
    @Transactional(readOnly = true)
    public UserDto getUser(Long userId) {
        return accounts.findById(userId).orElseThrow(UserServiceImpl::accountNotFound).toDto();
    }

    @Override
    @Transactional(readOnly = true)
    public List<UserDto> getUsers(Collection<Long> userIds) {
        return toDtos(accounts.findByIdInOrderById(userIds));
    }

    @Override
    public UserDto updateProfile(Long userId, UpdateProfileRequest request) {
        String name = AccountRules.requireText("name", request.name(), AccountRules.NAME_LENGTH);
        String email = AccountRules.requireEmail(request.email());
        String contactNumber = AccountRules.requireContactNumber(request.contactNumber());
        String address = AccountRules.optionalText("address", request.address(), AccountRules.ADDRESS_LENGTH);

        UserAccount account = accounts.findForChange(userId).orElseThrow(UserServiceImpl::accountNotFound);
        if (!email.equals(account.getEmail())) {
            requireFreeEmail(email);
        }
        account.setName(name);
        account.setEmail(email);
        account.setContactNumber(contactNumber);
        account.setAddress(address);
        return save(account).toDto();
    }

    @Override
    @Transactional(readOnly = true)
    public List<PendingDoctorDto> listPendingDoctors() {
        return accounts.findByRoleAndStatusOrderById(Role.DOCTOR, AccountStatus.PENDING).stream()
                .map(UserAccount::toPendingDoctorDto).toList();
    }

    /** The Doctor module saves its record in the same transaction, so either both are saved or neither is. */
    @Override
    public UserDto approveDoctor(Long doctorId, BigDecimal consultationFee) {
        BigDecimal fee = AccountRules.feeOrDefault(consultationFee);
        UserAccount doctor = findPendingDoctor(doctorId);
        doctor.setStatus(AccountStatus.ACTIVE);
        events.publishEvent(new DoctorApprovedEvent(doctorId, doctor.getSpecialization(), doctor.getQualification(),
                doctor.getLicenceNumber(), fee));
        return doctor.toDto();
    }

    @Override
    public UserDto rejectDoctor(Long doctorId, String reason) {
        String text = AccountRules.requireText("reason", reason, AccountRules.REASON_LENGTH);
        UserAccount doctor = findPendingDoctor(doctorId);
        doctor.setStatus(AccountStatus.REJECTED);
        doctor.setRejectionReason(text);
        return doctor.toDto();
    }

    @Override
    @Transactional(readOnly = true)
    public List<UserDto> searchUsers(String keyword) {
        return toDtos(accounts.search(AccountRules.toSearchPattern(keyword)));
    }

    @Override
    public void deactivateAccount(Long userId, Long adminId) {
        if (userId.equals(adminId)) {
            throw new MediConnectException(ErrorCode.FORBIDDEN, "You cannot deactivate your own account.");
        }
        UserAccount account = accounts.findForChange(userId).orElseThrow(UserServiceImpl::accountNotFound);
        if (account.getStatus() != AccountStatus.ACTIVE) {
            throw new MediConnectException(ErrorCode.CONFLICT, "Only an active account can be deactivated.");
        }
        account.setStatus(AccountStatus.DEACTIVATED);
        authTokens.deleteAllOf(userId);
        if (account.getRole() == Role.DOCTOR) {
            events.publishEvent(new DoctorDeactivatedEvent(userId));
        }
    }

    @Override
    public void reactivateAccount(Long userId) {
        UserAccount account = accounts.findForChange(userId).orElseThrow(UserServiceImpl::accountNotFound);
        if (account.getStatus() != AccountStatus.DEACTIVATED) {
            throw new MediConnectException(ErrorCode.CONFLICT, "Only a deactivated account can be reactivated.");
        }
        account.setStatus(AccountStatus.ACTIVE);
    }

    @Override
    @Transactional(readOnly = true)
    public List<UserDto> listPatients(String keyword) {
        return toDtos(accounts.searchByRole(Role.PATIENT, AccountRules.toSearchPattern(keyword)));
    }

    private UserAccount newAccount(String name, String email, String contactNumber, Role role) {
        UserAccount account = new UserAccount();
        account.setName(AccountRules.requireText("name", name, AccountRules.NAME_LENGTH));
        account.setEmail(AccountRules.requireEmail(email));
        account.setContactNumber(AccountRules.requireContactNumber(contactNumber));
        account.setRole(role);
        account.setStatus(AccountStatus.ACTIVE);
        account.setCreatedAt(LocalDateTime.now(clock));
        return account;
    }

    private UserAccount saveNew(UserAccount account) {
        requireFreeEmail(account.getEmail());
        return save(account);
    }

    private void requireFreeEmail(String email) {
        if (accounts.findByEmail(email).isPresent()) {
            throw emailTaken();
        }
    }

    /** Two requests can both find the email free. The database then refuses the second one. */
    private UserAccount save(UserAccount account) {
        try {
            return accounts.saveAndFlush(account);
        } catch (DataIntegrityViolationException e) {
            throw emailTaken();
        }
    }

    private UserAccount findPendingDoctor(Long doctorId) {
        UserAccount doctor = accounts.findForChange(doctorId)
                .filter(account -> account.getRole() == Role.DOCTOR)
                .orElseThrow(() -> new MediConnectException(ErrorCode.NOT_FOUND, "This doctor does not exist."));
        if (doctor.getStatus() != AccountStatus.PENDING) {
            throw new MediConnectException(ErrorCode.CONFLICT, "This doctor has already been approved or rejected.");
        }
        return doctor;
    }

    private static List<UserDto> toDtos(List<UserAccount> accounts) {
        return accounts.stream().map(UserAccount::toDto).toList();
    }

    private static MediConnectException emailTaken() {
        return new MediConnectException(ErrorCode.CONFLICT, "This email address is already registered.");
    }

    private static MediConnectException accountNotFound() {
        return new MediConnectException(ErrorCode.NOT_FOUND, "This account does not exist.");
    }
}
