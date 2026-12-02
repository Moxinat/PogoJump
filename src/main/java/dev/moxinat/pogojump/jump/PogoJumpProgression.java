package dev.moxinat.pogojump.jump;

import dev.moxinat.pogojump.input.PogoPacketInput.JumpEvent;

/** Timing only: the native mount performs every actual jump. */
public final class PogoJumpProgression {
    public static final float BASE_FORCE = 8f;
    private static final float FORCE_STEP = 2f;
    private static final double FIRST_WINDOW_SECONDS = 0.45;
    private static final double WINDOW_SHRINK = 0.85;
    private static final double MIN_WINDOW_SECONDS = 0.12;

    private int level;
    private boolean groundKnown;
    private boolean onGround;
    private boolean waitingForTakeoff;
    private boolean timerActive;
    private long landingNanos;

    public int getLevel() { return level; }
    public float getJumpForce() { return BASE_FORCE + FORCE_STEP * level; }

    public double getWindowSeconds() {
        return Math.max(MIN_WINDOW_SECONDS,
            FIRST_WINDOW_SECONDS * Math.pow(WINDOW_SHRINK, Math.max(0, level - 1)));
    }

    /** Events arrive in the order received, with monotonic packet timestamps. */
    public String accept(JumpEvent event) {
        String reason = expire(event.timeNanos());
        boolean landed = groundKnown && !onGround && event.onGround();
        groundKnown = true;
        onGround = event.onGround();

        if (!onGround) {
            waitingForTakeoff = false;
            timerActive = false;
        } else if (landed) {
            waitingForTakeoff = false;
            landingNanos = event.timeNanos();
            timerActive = level > 0;
        }

        if (!event.pressed()) return reason;
        if (!event.groundedAtPress() || waitingForTakeoff) {
            reset();
            return "Early jump: reset";
        }

        // This jump has already been initiated by the client with the old force.
        // Prepare the next one immediately, not at the next landing.
        level++;
        timerActive = false;
        waitingForTakeoff = onGround;
        return "Jump accepted: next level " + level;
    }

    public String expire(long nowNanos) {
        if (timerActive && nowNanos - landingNanos >= (long) (getWindowSeconds() * 1_000_000_000L)) {
            reset();
            return "Landing window missed: reset";
        }
        return null;
    }

    private void reset() {
        level = 0;
        timerActive = false;
        // Keep waitingForTakeoff until a real airborne packet arrives.
    }
}
