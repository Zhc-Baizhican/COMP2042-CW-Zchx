package com.comp2042;

import com.comp2042.controller.RunClock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Tests for the run clock. The nanosecond source is injected, so the whole
 * arithmetic — including paused time and freezing — is checked without sleeping.
 */
class RunClockTest {

    private AtomicLong now;
    private RunClock clock;

    @BeforeEach
    void setUp() {
        now = new AtomicLong(1_000_000_000L);   // start at one second
        clock = new RunClock(now::get);
    }

    private void advanceSeconds(long seconds) {
        now.addAndGet(seconds * 1_000_000_000L);
    }

    @Test
    @DisplayName("a fresh clock reads 0:00")
    void startsAtZero() {
        assertEquals(0, clock.elapsedSeconds());
        assertEquals("00:00", clock.formatted());
    }

    @Test
    @DisplayName("elapsed time follows the injected clock")
    void countsUp() {
        advanceSeconds(75);

        assertEquals(75, clock.elapsedSeconds());
        assertEquals("01:15", clock.formatted());
    }

    @Test
    @DisplayName("paused time is not counted")
    void pauseIsNotCounted() {
        advanceSeconds(10);
        clock.pause();

        advanceSeconds(30);          // paused: must not count

        clock.resume();
        advanceSeconds(5);

        assertEquals(15, clock.elapsedSeconds());
    }

    @Test
    @DisplayName("resuming twice does not double count")
    void resumeIsIdempotent() {
        clock.pause();
        advanceSeconds(5);
        clock.resume();
        clock.resume();
        advanceSeconds(1);

        assertEquals(1, clock.elapsedSeconds());
    }

    @Test
    @DisplayName("a frozen clock stops moving")
    void freezeStopsTheClock() {
        advanceSeconds(20);
        clock.freeze();

        advanceSeconds(100);

        assertEquals(20, clock.elapsedSeconds());
    }

    @Test
    @DisplayName("restarting puts the clock back to zero")
    void restartResets() {
        advanceSeconds(40);
        clock.freeze();

        clock.restart();

        assertEquals(0, clock.elapsedSeconds());
    }

    @Test
    @DisplayName("minutes roll over into the mm:ss format")
    void formatsMinutes() {
        assertEquals("00:09", RunClock.format(9));
        assertEquals("01:00", RunClock.format(60));
        assertEquals("12:34", RunClock.format(754));
    }
}
