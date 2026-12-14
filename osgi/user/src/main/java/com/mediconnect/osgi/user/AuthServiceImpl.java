package com.mediconnect.osgi.user;

import java.sql.Connection;
import java.sql.SQLException;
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

import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

/** Sign-in, tokens and password reset. The comments in {@link IAuthService} name each use case. */
@Component(service = IAuthService.class)
public class AuthServiceImpl implements IAuthService {

    private final UserTables tables;
    private final PasswordLinkService passwordLinks;
    private final Clock clock;

    @Activate
    public AuthServiceImpl(@Reference(name = "tables") UserTables tables,
            @Reference(name = "passwordLinks") PasswordLinkService passwordLinks) {
        this(tables, passwordLinks, Clock.systemDefaultZone());
    }

    AuthServiceImpl(UserTables tables, PasswordLinkService passwordLinks, Clock clock) {
        this.tables = tables;
        this.passwordLinks = passwordLinks;
        this.clock = clock;
    }

    /** Checks the password before the status, so only the owner of an account can see its status. */
    @Override
    public SignInResult signIn(String email, String password) {
        Optional<Account> found = email == null ? Optional.empty()
                : findByEmail(email.strip().toLowerCase(Locale.ROOT));
        if (!Passwords.matches(password, found.map(Account::passwordHash).orElse(null))) {
            throw wrongDetails();
        }
        String token = Tokens.create();
        Account account = tables.inTransaction(connection -> {
            Account current = requireUnchanged(connection, found.orElseThrow());
            TokenStore.saveSignIn(connection, Tokens.hash(token), current.id(), LocalDateTime.now(clock));
            return current;
        });
        return new SignInResult(token, account.id(), account.role());
    }

    /** Checking a password is slow. The password or the status can change at the same time, so look again. */
    private static Account requireUnchanged(Connection connection, Account checked) throws SQLException {
        Account current = AccountStore.findForChange(connection, checked.id())
                .filter(account -> checked.passwordHash().equals(account.passwordHash()))
                .orElseThrow(AuthServiceImpl::wrongDetails);
        if (current.status() != AccountStatus.ACTIVE) {
            throw new MediConnectException(ErrorCode.FORBIDDEN, reasonNotToSignIn(current.status()));
        }
        return current;
    }

    private static MediConnectException wrongDetails() {
        return new MediConnectException(ErrorCode.UNAUTHENTICATED, "Incorrect email or password.");
    }

    private Optional<Account> findByEmail(String email) {
        return tables.inTransaction(connection -> AccountStore.findByEmail(connection, email));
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
            tables.inTransaction(connection -> {
                TokenStore.deleteSignIn(connection, Tokens.hash(token));
                return null;
            });
        }
    }

    @Override
    public CurrentUser requireUser(String token) {
        Optional<Account> found = token == null ? Optional.empty()
                : tables.inTransaction(connection -> TokenStore.findActiveUser(connection, Tokens.hash(token)));
        return found.map(account -> new CurrentUser(account.id(), account.name(), account.role()))
                .orElseThrow(() -> new MediConnectException(ErrorCode.UNAUTHENTICATED, "Please sign in."));
    }

    @Override
    public CurrentUser requireRole(String token, Role... allowedRoles) {
        CurrentUser user = requireUser(token);
        if (!Arrays.asList(allowedRoles).contains(user.role())) {
            throw new MediConnectException(ErrorCode.FORBIDDEN, "You are not allowed to do this.");
        }
        return user;
    }

    @Override
    public void requestPasswordReset(String email) {
        String address = AccountRules.requireEmail(email);
        Runnable sendLink = tables.inTransaction(connection -> {
            Optional<Account> account = AccountStore.findByEmail(connection, address);
            return account.isPresent() ? passwordLinks.prepareResetLink(connection, account.get()) : () -> { };
        });
        sendLink.run();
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
        tables.inTransaction(connection -> {
            Long userId = TokenStore.findLinkOwner(connection, tokenHash)
                    .orElseThrow(AuthServiceImpl::linkCannotBeUsed);
            // Always lock the account before its links, so two requests never block each other.
            AccountStore.findForChange(connection, userId).orElseThrow(AuthServiceImpl::linkCannotBeUsed);
            if (!TokenStore.linkCanBeUsed(connection, tokenHash, now)) {
                throw linkCannotBeUsed();
            }
            AccountStore.setPasswordHash(connection, userId, Passwords.hash(newPassword));
            TokenStore.useAllLinks(connection, userId, now);
            TokenStore.deleteAllSignIns(connection, userId);
            return null;
        });
    }

    private static MediConnectException linkCannotBeUsed() {
        return AccountRules.invalid("This link has expired or was already used. Please ask for a new link.");
    }
}
