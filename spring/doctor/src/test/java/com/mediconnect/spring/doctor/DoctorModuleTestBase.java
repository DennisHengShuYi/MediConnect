package com.mediconnect.spring.doctor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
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
import com.mediconnect.spring.doctor.fake.FakeClock;
import com.mediconnect.spring.doctor.fake.FakeUserService;
import com.mediconnect.spring.doctor.fake.ReceivedEvents;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.function.Executable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;

/** Every test starts with empty tables, and makes the doctors it needs with the methods here. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
abstract class DoctorModuleTestBase {

    static final LocalDate TODAY = FakeClock.TODAY;
    static final long ADMIN_ID = 900;

    @Autowired
    IDoctorService doctors;
    @Autowired
    FakeUserService users;
    @Autowired
    ReceivedEvents events;
    @Autowired
    private DoctorRecordRepository records;
    @Autowired
    private WorkingHoursRepository workingHours;
    @Autowired
    private DoctorLeaveRepository leaves;
    @Autowired
    private ApplicationEventPublisher publisher;

    @BeforeEach
    void startWithNothing() {
        leaves.deleteAll();
        workingHours.deleteAll();
        records.deleteAll();
        users.reset();
        events.clear();
    }

    /** What happens in Module 1 when an admin approves a doctor. */
    void approve(DoctorApprovedEvent event) {
        publisher.publishEvent(event);
    }

    long countRecords() {
        return records.count();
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
