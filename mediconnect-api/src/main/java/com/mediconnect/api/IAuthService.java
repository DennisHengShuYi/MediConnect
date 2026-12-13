package com.mediconnect.api;

import com.mediconnect.api.dto.CurrentUser;
import com.mediconnect.api.dto.Role;
import com.mediconnect.api.dto.SignInResult;

/**
 * Sign-in, tokens and password reset. Provided by the User component.
 * Used by every other component to check the token of each request.
 */
public interface IAuthService {

    /** UC1.2. Fails with UNAUTHENTICATED for wrong details, FORBIDDEN if the account is not Active. */
    SignInResult signIn(String email, String password);

    /** UC1.2. Deletes the token. Does nothing if the token does not exist. */
    void signOut(String token);

    /** UC1.2. Returns the signed-in user, or fails with UNAUTHENTICATED. */
    CurrentUser requireUser(String token);

    /** Same as {@link #requireUser}, and fails with FORBIDDEN if the user has none of the given roles. */
    CurrentUser requireRole(String token, Role... allowedRoles);

    /** UC1.3, UC1.3a. Emails a reset link. Never reveals whether the email address is registered. */
    void requestPasswordReset(String email);

    /** UC1.3. Fails with VALIDATION if the passwords differ or the token is expired or used. */
    void resetPassword(String resetToken, String newPassword, String confirmPassword);
}
