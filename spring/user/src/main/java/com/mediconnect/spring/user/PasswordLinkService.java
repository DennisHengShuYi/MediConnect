package com.mediconnect.spring.user;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import jakarta.annotation.PreDestroy;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * UC1.3a. Makes a link for choosing a new password, and emails it.
 *
 * <p>The email goes out in the background. Otherwise a slow answer would show that an email address is
 * registered.
 */
@Service
class PasswordLinkService {

    private static final Logger LOG = LoggerFactory.getLogger(PasswordLinkService.class);

    private final PasswordResetTokenRepository tokens;
    private final EmailSender emailSender;
    private final UserSettings settings;
    private final Clock clock;
    private final ExecutorService background = Executors.newSingleThreadExecutor(
            task -> new Thread(task, "password-emails"));

    PasswordLinkService(PasswordResetTokenRepository tokens, EmailSender emailSender, UserSettings settings,
            ObjectProvider<Clock> clock) {
        this.tokens = tokens;
        this.emailSender = emailSender;
        this.settings = settings;
        this.clock = clock.getIfUnique(Clock::systemDefaultZone);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void sendResetLink(UserAccount account) {
        sendLink(account, "Reset your MediConnect password",
                "Someone asked to reset the password of your MediConnect account.",
                "If this was not you, ignore this email. Your password stays the same.");
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void sendSetPasswordLink(UserAccount account) {
        sendLink(account, "Set your MediConnect password",
                "An administrator made a MediConnect account for you. Choose a password to start using it.",
                "If the link has expired, use Forgot password on the sign-in page to get a new one.");
    }

    private void sendLink(UserAccount account, String subject, String reason, String note) {
        String token = Tokens.create();
        LocalDateTime now = LocalDateTime.now(clock);
        int minutes = settings.passwordLinkMinutes();
        Long tokenId = tokens.save(new PasswordResetToken(Tokens.hash(token), account.getId(), now,
                now.plusMinutes(minutes))).getId();

        // The token comes after "#", so the browser does not send it to the server when it opens the page.
        String text = """
                Hello %s,

                %s

                %s#token=%s

                The link works once, for %d minutes.
                %s
                """.formatted(account.getName(), reason, settings.passwordLinkAddress(), token, minutes, note);
        String to = account.getEmail();
        afterSaving(() -> background.execute(() -> send(tokenId, to, subject, text)));
    }

    private void send(Long tokenId, String to, String subject, String text) {
        try {
            emailSender.send(to, subject, text);
            tokens.saveSendingTime(tokenId, LocalDateTime.now(clock));
        } catch (RuntimeException e) {
            LOG.error("The email \"{}\" could not be sent", subject, e);
        }
    }

    /** No email goes out if saving the account or the token fails. */
    private static void afterSaving(Runnable task) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                task.run();
            }
        });
    }

    @PreDestroy
    void finishSending() throws InterruptedException {
        background.shutdown();
        if (!background.awaitTermination(10, TimeUnit.SECONDS)) {
            LOG.warn("MediConnect stopped before every email was sent");
        }
    }
}
