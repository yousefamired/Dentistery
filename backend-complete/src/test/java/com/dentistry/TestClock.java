package com.dentistry;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;

/** A clock that stands still until a test moves it, so "two hours later" takes no time. */
public class TestClock extends Clock {

    public static final ZoneId CAIRO = ZoneId.of("Africa/Cairo");

    private volatile Instant now = Instant.now();

    /** Sets the clinic's time, such as "2027-01-04T09:00". */
    public void set(String clinicTime) {
        now = LocalDateTime.parse(clinicTime).atZone(CAIRO).toInstant();
    }

    public void forward(Duration time) {
        now = now.plus(time);
    }

    @Override
    public Instant instant() {
        return now;
    }

    @Override
    public ZoneId getZone() {
        return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zone) {
        return Clock.fixed(now, zone);
    }
}
