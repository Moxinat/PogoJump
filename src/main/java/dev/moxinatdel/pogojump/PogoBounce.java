package dev.moxinatdel.pogojump;

/**
 * Pure, world-thread-owned bounce state for one ridden pogo. Times are monotonic nanos.
 *
 * Rules (DEL / Thankmas design):
 *  - From rest, a press starts bouncing at BASE_FORCE.
 *  - Once bouncing, the pogo keeps bouncing by itself: every landing has a short ground
 *    contact; if nothing is pressed, it launches again at the previous force * DECAY.
 *  - A press while in contact, or a press shortly before landing (buffer), is a timed
 *    bounce: force + BOOST_INCREMENT (combo). The timing windows shrink as the combo grows.
 *  - A press too early just expires; pressing again in time still boosts (0.2.5).
 *    Mashing (more than MAX_AIR_PRESSES presses in one hop) gets no boost that landing.
 *  - Holding crouch on landing, or decaying below MIN_AUTO_FORCE, stops the pogo (rest).
 */
final class PogoBounce {
    // ---- Tunables -------------------------------------------------------------------
    static final double BASE_FORCE = 16.0;        // first bounce from rest (Mox's tested value)
    static final double BOOST_INCREMENT = 7.0;    // added by the first timed bounce (0.2.8: was 4)
    static final double BOOST_RAMP = 2.0;         // 0.2.8: each further timed bounce in a row adds this much more
    static final double MAX_FORCE = Double.POSITIVE_INFINITY; // 0.3.14: no cap (was 64; 0.2.8: 40)
    static final double DECAY = 0.80;             // auto bounce = previous force * DECAY
    static final double MIN_AUTO_FORCE = 9.0;     // below this the pogo settles to rest
    static final double BASE_CONTACT_MS = 240.0;  // ground contact before an auto bounce (0.2.9: was 200)
    static final double CONTACT_MULTIPLIER = 0.88; // 0.2.9: was 0.85
    static final double MIN_CONTACT_MS = 130.0;   // 0.2.9: was 90
    /** 0.2.9: a jump this soon after touchdown is Space held through the landing (the game re-jumps
     * on the first grounded frame). It keeps you bouncing but never counts as a timed bounce. */
    static final double HELD_JUMP_MS = 40.0;
    static final double BASE_BUFFER_MS = 300.0;   // press this long before landing still counts (0.2.5: was 250)
    static final double BUFFER_MULTIPLIER = 0.90;
    static final double MIN_BUFFER_MS = 120.0;   // 0.2.5: was 90
    static final int MAX_AIR_PRESSES = 3;        // more presses than this in one hop = mashing, no boost
    private static final long TAKEOFF_TIMEOUT_NANOS = 750_000_000L;

    enum Kind { NONE, START, BOOST, AUTO, BRAKE, LAND, STOP }

    /** 0.3.0 Ctrl brake: each landing while crouching bounces at this fraction of the last force. */
    static final double BRAKE_DECAY = 0.5;
    /** 0.3.0 Ctrl brake: below this force the pogo stops (gives 2-4 shrinking bounces). */
    static final double BRAKE_MIN_FORCE = 4.0;
    /** 0.3.0 Ctrl brake: ground contact before each braking bounce. */
    static final double BRAKE_CONTACT_MS = 110.0;

    /** What happened this call. force > 0 only for launches. */
    record Result(Kind kind, double force, int combo) {
        static final Result NONE = new Result(Kind.NONE, 0, 0);
        boolean launch() { return force > 0; }
    }

    private enum State { REST, AIR, CONTACT }

    private State state = State.REST;
    private boolean groundKnown;
    private boolean grounded;
    private boolean awaitingTakeoff;   // launched, client has not left the ground yet
    private long launchedAt;
    private long landedAt;
    private double force;              // force of the last launch
    private int combo;                 // consecutive timed bounces
    private boolean buffered;
    private long bufferedAt;
    private int airPresses;            // presses since the last launch (mashing guard)
    private double hopHeight = Double.POSITIVE_INFINITY;   // 0.3.37: current drop (unset = full window)
    private double landHeight = Double.POSITIVE_INFINITY;  // 0.3.37: drop of the last landing

    /** 0.3.37: how far this hop has dropped from its top so far (caller sets it each tick). */
    void hopHeight(double h) { hopHeight = h; }
    double landHeight() { return Double.isInfinite(landHeight) ? -1 : landHeight; }
    double windowScale() { return windowScale(landHeight); }

    /** 0.3.37: the perfect-bounce window shrinks for small hops, so boosting low to the ground takes
     *  real timing: under 25 blocks 40% of the window, 25-50 60%, 50-100 80%, 100+ the full window.
     *  0.4.29: times the server's boost timing setting (/pogo boosttiming, 0-400%, normally 100%). */
    static double windowScale(double drop) {
        double s;
        if (drop < 25) s = 0.40;   // 0.3.38: was 25/50/75%, too tight
        else if (drop < 50) s = 0.60;
        else if (drop < 100) s = 0.80;
        else s = 1.0;
        return s * PogoSettings.boostScale();
    }

    double force() { return force; }
    int combo() { return combo; }
    boolean bouncing() { return state != State.REST; }
    long contactMillis() { return Math.round(contactMs()); }
    long bufferMillis() { return Math.round(bufferMs()); }

    private double contactMs() {
        return Math.max(MIN_CONTACT_MS, BASE_CONTACT_MS * Math.pow(CONTACT_MULTIPLIER, combo));
    }

    private double bufferMs() {
        return Math.max(MIN_BUFFER_MS, BASE_BUFFER_MS * Math.pow(BUFFER_MULTIPLIER, combo));
    }

