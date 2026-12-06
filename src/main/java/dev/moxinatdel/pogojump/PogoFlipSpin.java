package dev.moxinatdel.pogojump;

/**
 * BMX-style flip spin for pitch (W/S) while high in the air. Pure, one per rider.
 *
 * 0.3.0: the spin speed follows the flip itself, not how long the key is held.
 *  - Near upright the pogo turns slowly (SLOW_SPIN), so W/S work as a normal tilt.
 *  - Keep holding: it speeds up toward upside-down (PEAK_SPIN at 180 degrees), then slows
 *    down again on the way back round, so every flip ends slow and upright and is easy to land.
 *    Keep holding for another flip: slow start, fast middle, slow finish again.
 *  - Letting go mid-flip keeps some momentum, which fades quickly; a slow tilt stops at once.
 *  - Pressing the other key brakes a spin hard, then turns the other way.
 *  - Outside flip height (or on the ground) the spin is cleared; the normal tilt rules apply.
 *
 * Angles are radians. A positive forward input (W) lowers pitch, same as PogoTiltControl.
 */
final class PogoFlipSpin {
    /** 0.3.25 flip styles (per player, /pogoflipstyle):
     *  0 SMOOTH   - default: the 0.3.0 speed curve toned down (peak 400 instead of 800 degrees/s).
     *  1 MANUAL   - steady speed only while a key is held, stops when you let go; landing assist.
     *  2 MOMENTUM - holding builds spin, letting go keeps spinning, opposite key slows; landing assist.
     *  3 CLASSIC  - the 0.3.24 curve (fast, peak 800 degrees/s). */
    static final int SMOOTH = 0, MANUAL = 1, MOMENTUM = 2, CLASSIC = 3;
    static final String[] STYLE_NAMES = { "Smooth (default)", "Manual", "Momentum", "Classic (fast)" };

    /** Speed near upright (normal ground tilt is 110 degrees/s). */
    static final double SLOW_SPIN = Math.toRadians(90.0);
    /** Speed when upside down, the middle of a flip (CLASSIC). */
    static final double PEAK_SPIN = Math.toRadians(800.0);
    /** 0.3.25 SMOOTH: same shape, half the top speed, so you drive the flip instead of being whipped round. */
    static final double SMOOTH_PEAK_SPIN = Math.toRadians(400.0);
    /** 0.3.25 MANUAL: steady spin speed while held. */
    static final double MANUAL_SPIN = Math.toRadians(300.0);
    /** 0.3.25 MOMENTUM: spin-up per second while held, top speed, drag after letting go. */
    static final double MOMENTUM_ACCEL = Math.toRadians(900.0);
    static final double MOMENTUM_MAX = Math.toRadians(720.0);
    static final double MOMENTUM_DRAG = 0.6;
    /** 0.3.25 landing assist (MANUAL / MOMENTUM): let go a little past a landable lean (40-75
     *  degrees) and it eases you back to 40, the edge of landable. Normal leans are left alone. */
    static final double ASSIST_FROM = Math.toRadians(40.0);
    static final double ASSIST_TO = Math.toRadians(75.0);
    static final double ASSIST_SPEED = Math.toRadians(180.0);
    static final double ASSIST_MAX_RATE = Math.toRadians(200.0);
    /** Shape of the speed curve: higher = stays slow longer near upright. */
    static final double CURVE = 1.2;
    /** Braking when the opposite key is pressed. */
    static final double SPIN_BRAKE = Math.toRadians(2400.0);
    /** Momentum loss per second after letting go (fraction of speed). */
    static final double SPIN_DAMP = 2.5;
    /** A released spin slower than this stops instead of drifting. */
    static final double MOMENTUM_MIN = Math.toRadians(150.0);
    /** 0.3.31 SMOOTH: keep holding and the loops speed up. Over HOLD_RAMP_SECONDS of holding the
     *  key, the slowest point of the loop (upright) rises to HELD_SLOW_SPIN and the top speed to
     *  HELD_PEAK_SPIN. So: slow in, spin, slow out, then the next loop spins faster, and so on. */
    static final double HOLD_RAMP_SECONDS = 1.5;
    static final double HELD_SLOW_SPIN = Math.toRadians(260.0);
    static final double HELD_PEAK_SPIN = Math.toRadians(720.0);
    /** Kept for callers. */
    static final double MAX_SPIN = PEAK_SPIN;

    private double rate;      // signed rate, rad/s (negative = the direction the + key asks for)
    private double heldFor;   // 0.3.31: seconds the same key has been held without a break
    private int heldDir;

