package com.mediconnect.spring.user;

/** Sends one email. Tests use a fake one, so they never reach a real mail server. */
public interface EmailSender {

    /** Fails with any RuntimeException when the email could not be sent. */
    void send(String to, String subject, String text);
}
