package com.mediconnect.spring.user;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import javax.sql.DataSource;

import com.mediconnect.api.ErrorCode;
import com.mediconnect.api.IAuthService;
import com.mediconnect.api.IUserService;
import com.mediconnect.api.MediConnectException;
import com.mediconnect.api.dto.CreateAdminRequest;
import com.mediconnect.api.dto.Gender;
import com.mediconnect.api.dto.RegisterRequest;
import com.mediconnect.api.dto.Role;
import com.mediconnect.api.dto.UserDto;
import com.mediconnect.spring.user.fake.FakeClock;
import com.mediconnect.spring.user.fake.FakeEmailSender;
import com.mediconnect.spring.user.fake.ReceivedEvents;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.function.Executable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/** Every test starts with empty tables, and makes the accounts it needs with the methods here. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
abstract class UserModuleTestBase {

    static final String PASSWORD = "test-password-1";

    @Autowired
    IUserService users;
    @Autowired
    IAuthService auth;
    @Autowired
    DataSource database;
    @Autowired
    UserAccountRepository accounts;
    @Autowired
    AuthTokenRepository authTokens;
    @Autowired
    PasswordResetTokenRepository resetTokens;
    @Autowired
    FakeEmailSender emails;
    @Autowired
    FakeClock clock;
    @Autowired
    ReceivedEvents events;

    @BeforeEach
    void startWithNothing() {
        authTokens.deleteAll();
        resetTokens.deleteAll();
        accounts.deleteAll();
        emails.reset();
        clock.reset();
        events.clear();
    }

    static RegisterRequest patientRequest(String name, String email) {
        return new RegisterRequest(name, email, PASSWORD, "0123456789", Role.PATIENT,
                LocalDate.of(2000, 1, 31), Gender.FEMALE, null, null, null);
    }

    static RegisterRequest doctorRequest(String name, String email) {
        return new RegisterRequest(name, email, PASSWORD, "0123456789", Role.DOCTOR,
                null, null, "Cardiology", "MBBS", "MMC-00001");
    }

    UserDto patient(String name, String email) {
        return users.register(patientRequest(name, email));
    }

    UserDto pendingDoctor(String name, String email) {
        return users.register(doctorRequest(name, email));
    }

    /** An approved doctor. The approval event is cleared. */
    UserDto doctor(String name, String email) {
        UserDto doctor = users.approveDoctor(pendingDoctor(name, email).id(), new BigDecimal("250"));
        events.clear();
        return doctor;
    }

    UserDto admin(String name, String email) {
        return users.createAdmin(new CreateAdminRequest(name, email, PASSWORD, "0123456789"));
    }

    static MediConnectException assertFails(ErrorCode code, Executable action) {
        MediConnectException e = assertThrows(MediConnectException.class, action);
        assertEquals(code, e.getCode(), e.getMessage());
        return e;
    }

    static void assertFails(ErrorCode code, String messagePart, Executable action) {
        String message = assertFails(code, action).getMessage();
        assertTrue(message.contains(messagePart),
                () -> "\"" + message + "\" should contain \"" + messagePart + "\"");
    }

    /** Runs the action on several threads at the same moment, and returns the errors. */
    static List<Throwable> atTheSameMoment(int times, Executable action) throws Exception {
        ExecutorService threads = Executors.newFixedThreadPool(times);
        try {
            CyclicBarrier start = new CyclicBarrier(times);
            List<Future<Throwable>> results = new ArrayList<>();
            for (int i = 0; i < times; i++) {
                results.add(threads.submit(() -> {
                    start.await();
                    return errorOf(action);
                }));
            }
            List<Throwable> errors = new ArrayList<>();
            for (Future<Throwable> result : results) {
                if (result.get() != null) {
                    errors.add(result.get());
                }
            }
            return errors;
        } finally {
            threads.shutdownNow();
        }
    }

    private static Throwable errorOf(Executable action) {
        try {
            action.execute();
            return null;
        } catch (Throwable e) {
            return e;
        }
    }
}
