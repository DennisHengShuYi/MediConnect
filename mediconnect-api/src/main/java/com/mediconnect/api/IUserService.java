package com.mediconnect.api;

import com.mediconnect.api.dto.CreateAdminRequest;
import com.mediconnect.api.dto.CreateDoctorAccountRequest;
import com.mediconnect.api.dto.PendingDoctorDto;
import com.mediconnect.api.dto.RegisterRequest;
import com.mediconnect.api.dto.UpdateProfileRequest;
import com.mediconnect.api.dto.UserDto;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;

/** Accounts and their status. Provided by the User component. */
public interface IUserService {

    /** UC1.1. Registers a patient (Active) or a doctor (Pending). Fails with CONFLICT on a duplicate email. */
    UserDto register(RegisterRequest request);

    /** UC1.1 alternative flow. Creates an Active admin account. */
    UserDto createAdmin(CreateAdminRequest request);

    /**
     * UC2.6. Creates an Active doctor account and emails a set-password link.
     * Does not publish DoctorApprovedEvent, because the Doctor component saves the record itself.
     * Called by the Doctor component.
     */
    UserDto createDoctorAccount(CreateDoctorAccountRequest request);

    /** Returns one account in any status. Called by every other component. */
    UserDto getUser(Long userId);

    /** Returns several accounts in one call, for example to show names or status in a list. */
    List<UserDto> getUsers(Collection<Long> userIds);

    /** UC1.4. */
    UserDto updateProfile(Long userId, UpdateProfileRequest request);

    /** UC1.5. */
    List<PendingDoctorDto> listPendingDoctors();

    /** UC1.5. Sets the account to Active and publishes DoctorApprovedEvent. */
    UserDto approveDoctor(Long doctorId, BigDecimal consultationFee);

    /** UC1.5 alternative flow. */
    UserDto rejectDoctor(Long doctorId, String reason);

    /** UC1.6. Finds accounts of any role by name or email. */
    List<UserDto> searchUsers(String keyword);

    /**
     * UC1.6, UC2.7. Sets the account to Deactivated and deletes its tokens.
     * Publishes DoctorDeactivatedEvent if the account is a doctor.
     * Called by the Doctor component when an admin removes a doctor.
     */
    void deactivateAccount(Long userId, Long adminId);

    /** UC1.6 alternative flow. */
    void reactivateAccount(Long userId);

    /** UC1.7. A null or blank keyword returns every patient. */
    List<UserDto> listPatients(String keyword);
}
