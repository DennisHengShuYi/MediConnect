package com.mediconnect.osgi.user;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mediconnect.osgi.user.fake.FakeMailServer;
import com.mediconnect.osgi.user.fake.LogCapture;

import org.junit.jupiter.api.Test;

class SmtpEmailSenderTest {

    private static EmailSender senderWith(String host, int port) {
        return new SmtpEmailSender(new UserSettings("admin@example.com", "", "http://localhost/reset", 30,
                new UserSettings.Mail(host, port, "", "", "from@example.com")));
    }

    @Test
    void sendsTheEmailWhenAMailServerIsSet() throws Exception {
        try (FakeMailServer server = new FakeMailServer()) {
            senderWith("localhost", server.port()).send("to@example.com", "Subject", "Hello 陈, the link");

            String received = server.receivedText();
            assertTrue(received.contains("MAIL FROM:<from@example.com>"), received);
            assertTrue(received.contains("RCPT TO:<to@example.com>"), received);
            assertTrue(received.contains("Subject: Subject"), received);
            assertTrue(received.toLowerCase().contains("charset=utf-8"), received);
        }
    }

    @Test
    void sendsALinkThatCanBeRead() throws Exception {
        try (FakeMailServer server = new FakeMailServer()) {
            senderWith("localhost", server.port()).send("to@example.com", "Subject", "http://localhost/reset#token-1");

            assertTrue(server.receivedText().contains("http://localhost/reset#token-1"));
        }
    }

    @Test
    void writesTheEmailToTheLogWithoutAMailServer() {
        try (LogCapture log = new LogCapture()) {
            senderWith("", 587).send("to@example.com", "Subject", "The link");

            assertTrue(log.text().contains("Simulated email"), log.text());
            assertTrue(log.text().contains("to@example.com"), log.text());
            assertTrue(log.text().contains("The link"), log.text());
        }
    }

    @Test
    void doesNotHideAProblemWithTheMailServer() throws Exception {
        int closedPort;
        try (FakeMailServer server = new FakeMailServer()) {
            closedPort = server.port();
        }
        assertThrows(IllegalStateException.class,
                () -> senderWith("localhost", closedPort).send("to@example.com", "Subject", "Text"));
    }
}
