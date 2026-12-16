package com.example.library.support;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;

/** Horloge de test : part d'un {@link Clock#fixed} et avance à la demande, pour simuler un retard. */
public class MutableClock extends Clock {

    private Clock current;

    public MutableClock(Clock start) {
        this.current = start;
    }

    public void advanceDays(long days) {
        current = Clock.offset(current, Duration.ofDays(days));
    }

    @Override
    public ZoneId getZone() {
        return current.getZone();
    }

    @Override
    public Clock withZone(ZoneId zone) {
        return current.withZone(zone);
    }

    @Override
    public Instant instant() {
        return current.instant();
    }
}
