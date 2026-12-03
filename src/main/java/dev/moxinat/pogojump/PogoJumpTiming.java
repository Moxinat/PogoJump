package dev.moxinat.pogojump;

/** Pure, world-thread-owned timing state for one occupied pogo entity. Times are monotonic nanos. */
final class PogoJumpTiming {
    static final double BASE_FORCE = 16.0;
    static final double FORCE_INCREMENT = 4.0;
    static final double BASE_WINDOW_MS = 125.0;
    static final double WINDOW_MULTIPLIER = 0.70;
    static final double MIN_WINDOW_MS = 15.0;
    static final double BASE_BUFFER_MS = 400.0;
    static final double MIN_BUFFER_MS = 120.0;
    static final double BUFFER_MULTIPLIER = 0.95;
    // Recovery only: don't allow a failed velocity instruction to lock the pogo forever.
    private static final long TAKEOFF_TIMEOUT_NANOS = 750_000_000L;

    private double nextForce = BASE_FORCE;
    private double windowMs = BASE_WINDOW_MS;
    private boolean groundKnown;
    private boolean grounded;
    private boolean awaitingTakeoff;
    private boolean penaltyTakeoff;
    private boolean crouching;
    private boolean stopRequested;
    private boolean windowOpen;
    private long landedAt;
    private long launchedAt;
    private double bufferMs = BASE_BUFFER_MS;
    private boolean buffered;
    private long bufferedAt;

    /** Rest only after the ground timing window has closed and no takeoff is pending. */
    boolean isResting() { return groundKnown && grounded && !awaitingTakeoff && !windowOpen; }

    /** Stop the series immediately, but allow an already launched jump to finish.
     * Releasing crouch does not restart the series; only a new jump press does. */
    void crouchChanged(boolean crouching) {
        this.crouching = crouching;
        if (crouching) {
            stopRequested = true;
            windowOpen = false;
            resetSeries();
        }
    }

    boolean isAirborne() { return groundKnown && !grounded; }
    boolean isAwaitingTakeoff() { return awaitingTakeoff; }
    boolean isCrouching() { return crouching; }

    double nextForce() { return nextForce; }
    long windowMillis() { return Math.round(windowMs); }
    long bufferMillis() { return Math.round(bufferMs); }

    /** Returns the buffered launch force, if a landing consumes a valid press. */
    double groundChanged(boolean onGround, long time, boolean canLaunch) {
        expire(time);
        if (groundKnown && grounded == onGround) return 0;
        groundKnown = true;
        grounded = onGround;
        if (!onGround) {
            awaitingTakeoff = false;
            penaltyTakeoff = false;
            windowOpen = false;
        } else if (!awaitingTakeoff) {
            landedAt = time;
            windowOpen = !stopRequested && !crouching;
            if (buffered && windowOpen) {
                buffered = false;
                if (canLaunch) return launch(time);
            }
        }
        return 0;
    }

    /** Expire air buffers and recover failed takeoffs. Ground deadlines are handled by timeoutBounce. */
    boolean expire(long time) {
        if (buffered && time - bufferedAt > Math.round(bufferMs * 1_000_000.0)) {
            buffered = false;
            nextForce *= 0.5;
            return true;
        }
        if (awaitingTakeoff && time - launchedAt >= TAKEOFF_TIMEOUT_NANOS) {
            awaitingTakeoff = false;
            penaltyTakeoff = false;
            windowOpen = false;
            return resetSeries();
        }
        return false;
    }

    /** A missed ground window spends 80% of the currently scheduled jump force.
     * Carry the reduced force into the next landing, so missed bounces decay to rest.
     * The deadline is consumed exactly once, even when no launch is possible. */
    double timeoutBounce(long time, boolean canLaunch) {
        if (crouching || stopRequested || !grounded || awaitingTakeoff || !windowOpen
            || time - landedAt < Math.round(windowMs * 1_000_000.0)) return 0;
        windowOpen = false;
        double force = nextForce * 0.8;
        if (!canLaunch || force <= BASE_FORCE * 0.5) {
            resetSeries();
            return 0;
        }
        nextForce = force;
        windowMs = Math.max(MIN_WINDOW_MS, windowMs * 0.5);
        bufferMs = BASE_BUFFER_MS;
        buffered = false;
        awaitingTakeoff = true;
        penaltyTakeoff = true;
        launchedAt = time;
        return force;
    }

    /** A fresh press returns the velocity to apply, or zero when no jump is permitted. */
    double press(long time, boolean canLaunch) {
        expire(time);
        if (!groundKnown || crouching) return 0;
        if (awaitingTakeoff) {
            // Stale onGround after launch must never permit a second launch.
            if (!penaltyTakeoff) resetSeries();
            return 0;
        }
        if (!grounded) {
            stopRequested = false;
            // Keep the first press only; repeated inputs cannot extend its deadline.
            if (!buffered) {
                buffered = true;
                bufferedAt = time;
            }
            return 0;
        }
        if (!canLaunch) return 0;
        stopRequested = false;
        return launch(time);
    }

    /** A swept collision rejected the requested takeoff. No combo is earned. */
    void rejectLaunch() {
        awaitingTakeoff = false;
        penaltyTakeoff = false;
        windowOpen = false;
        resetSeries();
    }

    private double launch(long time) {
        double force = nextForce;
        nextForce = force + FORCE_INCREMENT;
        windowMs = Math.max(MIN_WINDOW_MS, windowMs * WINDOW_MULTIPLIER);
        bufferMs = Math.max(MIN_BUFFER_MS, bufferMs * BUFFER_MULTIPLIER);
        buffered = false;
        windowOpen = false;
        awaitingTakeoff = true;
        penaltyTakeoff = false;
        launchedAt = time;
        return force;
    }

    private boolean resetSeries() {
        boolean changed = nextForce != BASE_FORCE;
        nextForce = BASE_FORCE;
        windowMs = BASE_WINDOW_MS;
        bufferMs = BASE_BUFFER_MS;
        buffered = false;
        return changed;
    }
}
