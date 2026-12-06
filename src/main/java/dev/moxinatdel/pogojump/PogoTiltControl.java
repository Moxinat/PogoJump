package dev.moxinatdel.pogojump;

/** Pure WASD-to-tilt integration. Angles are radians; input is horizontal intent; yaw 0 for camera-relative input. */
final class PogoTiltControl {
    /** How fast held WASD tilts the pogo. Lower = finer taps (0.2.3: was 180). */
    static final double ROTATION_SPEED = Math.toRadians(110.0);
    /** Maximum lean in any direction, on the ground and in the air (0.2.3: air was unlimited). */
    static final double MAX_TILT = Math.toRadians(40.0);
    /** Kept for callers that clamp a launch direction. */
    static final double GROUND_LIMIT = MAX_TILT;
    /** How fast an out-of-range tilt (after a flip) settles back into range when flipping is no longer allowed. */
    static final double RECOVER_SPEED = Math.toRadians(360.0);
    private static final double DEAD_ZONE = 1e-5;
    private static final double SYNC_EPSILON = Math.toRadians(0.5);

    record Angles(float pitch, float roll) {}

    static boolean hasInput(double x, double z) {
        return Double.isFinite(x) && Double.isFinite(z) && Math.hypot(x, z) > DEAD_ZONE;
    }

    /** Old signature: no flips. */
    static Angles step(float pitch, float roll, double x, double z, float yaw,
                       boolean grounded, float dt) {
        return step(pitch, roll, x, z, yaw, grounded, false, dt);
    }

    /**
     * @param flipAllowed airborne and high enough: W/S (pitch) may rotate freely for a flip.
     *                    A/D (roll) is always limited to MAX_TILT.
     */
    static Angles step(float pitch, float roll, double x, double z, float yaw,
                       boolean grounded, boolean flipAllowed, float dt) {
        double p = pitch;
        double r = roll;
        double before = Math.hypot(wrap(p), wrap(r));
        boolean validDt = Float.isFinite(dt) && dt > 0;
        if (hasInput(x, z) && Float.isFinite(yaw) && validDt) {
            // Inverse camera yaw: forward is -Z and right is +X in local coordinates.
            double length = Math.hypot(x, z);
            x /= length;
            z /= length;
            double cos = Math.cos(yaw);
            double sin = Math.sin(yaw);
            double right = cos * x - sin * z;
            double forward = -(sin * x + cos * z);
            // Positive X-axis rotation tilts the top toward +Z; positive roll toward -X.
            double delta = ROTATION_SPEED * Math.min(dt, 0.1f);
            p -= forward * delta;
            r -= right * delta;
        }
        p = wrap(p);
        r = wrap(r);

        if (flipAllowed && !grounded) {
            // Flip mode: pitch is free, roll stays limited.
            r = clampAbs(r, MAX_TILT);
            return new Angles((float) p, (float) r);
        }

        double length = Math.hypot(p, r);
        if (length <= MAX_TILT) return new Angles((float) p, (float) r);

        if (grounded || !validDt) {
            // Combined radial limit: diagonals cannot exceed MAX_TILT either.
            p *= MAX_TILT / length;
            r *= MAX_TILT / length;
            return new Angles((float) p, (float) r);
        }

        // 0.3.4: airborne but out of range (a flip that is not finished when you drop below flip
        // height). No automatic recovery any more: land like that and it is a wipeout. You can
        // still steer back toward upright yourself, but not tilt further out.
        if (length > before) {
            double keep = Math.max(before, MAX_TILT) / length;
            p *= keep;
            r *= keep;
        }
        return new Angles((float) p, (float) r);
    }

    /** At rest: ease pitch and roll back to upright. */
    static final double UPRIGHT_SPEED = Math.toRadians(150.0);

    static Angles settleUpright(float pitch, float roll, float dt) {
        double p = wrap(pitch);
        double r = wrap(roll);
        double length = Math.hypot(p, r);
        if (!(Float.isFinite(dt) && dt > 0)) return new Angles((float) p, (float) r);
        double step = UPRIGHT_SPEED * Math.min(dt, 0.1f);
        if (length <= step) return new Angles(0f, 0f);
        double k = (length - step) / length;
        return new Angles((float) (p * k), (float) (r * k));
    }

    /** 0.3.0: ease pitch and roll toward a target at UPRIGHT_SPEED (sprint mode's fixed lean). */
    static Angles easeTo(float pitch, float roll, float targetPitch, float targetRoll, float dt) {
        double p = wrap(pitch);
        double r = wrap(roll);
        if (!(Float.isFinite(dt) && dt > 0)) return new Angles((float) p, (float) r);
        double dp = wrap(targetPitch - p);
        double dr = wrap(targetRoll - r);
        double dist = Math.hypot(dp, dr);
        double step = UPRIGHT_SPEED * Math.min(dt, 0.1f);
        if (dist <= step) return new Angles(targetPitch, targetRoll);
        return new Angles((float) (p + dp / dist * step), (float) (r + dr / dist * step));
    }

    static boolean differs(float p1, float y1, float r1, float p2, float y2, float r2) {
        return Math.abs(wrap(p1 - p2)) > SYNC_EPSILON
            || Math.abs(wrap(y1 - y2)) > SYNC_EPSILON
            || Math.abs(wrap(r1 - r2)) > SYNC_EPSILON;
    }

    private static double clampAbs(double v, double limit) {
        return Math.max(-limit, Math.min(limit, v));
    }

    private static double wrap(double angle) {
        return Math.atan2(Math.sin(angle), Math.cos(angle));
    }
}
