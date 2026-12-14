package com.mediconnect.spring.user;

import java.util.List;

import com.mediconnect.api.IAuthService;
import com.mediconnect.api.IUserService;
import com.mediconnect.api.dto.CreateAdminRequest;
import com.mediconnect.api.dto.CurrentUser;
import com.mediconnect.api.dto.PendingDoctorDto;
import com.mediconnect.api.dto.Role;
import com.mediconnect.api.dto.UpdateProfileRequest;
import com.mediconnect.api.dto.UserDto;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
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

/** Your own profile, and what an admin can do with accounts. Every method first checks who is asking. */
@RestController
@RequestMapping("/api/users")
class UserController {

    private final IUserService users;
    private final IAuthService auth;

    UserController(IUserService users, IAuthService auth) {
        this.users = users;
        this.auth = auth;
    }

    /** UC1.4. */
    @GetMapping("/me")
    UserDto myProfile(@RequestHeader(HttpHeaders.AUTHORIZATION) String header) {
        return users.getUser(requireUser(header).userId());
    }

    /** UC1.4. The account comes from the token, so nobody can change someone else's profile. */
    @PutMapping("/me")
    UserDto updateMyProfile(@RequestHeader(HttpHeaders.AUTHORIZATION) String header,
            @RequestBody UpdateProfileRequest request) {
        return users.updateProfile(requireUser(header).userId(), request);
    }

    /** UC1.1 alternative flow. */
    @PostMapping("/admins")
    @ResponseStatus(HttpStatus.CREATED)
    UserDto createAdmin(@RequestHeader(HttpHeaders.AUTHORIZATION) String header,
            @RequestBody CreateAdminRequest request) {
        requireAdmin(header);
        return users.createAdmin(request);
    }

    /** UC1.5. */
    @GetMapping("/pending-doctors")
    List<PendingDoctorDto> listPendingDoctors(@RequestHeader(HttpHeaders.AUTHORIZATION) String header) {
        requireAdmin(header);
        return users.listPendingDoctors();
    }

    /** UC1.5. */
    @PostMapping("/{id}/approve")
    UserDto approveDoctor(@RequestHeader(HttpHeaders.AUTHORIZATION) String header, @PathVariable Long id,
            @RequestBody ApproveDoctorRequest request) {
        requireAdmin(header);
        return users.approveDoctor(id, request.consultationFee());
    }

    /** UC1.5 alternative flow. */
    @PostMapping("/{id}/reject")
    UserDto rejectDoctor(@RequestHeader(HttpHeaders.AUTHORIZATION) String header, @PathVariable Long id,
            @RequestBody RejectDoctorRequest request) {
        requireAdmin(header);
        return users.rejectDoctor(id, request.reason());
    }

    /** UC1.6. */
    @GetMapping
    List<UserDto> searchUsers(@RequestHeader(HttpHeaders.AUTHORIZATION) String header,
            @RequestParam(required = false) String search) {
        requireAdmin(header);
        return users.searchUsers(search);
    }

    /** UC1.6. */
    @PostMapping("/{id}/deactivate")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deactivateAccount(@RequestHeader(HttpHeaders.AUTHORIZATION) String header, @PathVariable Long id) {
        users.deactivateAccount(id, requireAdmin(header).userId());
    }

    /** UC1.6 alternative flow. */
    @PostMapping("/{id}/reactivate")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void reactivateAccount(@RequestHeader(HttpHeaders.AUTHORIZATION) String header, @PathVariable Long id) {
        requireAdmin(header);
        users.reactivateAccount(id);
    }

    /** UC1.7. */
    @GetMapping("/patients")
    List<UserDto> listPatients(@RequestHeader(HttpHeaders.AUTHORIZATION) String header,
            @RequestParam(required = false) String search) {
        requireAdmin(header);
        return users.listPatients(search);
    }

    private CurrentUser requireUser(String header) {
        return auth.requireUser(Tokens.fromHeader(header));
    }

    private CurrentUser requireAdmin(String header) {
        return auth.requireRole(Tokens.fromHeader(header), Role.ADMIN);
    }
}
