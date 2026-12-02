package dev.moxinat.pogojump;

/** Dependency-free regression checks; run with javac and java. */
public final class PogoJumpTimingTest {
    private static long ms(long t) { return t * 1_000_000L; }
    private static void eq(double expected, double actual) {
        if (expected != actual) throw new AssertionError("Expected " + expected + ", got " + actual);
    }
    public static void main(String[] args) {
        PogoJumpTiming a = new PogoJumpTiming();
        PogoJumpTiming b = new PogoJumpTiming();
        eq(0, a.press(ms(1), true)); // no ground sample yet
        a.groundChanged(true, ms(10));
        b.groundChanged(true, ms(10));
        eq(8, a.press(ms(20), true));
        eq(10, a.nextForce());
        eq(383, a.windowMillis());
        eq(8, b.nextForce()); // separate pogo
        a.groundChanged(false, ms(30));
        a.groundChanged(true, ms(1000));
        eq(10, a.press(ms(1382), true));
        eq(12, a.nextForce());
        eq(325, a.windowMillis());
        a.groundChanged(false, ms(1390));
        eq(0, a.press(ms(1400), false)); // early input resets without a jump
        eq(8, a.nextForce());
        eq(450, a.windowMillis());
        a.groundChanged(true, ms(2200));
        eq(8, a.press(ms(2200), true));
        eq(0, a.press(ms(2201), true)); // stale ground packet cannot double-launch
        eq(8, a.nextForce());
        a.groundChanged(false, ms(2210));
        a.groundChanged(true, ms(3000));
        eq(8, a.press(ms(3001), true));
        a.groundChanged(false, ms(3010));
        a.groundChanged(true, ms(4000));
        a.expire(ms(4383));
        eq(8, a.nextForce());
        eq(8, a.press(ms(4400), true)); // late input starts a new series
        a.expire(ms(5150)); // failed takeoff recovers
        eq(8, a.nextForce());
        eq(8, a.press(ms(5151), true));
        PogoJumpTiming c = new PogoJumpTiming();
        long t = 0;
        c.groundChanged(true, ms(t));
        for (int i = 0; i < 30; i++) {
            eq(8 + 2 * i, c.press(ms(t + 1), true));
            c.groundChanged(false, ms(t + 2));
            t += 1000;
            c.groundChanged(true, ms(t));
        }
        eq(120, c.windowMillis());
        eq(68, c.nextForce());
        eq(8, b.nextForce());
        System.out.println("PogoJumpTiming regression checks passed.");
    }
}
