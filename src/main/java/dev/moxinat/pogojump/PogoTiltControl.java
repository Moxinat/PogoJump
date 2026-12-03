package dev.moxinat.pogojump;

/** Pure WASD-to-tilt integration. Angles are radians; input is horizontal intent; yaw 0 for camera-relative input. */
final class PogoTiltControl {
    static final double ROTATION_SPEED = Math.toRadians(180.0);
    static final double GROUND_LIMIT = Math.toRadians(45.0);
    private static final double UPRIGHT_SPEED = Math.toRadians(150.0);
    private static final double DEAD_ZONE = 1e-5;
    private static final double SYNC_EPSILON = Math.toRadians(0.5);

    record Angles(float pitch, float roll) {}

    static boolean hasInput(double x, double z) {
        return Double.isFinite(x) && Double.isFinite(z) && Math.hypot(x, z) > DEAD_ZONE;
    }

    static Angles step(float pitch, float roll, double x, double z, float yaw,
                       boolean grounded, float dt) {
        double p = pitch;
        double r = roll;
        if (hasInput(x, z) && Float.isFinite(yaw) && Float.isFinite(dt) && dt > 0) {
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
        // Wrapping angles does not constrain airborne rotation: continuous full flips are possible.
        p = wrap(p);
        r = wrap(r);
        if (grounded) {
            // Combined radial limit: diagonals cannot exceed 45 degrees of tilt.
            double length = Math.hypot(p, r);
            if (length > GROUND_LIMIT) {
                p *= GROUND_LIMIT / length;
                r *= GROUND_LIMIT / length;
            }
        }
        return new Angles((float) p, (float) r);
    }

    /** Match the combined pitch/roll ground clamp, with only a floating-point tolerance.
     * Full revolutions wrap to upright; yaw does not affect a landing. */
    static boolean outsideGroundLimit(float pitch, float roll) {
        return !Float.isFinite(pitch) || !Float.isFinite(roll)
            || Math.hypot(wrap(pitch), wrap(roll)) > GROUND_LIMIT + 1e-6;
    }

    /** Del's radial, time-based return to zero pitch and roll. */
    static Angles settleUpright(float pitch, float roll, float dt) {
        double p = wrap(pitch);
        double r = wrap(roll);
        if (!Float.isFinite(dt) || dt <= 0f) return new Angles((float) p, (float) r);
        double length = Math.hypot(p, r);
        double step = UPRIGHT_SPEED * Math.min(dt, 0.1f);
        if (length <= step) return new Angles(0f, 0f);
        double scale = (length - step) / length;
        return new Angles((float) (p * scale), (float) (r * scale));
    }

    static boolean differs(float p1, float y1, float r1, float p2, float y2, float r2) {
        return Math.abs(wrap(p1 - p2)) > SYNC_EPSILON
            || Math.abs(wrap(y1 - y2)) > SYNC_EPSILON
            || Math.abs(wrap(r1 - r2)) > SYNC_EPSILON;
    }

    private static double wrap(double angle) {
        return Math.atan2(Math.sin(angle), Math.cos(angle));
    }
}
