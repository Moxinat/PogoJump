package dev.moxinat.pogojump;

/** Pure, world-thread-owned timing state for one occupied pogo entity. Times are monotonic nanos. */
final class PogoJumpTiming {
    static final double BASE_FORCE = 16.0;
    static final double FORCE_INCREMENT = 4.0;
    static final double BASE_WINDOW_MS = 250.0;
    static final double WINDOW_MULTIPLIER = 0.70;
    static final double MIN_WINDOW_MS = 30.0;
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
    private boolean windowOpen;
    private long landedAt;
    private long launchedAt;
    private double bufferMs = BASE_BUFFER_MS;
    private boolean buffered;
    private long bufferedAt;

    /** Rest only after the ground timing window has closed and no takeoff is pending. */
    boolean isResting() { return groundKnown && grounded && !awaitingTakeoff && !windowOpen; }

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
            windowOpen = false;
        } else if (!awaitingTakeoff) {
            landedAt = time;
            windowOpen = true;
            if (buffered) {
                buffered = false;
                if (canLaunch) return launch(time);
            }
        }
        return 0;
    }

    /** Expire the earned bonus, not the ability to perform a normal jump. */
    boolean expire(long time) {
        if (buffered && time - bufferedAt > Math.round(bufferMs * 1_000_000.0)) {
            buffered = false;
            return resetSeries();
        }
        if (awaitingTakeoff && time - launchedAt >= TAKEOFF_TIMEOUT_NANOS) {
            awaitingTakeoff = false;
            windowOpen = false;
            return resetSeries();
        }
        if (windowOpen && time - landedAt >= Math.round(windowMs * 1_000_000.0)) {
            windowOpen = false;
            return resetSeries();
        }
        return false;
    }

    /** A fresh press returns the velocity to apply, or zero when no jump is permitted. */
    double press(long time, boolean canLaunch) {
        expire(time);
        if (!groundKnown) return 0;
        if (awaitingTakeoff) {
            // Stale onGround after launch must never permit a second launch.
            resetSeries();
            return 0;
        }
        if (!grounded) {
            // Keep the first press only; repeated inputs cannot extend its deadline.
            if (!buffered) {
                buffered = true;
                bufferedAt = time;
            }
            return 0;
        }
        if (!canLaunch) return 0;
        return launch(time);
    }

    /** A swept collision rejected the requested takeoff. No combo is earned. */
    void rejectLaunch() {
        awaitingTakeoff = false;
        windowOpen = false;
        resetSeries();
    }

    private double launch(long time) {
        double force = nextForce;
        nextForce += FORCE_INCREMENT;
        windowMs = Math.max(MIN_WINDOW_MS, windowMs * WINDOW_MULTIPLIER);
        bufferMs = Math.max(MIN_BUFFER_MS, bufferMs * BUFFER_MULTIPLIER);
        buffered = false;
        windowOpen = false;
        awaitingTakeoff = true;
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
