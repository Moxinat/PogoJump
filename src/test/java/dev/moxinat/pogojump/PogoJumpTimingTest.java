package dev.moxinat.pogojump;

import org.junit.jupiter.api.Test;

/** Regression checks executed by JUnit. */
public final class PogoJumpTimingTest {
    private static long ms(long t) { return t * 1_000_000L; }
    private static void eq(double expected, double actual) {
        if (Math.abs(expected - actual) > 1e-8) throw new AssertionError("Expected " + expected + ", got " + actual);
    }
    @Test
    void regressionChecks() {
        PogoJumpTiming a = new PogoJumpTiming(), b = new PogoJumpTiming();
        eq(0, a.press(ms(1), true));
        a.groundChanged(true, ms(10), true);
        b.groundChanged(true, ms(10), true);
        eq(16, a.press(ms(20), true));
        eq(20, a.nextForce());
        eq(88, a.windowMillis());
        eq(380, a.bufferMillis());
        eq(16, b.nextForce());
        a.groundChanged(false, ms(30), true);
        a.groundChanged(true, ms(1000), true);
        eq(20, a.press(ms(1080), true));
        eq(24, a.nextForce());
        eq(61, a.windowMillis());
        a.groundChanged(false, ms(1090), true);
        eq(0, a.press(ms(1100), false));
        a.expire(ms(1462)); // too early: buffer expired, halve scheduled force
        eq(12, a.nextForce());
        a.groundChanged(true, ms(2200), true);
        eq(12, a.press(ms(2200), true));
        eq(16, a.nextForce());
        eq(0, a.press(ms(2201), true)); // stale press resets timing, not just force
        eq(125, a.windowMillis());
        a.groundChanged(false, ms(2210), true);
        a.groundChanged(true, ms(3000), true);
        eq(12.8, a.timeoutBounce(ms(3200), true));
        eq(12.8, a.nextForce());
        eq(63, a.windowMillis());
        a.groundChanged(false, ms(3201), true);
        a.groundChanged(true, ms(4000), true);
        eq(10.24, a.timeoutBounce(ms(4100), true));
        eq(31, a.windowMillis());
        a.groundChanged(false, ms(4101), true);
        a.groundChanged(true, ms(5000), true);
        eq(8.192, a.timeoutBounce(ms(5020), true));
        a.groundChanged(false, ms(5021), true);
        a.groundChanged(true, ms(6000), true);
        eq(0, a.timeoutBounce(ms(6020), true)); // below half base force
        eq(16, a.nextForce());
        eq(125, a.windowMillis());
        eq(16, a.press(ms(6021), true));
        a.expire(ms(6771));
        eq(16, a.nextForce());

        PogoJumpTiming c = new PogoJumpTiming();
        long t = 0;
        c.groundChanged(true, ms(t), true);
        for (int i = 0; i < 30; i++) {
            eq(16 + 4 * i, c.press(ms(t + 1), true));
            c.groundChanged(false, ms(t + 2), true);
            t += 1000;
            c.groundChanged(true, ms(t), true);
        }
        eq(15, c.windowMillis());
        eq(120, c.bufferMillis());
        eq(136, c.nextForce());

        PogoJumpTiming d = new PogoJumpTiming();
        d.groundChanged(true, ms(0), true);
        eq(16, d.press(ms(1), true));
        d.groundChanged(false, ms(2), false);
        eq(0, d.press(ms(620), false));
        eq(20, d.groundChanged(true, ms(1000), true)); // exact buffer boundary
        eq(24, d.nextForce());
        d.groundChanged(false, ms(1001), false);
        eq(0, d.press(ms(1800), false));
        eq(0, d.press(ms(1860), false)); // cannot extend first press's buffer
        eq(0, d.groundChanged(true, ms(2162), true));
        eq(12, d.nextForce());
        d.crouchChanged(true);
        eq(16, d.nextForce());
        eq(0, d.timeoutBounce(ms(3000), true));
        eq(0, d.press(ms(3001), true));
        d.crouchChanged(false);
        eq(16, d.press(ms(3002), true));
        d.groundChanged(false, ms(3003), false);
        d.press(ms(3500), false);
        eq(0, d.groundChanged(true, ms(3550), false));
        eq(20, d.nextForce());
        eq(20, d.press(ms(3551), true));

        PogoJumpTiming e = new PogoJumpTiming();
        e.groundChanged(false, ms(10), false);
        e.press(ms(20), false);
        eq(16, e.groundChanged(true, ms(420), true));
        eq(0, e.groundChanged(true, ms(421), true));
        eq(16, b.nextForce());
        PogoJumpTiming blocked = new PogoJumpTiming();
        blocked.groundChanged(true, ms(10), true);
        eq(16, blocked.press(ms(11), true));
        blocked.rejectLaunch();
        eq(16, blocked.nextForce());
        eq(16, blocked.press(ms(12), true));
    }
}
