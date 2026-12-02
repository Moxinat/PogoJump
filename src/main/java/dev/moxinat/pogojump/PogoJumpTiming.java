package dev.moxinat.pogojump;

/** Pure, world-thread-owned timing state for one occupied pogo entity. Times are monotonic nanos. */
final class PogoJumpTiming {
    static final double BASE_FORCE = 8.0;
    static final double FORCE_INCREMENT = 2.0;
    static final double BASE_WINDOW_MS = 450.0;
    static final double WINDOW_MULTIPLIER = 0.85;
    static final double MIN_WINDOW_MS = 120.0;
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

    double nextForce() { return nextForce; }
    long windowMillis() { return Math.round(windowMs); }

    void groundChanged(boolean onGround, long time) {
        if (groundKnown && grounded == onGround) return;
        groundKnown = true;
        grounded = onGround;
        if (!onGround) {
            awaitingTakeoff = false;
            windowOpen = false;
        } else if (!awaitingTakeoff) {
            landedAt = time;
            windowOpen = true;
        }
    }

    /** Expire the earned bonus, not the ability to perform a normal jump. */
    boolean expire(long time) {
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
        if (!grounded || awaitingTakeoff) {
            resetSeries();
            return 0;
        }
        // Ground-at-press and latest ground state must both permit a launch.
        if (!canLaunch) return 0;
        double force = nextForce;
        nextForce += FORCE_INCREMENT;
        windowMs = Math.max(MIN_WINDOW_MS, windowMs * WINDOW_MULTIPLIER);
        windowOpen = false;
        awaitingTakeoff = true;
        launchedAt = time;
        return force;
    }

    private boolean resetSeries() {
        boolean changed = nextForce != BASE_FORCE;
        nextForce = BASE_FORCE;
        windowMs = BASE_WINDOW_MS;
        return changed;
    }
}