    double rate() { return rate; }
    boolean spinning() { return rate != 0; }

    void reset() { rate = 0; heldFor = 0; heldDir = 0; }

    /** Spin speed at this angle: slow near upright, fastest upside down. */
    static double profile(double pitch) {
        return profile(pitch, PEAK_SPIN);
    }

    static double profile(double pitch, double peak) {
        double d = Math.abs(wrap(pitch));                 // 0 upright .. PI upside down
        double s = Math.pow(Math.sin(d / 2.0), 2.0);      // 0 .. 1
        return SLOW_SPIN + (peak - SLOW_SPIN) * Math.pow(s, CURVE);
    }

    /** 0.3.31 SMOOTH: the 0.3.25 curve, sped up the longer the key has been held. */
    static double heldProfile(double angle, double held) {
        double k = Math.min(1.0, Math.max(0.0, held / HOLD_RAMP_SECONDS));
        k = k * k * (3 - 2 * k);   // smooth start and finish of the speed-up
        double slow = SLOW_SPIN + (HELD_SLOW_SPIN - SLOW_SPIN) * k;
        double peak = SMOOTH_PEAK_SPIN + (HELD_PEAK_SPIN - SMOOTH_PEAK_SPIN) * k;
        double d = Math.abs(wrap(angle));
        double s = Math.pow(Math.sin(d / 2.0), 2.0);
        return slow + (peak - slow) * Math.pow(s, CURVE);
    }

    /** 0.3.24 behaviour (CLASSIC). */
    double step(double pitch, int forward, double dt) {
        return step(pitch, forward, dt, CLASSIC);
    }

    /**
     * @param angle   current pitch (or roll, for side flips)
     * @param input   +1 / -1 key held, 0 neither (+1 asks for a negative rate)
     * @param dt      seconds
     * @param style   SMOOTH / MANUAL / MOMENTUM / CLASSIC
     * @return new angle
     */
    double step(double angle, int input, double dt, int style) {
        if (!(dt > 0) || !Double.isFinite(dt)) return angle;
        dt = Math.min(dt, 0.1);
        double wanted = -input;
        if (input != 0 && input == heldDir) heldFor += dt;
        else heldFor = 0;
        heldDir = input;
        switch (style) {
            case MANUAL -> {
                rate = input != 0 ? wanted * MANUAL_SPIN : 0;
                if (input == 0) return assist(angle, dt);
            }
            case MOMENTUM -> {
                if (input != 0) {
                    rate += wanted * MOMENTUM_ACCEL * dt;
                    rate = Math.max(-MOMENTUM_MAX, Math.min(MOMENTUM_MAX, rate));
                } else {
                    rate *= Math.exp(-MOMENTUM_DRAG * dt);
                    if (Math.abs(rate) < ASSIST_MAX_RATE) {
                        double d = Math.abs(wrap(angle));
                        if (d > ASSIST_FROM && d < ASSIST_TO) { rate = 0; return assist(angle, dt); }
                        if (d <= ASSIST_FROM && Math.abs(rate) < Math.toRadians(60.0)) rate = 0;
                    }
                }
            }
            default -> {
                double peak = style == SMOOTH ? SMOOTH_PEAK_SPIN : PEAK_SPIN;
                if (input != 0) {
                    if (rate != 0 && Math.signum(rate) != wanted && Math.abs(rate) > SLOW_SPIN) {
                        // Opposite key during a fast spin: brake first.
                        double braked = Math.abs(rate) - SPIN_BRAKE * dt;
                        rate = braked > SLOW_SPIN ? Math.signum(rate) * braked : wanted * SLOW_SPIN;
                    } else {
                        rate = wanted * (style == SMOOTH ? heldProfile(angle, heldFor) : profile(angle, peak));
                    }
                } else if (Math.abs(rate) < MOMENTUM_MIN) {
                    rate = 0;
                } else {
                    rate *= Math.exp(-SPIN_DAMP * dt);
                    if (Math.abs(rate) < MOMENTUM_MIN) rate = 0;
                }
            }
        }
        return wrap(angle + rate * dt);
    }

    /** Ease a just-missed landing (40-75 degrees off upright) back to 40 degrees. */
    private static double assist(double angle, double dt) {
        double a = wrap(angle);
        double d = Math.abs(a);
        if (d <= ASSIST_FROM || d >= ASSIST_TO) return a;
        double next = Math.max(ASSIST_FROM, d - ASSIST_SPEED * dt);
        return Math.signum(a) * next;
    }

    private static double wrap(double angle) {
        return Math.atan2(Math.sin(angle), Math.cos(angle));
    }
}
