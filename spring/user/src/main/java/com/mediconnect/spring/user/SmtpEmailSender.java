package com.mediconnect.spring.user;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.lang.Nullable;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/** UC1.3a. Uses the mail server in spring.mail.host. Without one, it writes the email to the log instead. */
@Component
class SmtpEmailSender implements EmailSender {

    private static final Logger LOG = LoggerFactory.getLogger(SmtpEmailSender.class);

    private final JavaMailSender mailServer;
    private final UserSettings settings;

    /** Spring only makes a JavaMailSender when spring.mail.host is set. */
    @Autowired
    SmtpEmailSender(@Nullable JavaMailSender mailServer, UserSettings settings) {
        this.mailServer = mailServer;
        this.settings = settings;
    }

    @Override
    public void send(String to, String subject, String text) {
        if (mailServer == null) {
            LOG.info("Simulated email, because no mail server is set.\nTo: {}\nSubject: {}\n\n{}", to, subject, text);
            return;
        }
        SimpleMailMessage email = new SimpleMailMessage();
        email.setFrom(settings.mailFrom());
        email.setTo(to);
        email.setSubject(subject);
        email.setText(text);
        mailServer.send(email);
    }
}
