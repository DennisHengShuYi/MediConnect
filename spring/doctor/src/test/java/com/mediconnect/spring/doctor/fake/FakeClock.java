package com.mediconnect.spring.doctor.fake;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;

/** A clock that always shows 10:00 on the same day, so tests can use fixed dates. */
public class FakeClock extends Clock {

    public static final LocalDate TODAY = LocalDate.of(2026, 3, 16);

    @Override
    public Instant instant() {
        return TODAY.atTime(LocalTime.of(10, 0)).atZone(getZone()).toInstant();
    }

    @Override
    public ZoneId getZone() {
        return ZoneId.systemDefault();
    }

    @Override
    public Clock withZone(ZoneId zone) {
        throw new UnsupportedOperationException();
    }
}
