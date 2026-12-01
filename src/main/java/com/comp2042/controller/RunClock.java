package com.comp2042.controller;

import java.util.function.LongSupplier;

/**
 * The run clock: elapsed time of one run, with pauses taken out.
 *
 * <p>Kept out of {@link GameController} for two reasons. It is the only place
 * that has to reason about paused time, and it can be driven by an injected
 * nanosecond source, so the arithmetic is testable without waiting for real
 * seconds to pass.</p>
 */
public class RunClock {

    private final LongSupplier nanos;

    private long startNanos;
    private long pausedNanos;
    private long pausedAtNanos;
    private long frozenSeconds = -1;

    /** A clock on the real system timer. */
    public RunClock() {
        this(System::nanoTime);
    }

    /**
     * @param nanos source of nanosecond timestamps, injected for tests
     */
    public RunClock(LongSupplier nanos) {
        this.nanos = nanos;
        this.startNanos = nanos.getAsLong();
    }

    /** Starts a fresh run at 0:00. */
    public void restart() {
        startNanos = nanos.getAsLong();
        pausedNanos = 0;
        pausedAtNanos = 0;
        frozenSeconds = -1;
    }

    /** Stops counting; the paused interval is not part of the run. */
    public void pause() {
        if (pausedAtNanos == 0) {
            pausedAtNanos = nanos.getAsLong();
        }
    }

    /** Continues counting from where it was paused. */
    public void resume() {
        if (pausedAtNanos != 0) {
            pausedNanos += nanos.getAsLong() - pausedAtNanos;
            pausedAtNanos = 0;
        }
    }

    /**
     * Freezes the value for good, at the moment the run was decided.
     */
    public void freeze() {
        if (frozenSeconds < 0) {
            frozenSeconds = elapsedSeconds();
        }
    }

    /**
     * @return seconds spent in the run so far, not counting paused time; after
     *         {@link #freeze()} it returns that frozen value
     */
    public long elapsedSeconds() {
        if (frozenSeconds >= 0) {
            return frozenSeconds;
        }
        long now = nanos.getAsLong();
        long running = now - startNanos - pausedNanos;
        if (pausedAtNanos != 0) {
            running -= now - pausedAtNanos;
        }
        return Math.max(0, running / 1_000_000_000L);
    }

    /**
     * @return the elapsed time formatted as {@code mm:ss}
     */
    public String formatted() {
        return format(elapsedSeconds());
    }

    /**
     * @param seconds elapsed seconds
     * @return the time as {@code mm:ss}
     */
    public static String format(long seconds) {
        return String.format("%02d:%02d", seconds / 60, seconds % 60);
    }
}
