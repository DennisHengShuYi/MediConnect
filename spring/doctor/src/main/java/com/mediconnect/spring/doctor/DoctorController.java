package com.mediconnect.spring.doctor;

import java.util.List;

import com.mediconnect.api.IAuthService;
import com.mediconnect.api.IDoctorService;
import com.mediconnect.api.dto.AddDoctorRequest;
import com.mediconnect.api.dto.CurrentUser;
import com.mediconnect.api.dto.DoctorDto;
import com.mediconnect.api.dto.DoctorProfileDto;
import com.mediconnect.api.dto.LeaveDto;
import com.mediconnect.api.dto.LeaveRequest;
import com.mediconnect.api.dto.Role;
import com.mediconnect.api.dto.UpdateDoctorRequest;
import com.mediconnect.api.dto.WorkingHoursDto;
import com.mediconnect.api.dto.WorkingHoursRequest;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Finding doctors, a doctor's own hours and leave, and what an admin can do with doctor records. Every method
 * first checks who is asking. "me" in an address is the doctor who is signed in, so no doctor can change the
 * hours or leave of another doctor.
 */
@RestController
@RequestMapping("/api/doctors")
class DoctorController {

    private final IDoctorService doctors;
    private final IAuthService auth;

    DoctorController(IDoctorService doctors, IAuthService auth) {
        this.doctors = doctors;
        this.auth = auth;
    }

    /** UC2.3, or UC2.1 with a specialization. Only an admin's list has doctors who are not active. */
    @GetMapping
    List<DoctorDto> listDoctors(@RequestHeader(HttpHeaders.AUTHORIZATION) String header,
            @RequestParam(required = false) String specialization) {
        CurrentUser user = requireRole(header, Role.PATIENT, Role.ADMIN);
        return specialization == null ? doctors.listDoctors(user.role() == Role.ADMIN)
                : doctors.searchBySpecialization(specialization);
    }

    /** UC2.1. */
    @GetMapping("/specializations")
    List<String> listSpecializations(@RequestHeader(HttpHeaders.AUTHORIZATION) String header) {
        requireRole(header, Role.PATIENT, Role.ADMIN);
        return doctors.listSpecializations();
    }

    /** UC2.2. */
    @GetMapping("/{id}/profile")
    DoctorProfileDto getProfile(@RequestHeader(HttpHeaders.AUTHORIZATION) String header, @PathVariable Long id) {
        requireRole(header, Role.PATIENT, Role.ADMIN);
        return doctors.getDoctorProfile(id);
    }

    /** UC2.4. */
    @GetMapping("/me/working-hours")
    List<WorkingHoursDto> getWorkingHours(@RequestHeader(HttpHeaders.AUTHORIZATION) String header) {
        return doctors.getWorkingHours(requireDoctor(header));
    }

    /** UC2.4. */
    @PostMapping("/me/working-hours")
    @ResponseStatus(HttpStatus.CREATED)
    WorkingHoursDto addWorkingHours(@RequestHeader(HttpHeaders.AUTHORIZATION) String header,
            @RequestBody WorkingHoursRequest request) {
        return doctors.addWorkingHours(requireDoctor(header), request);
    }

    /** UC2.4. */
    @PutMapping("/me/working-hours/{id}")
    WorkingHoursDto updateWorkingHours(@RequestHeader(HttpHeaders.AUTHORIZATION) String header,
            @PathVariable Long id, @RequestBody WorkingHoursRequest request) {
        return doctors.updateWorkingHours(requireDoctor(header), id, request);
    }

    /** UC2.4. */
    @DeleteMapping("/me/working-hours/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void removeWorkingHours(@RequestHeader(HttpHeaders.AUTHORIZATION) String header, @PathVariable Long id) {
        doctors.removeWorkingHours(requireDoctor(header), id);
    }

    /** UC2.5. */
    @GetMapping("/me/leaves")
    List<LeaveDto> listLeaves(@RequestHeader(HttpHeaders.AUTHORIZATION) String header) {
        return doctors.listLeaves(requireDoctor(header));
    }

    /** UC2.5. */
    @PostMapping("/me/leaves")
    @ResponseStatus(HttpStatus.CREATED)
    LeaveDto blockLeave(@RequestHeader(HttpHeaders.AUTHORIZATION) String header, @RequestBody LeaveRequest request) {
        return doctors.blockLeave(requireDoctor(header), request);
    }

    /** UC2.5. */
    @DeleteMapping("/me/leaves/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void cancelLeave(@RequestHeader(HttpHeaders.AUTHORIZATION) String header, @PathVariable Long id) {
        doctors.cancelLeave(requireDoctor(header), id);
    }

    /** UC2.6. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    DoctorDto addDoctor(@RequestHeader(HttpHeaders.AUTHORIZATION) String header,
            @RequestBody AddDoctorRequest request) {
        requireRole(header, Role.ADMIN);
        return doctors.addDoctor(request);
    }

    /** UC2.7. */
    @GetMapping("/{id}")
    DoctorDto getDoctor(@RequestHeader(HttpHeaders.AUTHORIZATION) String header, @PathVariable Long id) {
        requireRole(header, Role.ADMIN);
        return doctors.getDoctor(id);
    }

    /** UC2.7. */
    @PutMapping("/{id}")
    DoctorDto updateDoctor(@RequestHeader(HttpHeaders.AUTHORIZATION) String header, @PathVariable Long id,
            @RequestBody UpdateDoctorRequest request) {
        requireRole(header, Role.ADMIN);
        return doctors.updateDoctor(id, request);
    }

    /** UC2.7. */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void removeDoctor(@RequestHeader(HttpHeaders.AUTHORIZATION) String header, @PathVariable Long id) {
        doctors.removeDoctor(id, requireRole(header, Role.ADMIN).userId());
    }

    private Long requireDoctor(String header) {
        return requireRole(header, Role.DOCTOR).userId();
    }

    private CurrentUser requireRole(String header, Role... roles) {
        return auth.requireRole(Tokens.fromHeader(header), roles);
    }
}
