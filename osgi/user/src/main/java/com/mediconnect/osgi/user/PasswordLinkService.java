package com.mediconnect.osgi.user;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Deactivate;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * UC1.3a. Makes a link for choosing a new password, and emails it.
 *
 * <p>The email goes out in the background. Otherwise a slow answer would show that an email address is
 * registered.
 */
@Component(service = PasswordLinkService.class)
public class PasswordLinkService {

    private static final Logger LOG = LoggerFactory.getLogger(PasswordLinkService.class);

    private final UserTables tables;
    private final EmailSender emailSender;
    private final UserSettings settings;
    private final Clock clock;
    private final ExecutorService background = Executors.newSingleThreadExecutor(
            task -> new Thread(task, "password-emails"));

    @Activate
    public PasswordLinkService(@Reference(name = "tables") UserTables tables,
            @Reference(name = "emailSender") EmailSender emailSender,
            @Reference(name = "settings") UserSettings settings) {
        this(tables, emailSender, settings, Clock.systemDefaultZone());
    }

    PasswordLinkService(UserTables tables, EmailSender emailSender, UserSettings settings, Clock clock) {
        this.tables = tables;
        this.emailSender = emailSender;
        this.settings = settings;
        this.clock = clock;
    }

    /** Saves the link. Run the result after the transaction, so no email goes out if saving fails. */
    Runnable prepareResetLink(Connection connection, Account account) throws SQLException {
        return prepareLink(connection, account, "Reset your MediConnect password",
                "Someone asked to reset the password of your MediConnect account.",
                "If this was not you, ignore this email. Your password stays the same.");
    }

    /** Works like {@link #prepareResetLink}, for a doctor who was added by an admin. */
    Runnable prepareSetPasswordLink(Connection connection, Account account) throws SQLException {
        return prepareLink(connection, account, "Set your MediConnect password",
                "An administrator made a MediConnect account for you. Choose a password to start using it.",
                "If the link has expired, use Forgot password on the sign-in page to get a new one.");
    }

    private Runnable prepareLink(Connection connection, Account account, String subject, String reason, String note)
            throws SQLException {
        String token = Tokens.create();
        LocalDateTime now = LocalDateTime.now(clock);
        int minutes = settings.passwordLinkMinutes();
        Long linkId = TokenStore.saveLink(connection, Tokens.hash(token), account.id(), now,
                now.plusMinutes(minutes));

        // The token comes after "#", so the browser does not send it to the server when it opens the page.
        String text = """
                Hello %s,

                %s

                %s#token=%s

                The link works once, for %d minutes.
                %s
                """.formatted(account.name(), reason, settings.passwordLinkAddress(), token, minutes, note);
        return () -> background.execute(() -> send(linkId, account.email(), subject, text));
    }

    private void send(Long linkId, String to, String subject, String text) {
        try {
            emailSender.send(to, subject, text);
            tables.inTransaction(connection -> {
                TokenStore.saveSendingTime(connection, linkId, LocalDateTime.now(clock));
                return null;
            });
        } catch (RuntimeException e) {
            LOG.error("The email \"{}\" could not be sent", subject, e);
        }
    }

    @Deactivate
    public void finishSending() throws InterruptedException {
        background.shutdown();
        if (!background.awaitTermination(10, TimeUnit.SECONDS)) {
            LOG.warn("The User module stopped before every email was sent");
        }
    }
}
