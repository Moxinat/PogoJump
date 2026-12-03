package dev.moxinat.pogojump;

import org.junit.jupiter.api.Test;

/** Regression checks executed by JUnit. */
public final class PogoJumpTimingTest {
    private static long ms(long t) { return t * 1_000_000L; }
    private static void eq(double expected, double actual) {
        if (expected != actual) throw new AssertionError("Expected " + expected + ", got " + actual);
    }
    @Test
    void regressionChecks() {
        PogoJumpTiming a = new PogoJumpTiming();
        PogoJumpTiming b = new PogoJumpTiming();
        eq(0, a.press(ms(1), true)); // no ground sample yet
        a.groundChanged(true, ms(10), true);
        b.groundChanged(true, ms(10), true);
        eq(16, a.press(ms(20), true));
        eq(20, a.nextForce());
        eq(175, a.windowMillis());
        eq(380, a.bufferMillis());
        eq(16, b.nextForce()); // separate pogo
        a.groundChanged(false, ms(30), true);
        a.groundChanged(true, ms(1000), true);
        eq(20, a.press(ms(1174), true));
        eq(24, a.nextForce());
        eq(122, a.windowMillis());
        eq(361, a.bufferMillis());
        a.groundChanged(false, ms(1180), true);
        eq(0, a.press(ms(1190), false)); // early input is temporarily buffered
        eq(24, a.nextForce());
        a.expire(ms(1552)); // 361 ms buffer elapsed without landing
        eq(16, a.nextForce());
        eq(250, a.windowMillis());
        a.groundChanged(true, ms(2200), true);
        eq(16, a.press(ms(2200), true));
        eq(0, a.press(ms(2201), true)); // stale ground packet cannot double-launch
        eq(16, a.nextForce());
        a.groundChanged(false, ms(2210), true);
        a.groundChanged(true, ms(3000), true);
        eq(16, a.press(ms(3001), true));
        a.groundChanged(false, ms(3010), true);
        a.groundChanged(true, ms(4000), true);
        eq(10, a.timeoutBounce(ms(4175), true)); // missed window halves the scheduled force
        eq(10, a.nextForce());
        a.groundChanged(false, ms(4176), true);
        a.groundChanged(true, ms(4400), true);
        eq(0, a.timeoutBounce(ms(4650), true)); // 5 <= half base force: stop
        eq(16, a.nextForce());
        eq(16, a.press(ms(4651), true)); // manual jump restarts at base force
        a.expire(ms(5401)); // failed takeoff recovers
        eq(16, a.nextForce());
        eq(16, a.press(ms(5402), true));
        PogoJumpTiming c = new PogoJumpTiming();
        long t = 0;
        c.groundChanged(true, ms(t), true);
        for (int i = 0; i < 30; i++) {
            eq(16 + 4 * i, c.press(ms(t + 1), true));
            c.groundChanged(false, ms(t + 2), true);
            t += 1000;
            c.groundChanged(true, ms(t), true);
        }
        eq(30, c.windowMillis());
        eq(120, c.bufferMillis());
        eq(136, c.nextForce());
        PogoJumpTiming d = new PogoJumpTiming();
        d.groundChanged(true, ms(0), true);
        eq(16, d.press(ms(1), true));
        eq(380, d.bufferMillis());
        d.groundChanged(false, ms(2), false);
        eq(0, d.press(ms(620), false));
        eq(20, d.groundChanged(true, ms(1000), true)); // exact buffer boundary
        eq(24, d.nextForce());
        eq(361, d.bufferMillis());
        d.groundChanged(false, ms(1001), false);
        eq(0, d.press(ms(1800), false));
        eq(0, d.press(ms(1860), false)); // cannot extend first press's buffer
        eq(0, d.groundChanged(true, ms(2162), true));
        eq(16, d.nextForce());
        eq(400, d.bufferMillis());
        eq(16, d.press(ms(2163), true));
        d.groundChanged(false, ms(2164), false);
        d.press(ms(2900), false);
        eq(0, d.groundChanged(true, ms(2950), false)); // no velocity/controller available
        eq(20, d.nextForce());
        eq(20, d.press(ms(2951), true)); // normal grounded press still works
        PogoJumpTiming e = new PogoJumpTiming();
        e.groundChanged(false, ms(10), false);
        e.press(ms(20), false);
        eq(16, e.groundChanged(true, ms(420), true)); // base jump can be buffered too
        eq(0, e.groundChanged(true, ms(421), true)); // one launch only
        eq(16, b.nextForce());
        PogoJumpTiming blocked = new PogoJumpTiming();
        blocked.groundChanged(true, ms(10), true);
        eq(16, blocked.press(ms(11), true));
        blocked.rejectLaunch();
        eq(16, blocked.nextForce());
        eq(16, blocked.press(ms(12), true)); // no false takeoff lock
        System.out.println("PogoJumpTiming regression checks passed.");
    }
}
