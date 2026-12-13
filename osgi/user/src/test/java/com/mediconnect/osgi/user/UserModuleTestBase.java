package com.mediconnect.osgi.user;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import com.mediconnect.api.ErrorCode;
import com.mediconnect.api.IAuthService;
import com.mediconnect.api.IUserService;
import com.mediconnect.api.MediConnectException;
import com.mediconnect.api.dto.CreateAdminRequest;
import com.mediconnect.api.dto.Gender;
import com.mediconnect.api.dto.RegisterRequest;
import com.mediconnect.api.dto.Role;
import com.mediconnect.api.dto.UserDto;
import com.mediconnect.osgi.user.fake.FakeClock;
import com.mediconnect.osgi.user.fake.FakeEmailSender;
import com.mediconnect.osgi.user.fake.ReceivedEvents;

import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.function.Executable;

/** Builds the module the way Karaf does, on an empty database in memory for each test. */
abstract class UserModuleTestBase {

    static final String PASSWORD = "test-password-1";

    final FakeEmailSender emails = new FakeEmailSender();
    final FakeClock clock = new FakeClock();
    final ReceivedEvents events = new ReceivedEvents();

    JdbcDataSource database;
    UserTables tables;
    IUserService users;
    IAuthService auth;

    private Connection keepsDatabaseAlive;
    private PasswordLinkService passwordLinks;

    @BeforeEach
    void startWithAnEmptyDatabase() throws SQLException {
        database = new JdbcDataSource();
        database.setURL("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL");
        keepsDatabaseAlive = database.getConnection();
        tables = new UserTables(database);
        passwordLinks = new PasswordLinkService(tables, emails, settings("admin@example.com", ""), clock);
        users = new UserServiceImpl(tables, passwordLinks, events, clock);
        auth = new AuthServiceImpl(tables, passwordLinks, clock);
    }

    @AfterEach
    void deleteTheDatabase() throws Exception {
        passwordLinks.finishSending();
        keepsDatabaseAlive.close();
    }

    static UserSettings settings(String adminEmail, String adminPassword) {
        return new UserSettings(adminEmail, adminPassword, "http://localhost:8181/user/reset-password.html", 30,
                new UserSettings.Mail("", 587, "", "", "from@example.com"));
    }

    int count(String table) {
        return Integer.parseInt(read("COUNT(*)", table));
    }

    /** The value in the only row of the table. */
    String read(String column, String table) {
        try (Statement statement = keepsDatabaseAlive.createStatement();
                ResultSet rows = statement.executeQuery("SELECT " + column + " FROM " + table)) {
            assertTrue(rows.next(), () -> table + " is empty");
            String value = rows.getString(1);
            assertTrue(!rows.next(), () -> table + " has more than one row");
            return value;
        } catch (SQLException e) {
            throw new AssertionError(e);
        }
    }

    void execute(String sql) {
        try (Statement statement = keepsDatabaseAlive.createStatement()) {
            statement.execute(sql);
        } catch (SQLException e) {
            throw new AssertionError(e);
        }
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
