package com.mediconnect.spring.user;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

@ExtendWith(OutputCaptureExtension.class)
class SmtpEmailSenderTest {

    private static final UserSettings SETTINGS =
            new UserSettings("admin@example.com", "", "http://localhost/reset", 30, "from@example.com");

    private final JavaMailSender mailServer = mock(JavaMailSender.class);

    @Test
    void sendsTheEmailWhenAMailServerIsSet() {
        new SmtpEmailSender(mailServer, SETTINGS).send("to@example.com", "Subject", "Text");

        ArgumentCaptor<SimpleMailMessage> sent = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailServer).send(sent.capture());
        assertEquals("from@example.com", sent.getValue().getFrom());
        assertArrayEquals(new String[] {"to@example.com"}, sent.getValue().getTo());
        assertEquals("Subject", sent.getValue().getSubject());
        assertEquals("Text", sent.getValue().getText());
    }

    @Test
    void writesTheEmailToTheLogWithoutAMailServer(CapturedOutput log) {
        new SmtpEmailSender(null, SETTINGS).send("to@example.com", "Subject", "The link");

        assertTrue(log.getOut().contains("Simulated email"), log.getOut());
        assertTrue(log.getOut().contains("to@example.com"), log.getOut());
        assertTrue(log.getOut().contains("The link"), log.getOut());
    }

    @Test
    void doesNotHideAProblemWithTheMailServer() {
        doThrow(new MailSendException("off")).when(mailServer).send(any(SimpleMailMessage.class));

        assertThrows(MailSendException.class,
                () -> new SmtpEmailSender(mailServer, SETTINGS).send("to@example.com", "Subject", "Text"));
    }
}
