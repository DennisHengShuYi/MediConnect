package com.mediconnect.api;

import com.mediconnect.api.dto.AddDoctorRequest;
import com.mediconnect.api.dto.DoctorDto;
import com.mediconnect.api.dto.DoctorProfileDto;
import com.mediconnect.api.dto.LeaveDto;
import com.mediconnect.api.dto.LeaveRequest;
import com.mediconnect.api.dto.UpdateDoctorRequest;
import com.mediconnect.api.dto.WorkingHoursDto;
import com.mediconnect.api.dto.WorkingHoursRequest;

import java.time.LocalDate;
import java.util.List;

/**
 * Doctor records, working hours and leave. Provided by the Doctor component.
 * Also listens for DoctorApprovedEvent to create the doctor record (UC1.5).
 */
public interface IDoctorService {

    /** UC2.1. The list the patient chooses from. */
    List<String> listSpecializations();

    /** UC2.1. Active doctors only. */
    List<DoctorDto> searchBySpecialization(String specialization);

    /** UC2.2. Fails with NOT_FOUND if the doctor is not active. */
    DoctorProfileDto getDoctorProfile(Long doctorId);

    /** UC2.3. Patients pass false and admins pass true. */
    List<DoctorDto> listDoctors(boolean includeInactive);

    /**
     * Returns one doctor, active or not.
     * Called by the Appointment component to check that the doctor is active, and by the Billing
     * component to read the consultation fee (UC5.3).
     */
    DoctorDto getDoctor(Long doctorId);

    /** UC2.4, UC3.1a. Called by the Appointment component. */
    List<WorkingHoursDto> getWorkingHours(Long doctorId);

    /** UC2.4. Fails with CONFLICT if the range overlaps another range on the same day. */
    WorkingHoursDto addWorkingHours(Long doctorId, WorkingHoursRequest request);

    /** UC2.4 alternative flow. */
    WorkingHoursDto updateWorkingHours(Long doctorId, Long workingHoursId, WorkingHoursRequest request);

    /** UC2.4 alternative flow. */
    void removeWorkingHours(Long doctorId, Long workingHoursId);

    /** UC2.5. */
    List<LeaveDto> listLeaves(Long doctorId);

    /** UC2.5. Saves the leave and publishes LeaveBlockedEvent. */
    LeaveDto blockLeave(Long doctorId, LeaveRequest request);

    /** UC2.5 alternative flow. */
    void cancelLeave(Long doctorId, Long leaveId);

    /** UC3.1a. Called by the Appointment component. */
    boolean isOnLeave(Long doctorId, LocalDate date);

    /** UC2.6. Creates the account through IUserService, then saves the doctor record. */
    DoctorDto addDoctor(AddDoctorRequest request);

    /** UC2.7. */
    DoctorDto updateDoctor(Long doctorId, UpdateDoctorRequest request);

    /** UC2.7 alternative flow. Deactivates the account through IUserService. */
    void removeDoctor(Long doctorId, Long adminId);
}
