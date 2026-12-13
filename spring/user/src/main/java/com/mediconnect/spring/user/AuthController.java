package com.mediconnect.spring.user;

import com.mediconnect.api.IAuthService;
import com.mediconnect.api.IUserService;
import com.mediconnect.api.dto.RegisterRequest;
import com.mediconnect.api.dto.SignInResult;
import com.mediconnect.api.dto.UserDto;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Everything a person can do before they are signed in, and signing out. */
@RestController
@RequestMapping("/api/auth")
class AuthController {

    private final IUserService users;
    private final IAuthService auth;

    AuthController(IUserService users, IAuthService auth) {
        this.users = users;
        this.auth = auth;
    }

    /** UC1.1. */
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    UserDto register(@RequestBody RegisterRequest request) {
        return users.register(request);
    }

    /** UC1.2. */
    @PostMapping("/sign-in")
    SignInResult signIn(@RequestBody SignInRequest request) {
        return auth.signIn(request.email(), request.password());
    }

    /** UC1.2. */
    @PostMapping("/sign-out")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void signOut(@RequestHeader(HttpHeaders.AUTHORIZATION) String header) {
        auth.signOut(Tokens.fromHeader(header));
    }

    /** UC1.3. The answer is the same for every address, so nobody can find out which ones are registered. */
    @PostMapping("/forgot-password")
    MessageResponse forgotPassword(@RequestBody ForgotPasswordRequest request) {
        auth.requestPasswordReset(request.email());
        return MessageResponse.LINK_REQUESTED;
    }

    /** UC1.3. */
    @PostMapping("/reset-password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void resetPassword(@RequestBody ResetPasswordRequest request) {
        auth.resetPassword(request.token(), request.newPassword(), request.confirmPassword());
    }
}
