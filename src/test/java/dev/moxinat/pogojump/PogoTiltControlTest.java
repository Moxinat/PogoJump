package dev.moxinat.pogojump;

import org.junit.jupiter.api.Test;

/** Regression checks for movement mapping, combined ground clamp and airborne flips. */
public final class PogoTiltControlTest {
    private static void near(double expected, double actual) {
        if (Math.abs(expected - actual) > 0.0001)
            throw new AssertionError("Expected " + expected + ", got " + actual);
    }
    private static PogoTiltControl.Angles step(PogoTiltControl.Angles a, double x, double z,
                                               float yaw, boolean ground) {
        return PogoTiltControl.step(a.pitch(), a.roll(), x, z, yaw, ground, 0.05f);
    }
    @Test
    void regressionChecks() {
        var zero = new PogoTiltControl.Angles(0f, 0f);
        var w = step(zero, 0, -1, 0, true);
        near(-9, Math.toDegrees(w.pitch()));
        near(0, w.roll());
        var d = step(zero, 1, 0, 0, true);
        near(-9, Math.toDegrees(d.roll()));
        var s = step(zero, 0, 1, 0, true);
        near(9, Math.toDegrees(s.pitch()));
        var a = step(zero, -1, 0, 0, true);
        near(9, Math.toDegrees(a.roll()));
        var rotated = step(zero, -1, 0, (float) (Math.PI / 2), true);
        near(-9, Math.toDegrees(rotated.pitch()));
        near(0, rotated.roll());
        var diag = zero;
        for (int i = 0; i < 20; i++) diag = step(diag, 1, -1, 0, true);
        near(45, Math.toDegrees(Math.hypot(diag.pitch(), diag.roll())));
        var air = zero;
        for (int i = 0; i < 10; i++) air = step(air, 0, -1, 0, false);
        near(-90, Math.toDegrees(air.pitch()));
        for (int i = 0; i < 30; i++) air = step(air, 0, -1, 0, false);
        near(0, air.pitch());
        var landed = PogoTiltControl.step((float) Math.toRadians(100), 0, 0, 0, 0, true, 0.05f);
        near(45, Math.toDegrees(landed.pitch()));
        var held = step(w, 0, 0, 0, false);
        near(w.pitch(), held.pitch());
        near(w.roll(), held.roll());
        near(0, zero.pitch()); // independent state
        System.out.println("PogoTiltControl checks passed.");
    }
}
