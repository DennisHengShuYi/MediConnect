package com.mediconnect.osgi.user;

import java.util.Properties;

import javax.mail.Message;
import javax.mail.MessagingException;
import javax.mail.Session;
import javax.mail.Transport;
import javax.mail.internet.InternetAddress;
import javax.mail.internet.MimeMessage;

import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** UC1.3a. Uses the mail server in the settings. Without one, it writes the email to the log instead. */
@Component(service = EmailSender.class)
public class SmtpEmailSender implements EmailSender {

    private static final Logger LOG = LoggerFactory.getLogger(SmtpEmailSender.class);

    private static final String TIMEOUT_MS = "10000";

    private final UserSettings.Mail server;

    @Activate
    public SmtpEmailSender(@Reference(name = "settings") UserSettings settings) {
        this.server = settings.mail();
    }

    @Override
    public void send(String to, String subject, String text) {
        if (server.host().isBlank()) {
            writeToLog(to, subject, text);
            return;
        }
        // JavaMail looks for its own classes through the thread, and in OSGi the thread cannot see them.
        Thread thread = Thread.currentThread();
        ClassLoader before = thread.getContextClassLoader();
        thread.setContextClassLoader(Session.class.getClassLoader());
        try {
            sendToServer(to, subject, text);
        } catch (MessagingException e) {
            throw new IllegalStateException("The mail server " + server.host() + " did not take the email", e);
        } finally {
            thread.setContextClassLoader(before);
        }
    }

    /** One entry for each line, because the log of Karaf shows a line break as "\n". */
    private static void writeToLog(String to, String subject, String text) {
        LOG.info("Simulated email, because no mail server is set. To: {}, subject: {}", to, subject);
        text.lines().filter(line -> !line.isBlank()).forEach(line -> LOG.info("  {}", line));
    }

    private void sendToServer(String to, String subject, String text) throws MessagingException {
        boolean signIn = !server.username().isBlank();
        Properties options = new Properties();
        options.setProperty("mail.smtp.host", server.host());
        options.setProperty("mail.smtp.port", String.valueOf(server.port()));
        options.setProperty("mail.smtp.auth", String.valueOf(signIn));
        options.setProperty("mail.smtp.starttls.enable", "true");
        options.setProperty("mail.smtp.connectiontimeout", TIMEOUT_MS);
        options.setProperty("mail.smtp.timeout", TIMEOUT_MS);

        MimeMessage email = new MimeMessage(Session.getInstance(options));
        email.setFrom(new InternetAddress(server.from()));
        email.setRecipient(Message.RecipientType.TO, new InternetAddress(to));
        email.setSubject(subject, "UTF-8");
        email.setText(text, "UTF-8");
        if (signIn) {
            Transport.send(email, server.username(), server.password());
        } else {
            Transport.send(email);
        }
    }
}
