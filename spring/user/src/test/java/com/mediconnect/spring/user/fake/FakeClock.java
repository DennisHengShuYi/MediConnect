package com.mediconnect.spring.user.fake;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;

/** A clock that tests can move forward, so nobody has to wait 30 minutes. */
public class FakeClock extends Clock {

    private volatile Duration moved = Duration.ZERO;

    public void moveForward(Duration duration) {
        moved = duration;
    }

    public void reset() {
        moved = Duration.ZERO;
    }

    @Override
    public Instant instant() {
        return Instant.now().plus(moved);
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
