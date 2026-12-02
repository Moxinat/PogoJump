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
        a.groundChanged(true, ms(10), true);
        b.groundChanged(true, ms(10), true);
        eq(8, a.press(ms(20), true));
        eq(10, a.nextForce());
        eq(383, a.windowMillis());
        eq(8, b.nextForce()); // separate pogo
        a.groundChanged(false, ms(30), true);
        a.groundChanged(true, ms(1000), true);
        eq(10, a.press(ms(1382), true));
        eq(12, a.nextForce());
        eq(325, a.windowMillis());
        a.groundChanged(false, ms(1390), true);
        eq(0, a.press(ms(1400), false)); // early input is temporarily buffered
        eq(12, a.nextForce());
        a.expire(ms(1545)); // 144.5 ms buffer elapsed without landing
        eq(8, a.nextForce());
        eq(450, a.windowMillis());
        a.groundChanged(true, ms(2200), true);
        eq(8, a.press(ms(2200), true));
        eq(0, a.press(ms(2201), true)); // stale ground packet cannot double-launch
        eq(8, a.nextForce());
        a.groundChanged(false, ms(2210), true);
        a.groundChanged(true, ms(3000), true);
        eq(8, a.press(ms(3001), true));
        a.groundChanged(false, ms(3010), true);
        a.groundChanged(true, ms(4000), true);
        a.expire(ms(4383));
        eq(8, a.nextForce());
        eq(8, a.press(ms(4400), true)); // late input starts a new series
        a.expire(ms(5150)); // failed takeoff recovers
        eq(8, a.nextForce());
        eq(8, a.press(ms(5151), true));
        PogoJumpTiming c = new PogoJumpTiming();
        long t = 0;
        c.groundChanged(true, ms(t), true);
        for (int i = 0; i < 30; i++) {
            eq(8 + 2 * i, c.press(ms(t + 1), true));
            c.groundChanged(false, ms(t + 2), true);
            t += 1000;
            c.groundChanged(true, ms(t), true);
        }
        eq(120, c.windowMillis());
        eq(60, c.bufferMillis());
        eq(68, c.nextForce());
        PogoJumpTiming d = new PogoJumpTiming();
        d.groundChanged(true, ms(0), true);
        eq(8, d.press(ms(1), true));
        eq(170, d.bufferMillis());
        d.groundChanged(false, ms(2), false);
        eq(0, d.press(ms(830), false));
        eq(10, d.groundChanged(true, ms(1000), true)); // exact buffer boundary
        eq(12, d.nextForce());
        eq(145, d.bufferMillis());
        d.groundChanged(false, ms(1001), false);
        eq(0, d.press(ms(1800), false));
        eq(0, d.press(ms(1860), false)); // cannot extend first press's buffer
        eq(0, d.groundChanged(true, ms(1950), true));
        eq(8, d.nextForce());
        eq(200, d.bufferMillis());
        eq(8, d.press(ms(1951), true));
        d.groundChanged(false, ms(1952), false);
        d.press(ms(2900), false);
        eq(0, d.groundChanged(true, ms(2950), false)); // no velocity/controller available
        eq(10, d.nextForce());
        eq(10, d.press(ms(2951), true)); // normal grounded press still works
        PogoJumpTiming e = new PogoJumpTiming();
        e.groundChanged(false, ms(10), false);
        e.press(ms(20), false);
        eq(8, e.groundChanged(true, ms(220), true)); // base jump can be buffered too
        eq(0, e.groundChanged(true, ms(221), true)); // one launch only
        eq(8, b.nextForce());
        System.out.println("PogoJumpTiming regression checks passed.");
    }
}