    /** Seed the ground state from the server's own movement record when no packet reported it yet. */
    void seedGround(boolean onGround) {
        if (groundKnown) return;
        groundKnown = true;
        grounded = onGround;
    }

    boolean groundKnown() { return groundKnown; }

    /** Ground transition from the client's movement packet. */
    Result groundChanged(boolean onGround, long time, boolean canLaunch, boolean crouching) {
        expireBuffer(time);
        if (groundKnown && grounded == onGround) return Result.NONE;
        groundKnown = true;
        grounded = onGround;
        if (!onGround) {
            awaitingTakeoff = false;
            if (state == State.CONTACT) state = State.AIR;     // left the ground some other way
            return Result.NONE;
        }
        if (awaitingTakeoff) return Result.NONE;               // stale "on ground" right after launch
        if (state == State.REST) return Result.NONE;           // fell or stepped down while resting
        landedAt = time;
        landHeight = hopHeight;
        // 0.3.37: the press must be within the (height-scaled) buffer before touchdown.
        if (buffered && time - bufferedAt > Math.round(bufferMs() * windowScale(landHeight) * 1_000_000.0)) {
            buffered = false;
        }
        if (buffered && canLaunch && !crouching) {             // timed press just before landing
            buffered = false;
            return boost(time);
        }
        buffered = false;
        if (crouching && force * BRAKE_DECAY < BRAKE_MIN_FORCE) return stop();
        state = State.CONTACT;
        return new Result(Kind.LAND, 0, combo);
    }

    /** A fresh jump press (left click). */
    Result press(long time, boolean canLaunch, boolean crouching) {
        expireBuffer(time);
        if (!groundKnown || awaitingTakeoff) return Result.NONE;
        if (state == State.REST) {
            if (!grounded || !canLaunch || crouching) return Result.NONE;
            combo = 0;
            return launch(BASE_FORCE, time, Kind.START);
        }
        if (state == State.CONTACT) {
            if (!canLaunch || crouching) return Result.NONE;
            if (time - landedAt < Math.round(HELD_JUMP_MS * 1_000_000.0)) return held(time);
            // 0.3.37: only the first part of the contact counts as perfect (height-scaled); a later
            // press still bounces you right away, just without the boost.
            double windowMs = HELD_JUMP_MS + (contactMs() - HELD_JUMP_MS) * windowScale(landHeight);
            if (time - landedAt > Math.round(windowMs * 1_000_000.0)) return held(time);
            return boost(time);
        }
        // In the air: remember the first press; it boosts if we land within the buffer.
        airPresses++;
        buffered = true;      // 0.3.37: the latest press counts (the window can be small now)
        bufferedAt = time;
        return Result.NONE;
    }

    /** Called every world tick: performs the automatic bounce when contact time runs out. */
    Result tick(long time, boolean canLaunch, boolean crouching) {
        expireBuffer(time);
        if (awaitingTakeoff && time - launchedAt >= TAKEOFF_TIMEOUT_NANOS) {
            // The velocity never took effect (blocked, teleported, ...): settle instead of locking up.
            awaitingTakeoff = false;
            return grounded ? stop() : Result.NONE;
        }
        if (state != State.CONTACT) return Result.NONE;
        if (crouching) {
            // 0.3.0: Ctrl brakes with a few quick shrinking bounces instead of a dead stop.
            if (time - landedAt < Math.round(BRAKE_CONTACT_MS * 1_000_000.0)) return Result.NONE;
            double braked = force * BRAKE_DECAY;
            if (braked < BRAKE_MIN_FORCE || !canLaunch) return stop();
            combo = 0;
            return launch(braked, time, Kind.BRAKE);
        }
        if (time - landedAt < Math.round(contactMs() * 1_000_000.0)) return Result.NONE;
        double next = force * DECAY;
        if (next < MIN_AUTO_FORCE || !canLaunch) return stop();
        combo = 0;
        return launch(next, time, Kind.AUTO);
    }

    /** The world rejected the takeoff (ceiling / wall). */
    Result rejectLaunch() {
        awaitingTakeoff = false;
        return stop();
    }

    private void expireBuffer(long time) {
        // 0.4.29: a longer boost timing setting keeps an early press around longer too.
        if (buffered && time - bufferedAt > Math.round(bufferMs() * Math.max(1.0, PogoSettings.boostScale()) * 1_000_000.0)) {
            buffered = false;       // too early: forget it; a later press can still be timed
        }
    }

    /** Space held through the landing: bounce on right away, like an automatic bounce, no boost. */
    private Result held(long time) {
        combo = 0;
        double next = force * DECAY;
        if (next < MIN_AUTO_FORCE) return stop();
        return launch(next, time, Kind.AUTO);
    }

    private Result boost(long time) {
        if (airPresses > MAX_AIR_PRESSES) {   // mashing this hop: no boost, keep bouncing normally
            combo = 0;
            return launch(Math.max(MIN_AUTO_FORCE, force * DECAY), time, Kind.AUTO);
        }
        combo++;
        double base = Math.max(force, BASE_FORCE);
        return launch(Math.min(MAX_FORCE, base + boostIncrement(combo)), time, Kind.BOOST);
    }

    /** 0.2.8: the increment grows with the combo (7, 9, 11, 13 ...), so chained perfect bounces climb fast. */
    static double boostIncrement(int combo) {
        return BOOST_INCREMENT + BOOST_RAMP * Math.max(0, combo - 1);
    }

    private Result launch(double f, long time, Kind kind) {
        force = f;
        state = State.AIR;
        awaitingTakeoff = true;
        launchedAt = time;
        buffered = false;
        airPresses = 0;
        return new Result(kind, f, combo);
    }

    private Result stop() {
        state = State.REST;
        force = 0;
        combo = 0;
        buffered = false;
        airPresses = 0;
        return new Result(Kind.STOP, 0, 0);
    }
}
