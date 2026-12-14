package com.mediconnect.spring.user;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

import com.mediconnect.api.ErrorCode;
import com.mediconnect.api.IAuthService;
import com.mediconnect.api.MediConnectException;
import com.mediconnect.api.dto.AccountStatus;
import com.mediconnect.api.dto.CurrentUser;
import com.mediconnect.api.dto.Role;
import com.mediconnect.api.dto.SignInResult;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Sign-in, tokens and password reset. The comments in {@link IAuthService} name each use case. */
@Service
@Transactional
class AuthServiceImpl implements IAuthService {

    private final UserAccountRepository accounts;
    private final AuthTokenRepository authTokens;
    private final PasswordResetTokenRepository resetTokens;
    private final PasswordLinkService passwordLinks;
    private final EntityManager entityManager;
    private final Clock clock;

    AuthServiceImpl(UserAccountRepository accounts, AuthTokenRepository authTokens,
            PasswordResetTokenRepository resetTokens, PasswordLinkService passwordLinks,
            EntityManager entityManager, ObjectProvider<Clock> clock) {
        this.accounts = accounts;
        this.authTokens = authTokens;
        this.resetTokens = resetTokens;
        this.passwordLinks = passwordLinks;
        this.entityManager = entityManager;
        this.clock = clock.getIfUnique(Clock::systemDefaultZone);
    }

    /** Checks the password before the status, so only the owner of an account can see its status. */
    @Override
    public SignInResult signIn(String email, String password) {
        Optional<UserAccount> found = email == null ? Optional.empty()
                : accounts.findByEmail(email.strip().toLowerCase(Locale.ROOT));
        if (!Passwords.matches(password, found.map(UserAccount::getPasswordHash).orElse(null))) {
            throw wrongDetails();
        }
        UserAccount account = requireUnchanged(found.orElseThrow());
        String token = Tokens.create();
        authTokens.save(new AuthToken(Tokens.hash(token), account.getId(), LocalDateTime.now(clock)));
        return new SignInResult(token, account.getId(), account.getRole());
    }

    /** Checking a password is slow. The password or the status can change at the same time, so look again. */
    private UserAccount requireUnchanged(UserAccount account) {
        String checkedHash = account.getPasswordHash();
        entityManager.refresh(account, LockModeType.PESSIMISTIC_WRITE);
        if (!checkedHash.equals(account.getPasswordHash())) {
            throw wrongDetails();
        }
        if (account.getStatus() != AccountStatus.ACTIVE) {
            throw new MediConnectException(ErrorCode.FORBIDDEN, reasonNotToSignIn(account.getStatus()));
        }
        return account;
    }

    private static MediConnectException wrongDetails() {
        return new MediConnectException(ErrorCode.UNAUTHENTICATED, "Incorrect email or password.");
    }

    private static String reasonNotToSignIn(AccountStatus status) {
        return switch (status) {
            case PENDING -> "Your account is pending. You can sign in after an admin approves it.";
            case REJECTED -> "Your registration was rejected.";
            default -> "Your account is deactivated.";
        };
    }

    @Override
    public void signOut(String token) {
        if (token != null) {
            authTokens.deleteToken(Tokens.hash(token));
        }
    }

    @Override
    @Transactional(readOnly = true)
    public CurrentUser requireUser(String token) {
        return Optional.ofNullable(token)
                .flatMap(value -> authTokens.findActiveUser(Tokens.hash(value)))
                .map(account -> new CurrentUser(account.getId(), account.getName(), account.getRole()))
                .orElseThrow(() -> new MediConnectException(ErrorCode.UNAUTHENTICATED, "Please sign in."));
    }

    @Override
    @Transactional(readOnly = true)
    public CurrentUser requireRole(String token, Role... allowedRoles) {
        CurrentUser user = requireUser(token);
        if (!Arrays.asList(allowedRoles).contains(user.role())) {
            throw new MediConnectException(ErrorCode.FORBIDDEN, "You are not allowed to do this.");
        }
        return user;
    }

    @Override
    public void requestPasswordReset(String email) {
        accounts.findByEmail(AccountRules.requireEmail(email)).ifPresent(passwordLinks::sendResetLink);
    }

    /** Checks the new password first, so a typing mistake does not use up the link. */
    @Override
    public void resetPassword(String resetToken, String newPassword, String confirmPassword) {
        AccountRules.requirePassword(newPassword);
        if (!newPassword.equals(confirmPassword)) {
            throw AccountRules.invalid("The two passwords do not match.");
        }
        String tokenHash = Tokens.hash(resetToken == null ? "" : resetToken);
        LocalDateTime now = LocalDateTime.now(clock);

        // Always lock the account before its tokens, so two requests never block each other.
        UserAccount account = resetTokens.findUserId(tokenHash).flatMap(accounts::findForChange)
                .orElseThrow(AuthServiceImpl::linkCannotBeUsed);
        resetTokens.findForChange(tokenHash).filter(token -> token.canBeUsedAt(now))
                .orElseThrow(AuthServiceImpl::linkCannotBeUsed);
        account.setPasswordHash(Passwords.hash(newPassword));
        resetTokens.useAllOf(account.getId(), now);
        authTokens.deleteAllOf(account.getId());
    }

    private static MediConnectException linkCannotBeUsed() {
        return AccountRules.invalid("This link has expired or was already used. Please ask for a new link.");
    }
}
