package com.mediconnect.spring.user.fake;

import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import com.mediconnect.spring.user.EmailSender;

/** Keeps emails instead of sending them. Emails are sent in the background, so the methods here wait. */
public class FakeEmailSender implements EmailSender {

    /** One email that would have been sent. */
    public record Email(String to, String subject, String text) {

        /** The token at the end of the link. */
        public String token() {
            return text.lines().filter(line -> line.contains("#token=")).findFirst().orElseThrow()
                    .replaceAll(".*#token=", "").strip();
        }
    }

    private final BlockingQueue<Email> emails = new LinkedBlockingQueue<>();
    private volatile boolean broken;

    @Override
    public void send(String to, String subject, String text) {
        if (broken) {
            throw new IllegalStateException("The mail server is off");
        }
        emails.add(new Email(to, subject, text));
    }

    public Email next() throws InterruptedException {
        Email email = emails.poll(5, TimeUnit.SECONDS);
        if (email == null) {
            throw new AssertionError("No email was sent");
        }
        return email;
    }

    public boolean nothingSent() throws InterruptedException {
        return emails.poll(300, TimeUnit.MILLISECONDS) == null;
    }

    public void turnOff() {
        broken = true;
    }

    public void reset() {
        emails.clear();
        broken = false;
    }
}
