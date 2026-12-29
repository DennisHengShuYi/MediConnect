package com.mediconnect.osgi.doctor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import com.mediconnect.api.ErrorCode;
import com.mediconnect.api.IDoctorService;
import com.mediconnect.api.MediConnectException;
import com.mediconnect.api.dto.AddDoctorRequest;
import com.mediconnect.api.dto.LeaveRequest;
import com.mediconnect.api.dto.WorkingHoursRequest;
import com.mediconnect.api.event.DoctorApprovedEvent;
import com.mediconnect.api.event.EventTopics;
import com.mediconnect.osgi.doctor.fake.FakeClock;
import com.mediconnect.osgi.doctor.fake.FakeUserService;
import com.mediconnect.osgi.doctor.fake.ReceivedEvents;

import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.function.Executable;
import org.osgi.service.event.Event;

/** Builds the module the way Karaf does, on an empty database in memory for each test. */
abstract class DoctorModuleTestBase {

    static final LocalDate TODAY = FakeClock.TODAY;
    static final long ADMIN_ID = 900;

    final FakeUserService users = new FakeUserService();
    final ReceivedEvents events = new ReceivedEvents();

    JdbcDataSource database;
    DoctorTables tables;
    IDoctorService doctors;

    private Connection keepsDatabaseAlive;

    @BeforeEach
    void startWithAnEmptyDatabase() throws SQLException {
        database = new JdbcDataSource();
        database.setURL("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL");
        keepsDatabaseAlive = database.getConnection();
        tables = new DoctorTables(database);
        doctors = new DoctorServiceImpl(tables, users, events, new FakeClock());
    }

    @AfterEach
    void deleteTheDatabase() throws SQLException {
        keepsDatabaseAlive.close();
    }

    /** What happens in Module 1 when an admin approves a doctor. */
    void approve(DoctorApprovedEvent event) {
        new DoctorApprovedHandler(tables)
                .handleEvent(new Event(EventTopics.DOCTOR_APPROVED, Map.of(EventTopics.PAYLOAD, event)));
    }

    long countRecords() {
        return tables.inTransaction(DoctorStore::findAll).size();
    }

    void execute(String sql) {
        try (Statement statement = keepsDatabaseAlive.createStatement()) {
            statement.execute(sql);
        } catch (SQLException e) {
            throw new AssertionError(e);
        }
    }

    static AddDoctorRequest doctorRequest(String name, String specialization, String fee) {
        return new AddDoctorRequest(name, name.toLowerCase().replace(' ', '.') + "@example.com", "0123456789",
                specialization, "MBBS", "MMC-00001", fee == null ? null : new BigDecimal(fee));
    }

    /** Adds an active doctor and returns the ID. */
    Long doctor(String name, String specialization) {
        return doctors.addDoctor(doctorRequest(name, specialization, "250")).doctorId();
    }

    static WorkingHoursRequest hours(DayOfWeek day, String start, String end) {
        return new WorkingHoursRequest(day, start == null ? null : LocalTime.parse(start),
                end == null ? null : LocalTime.parse(end));
    }

    /** Days after today. A negative number is in the past. */
    static LeaveRequest leave(int firstDay, int lastDay) {
        return new LeaveRequest(TODAY.plusDays(firstDay), TODAY.plusDays(lastDay), "Conference");
    }

    static void assertFails(ErrorCode code, String messagePart, Executable action) {
        MediConnectException e = assertThrows(MediConnectException.class, action);
        assertEquals(code, e.getCode(), e.getMessage());
        assertTrue(e.getMessage().contains(messagePart),
                () -> "\"" + e.getMessage() + "\" should contain \"" + messagePart + "\"");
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
