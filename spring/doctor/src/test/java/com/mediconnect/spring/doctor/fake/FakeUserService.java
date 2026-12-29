package com.mediconnect.spring.doctor.fake;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentSkipListMap;
import java.util.concurrent.atomic.AtomicLong;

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

/**
 * Stands in for Module 1, so this module is tested alone. It keeps accounts in memory, and has only the methods
 * that this module uses.
 */
public class FakeUserService implements IUserService {

    private final Map<Long, UserDto> accounts = new ConcurrentSkipListMap<>();
    private final AtomicLong lastId = new AtomicLong();

    public void reset() {
        accounts.clear();
    }

    public int count() {
        return accounts.size();
    }

    public void setStatus(Long id, AccountStatus status) {
        accounts.computeIfPresent(id, (key, old) -> new UserDto(id, old.name(), old.email(), old.contactNumber(),
                old.address(), old.role(), status, old.dateOfBirth(), old.gender()));
    }

    @Override
    public UserDto createDoctorAccount(CreateDoctorAccountRequest request) {
        if (accounts.values().stream().anyMatch(account -> account.email().equals(request.email()))) {
            throw new MediConnectException(ErrorCode.CONFLICT, "This email address is already registered.");
        }
        UserDto account = new UserDto(lastId.incrementAndGet(), request.name(), request.email(),
                request.contactNumber(), null, Role.DOCTOR, AccountStatus.ACTIVE, null, null);
        accounts.put(account.id(), account);
        return account;
    }

    @Override
    public UserDto getUser(Long userId) {
        UserDto account = accounts.get(userId);
        if (account == null) {
            throw new MediConnectException(ErrorCode.NOT_FOUND, "This account does not exist.");
        }
        return account;
    }

    @Override
    public List<UserDto> getUsers(Collection<Long> userIds) {
        return accounts.values().stream().filter(account -> userIds.contains(account.id())).toList();
    }

    @Override
    public void deactivateAccount(Long userId, Long adminId) {
        if (getUser(userId).status() != AccountStatus.ACTIVE) {
            throw new MediConnectException(ErrorCode.CONFLICT, "Only an active account can be deactivated.");
        }
        setStatus(userId, AccountStatus.DEACTIVATED);
    }

    @Override
    public UserDto register(RegisterRequest request) {
        throw new UnsupportedOperationException();
    }

    @Override
    public UserDto createAdmin(CreateAdminRequest request) {
        throw new UnsupportedOperationException();
    }

    @Override
    public UserDto updateProfile(Long userId, UpdateProfileRequest request) {
        throw new UnsupportedOperationException();
    }

    @Override
    public List<PendingDoctorDto> listPendingDoctors() {
        throw new UnsupportedOperationException();
    }

    @Override
    public UserDto approveDoctor(Long doctorId, BigDecimal consultationFee) {
        throw new UnsupportedOperationException();
    }

    @Override
    public UserDto rejectDoctor(Long doctorId, String reason) {
        throw new UnsupportedOperationException();
    }

    @Override
    public List<UserDto> searchUsers(String keyword) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void reactivateAccount(Long userId) {
        throw new UnsupportedOperationException();
    }

    @Override
    public List<UserDto> listPatients(String keyword) {
        throw new UnsupportedOperationException();
    }
}
