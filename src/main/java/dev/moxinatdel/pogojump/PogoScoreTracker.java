package dev.moxinatdel.pogojump;

import com.hypixel.hytale.math.vector.Rotation3f;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.accessor.SectionReader;
import com.hypixel.hytale.server.core.util.TargetUtil;
import org.joml.Vector3d;

/** Non-persistent score of one uninterrupted manual bounce series. World thread only. */
final class PogoScoreTracker {
    private static final double TURN = Math.PI * 2.0;
    private static final double TURN_EPSILON = 1e-5;
    private static final int FLIP_POINTS = 10;
    // TargetUtil's block iterator operates in the world's 0..319 block range.
    private static final double TOP_RAY_Y = 319.999999;
    private boolean active;
    private boolean airborne;
    private boolean rotationKnown;
    private double maxHeight;
    double maxHeight() { return maxHeight; }   // 0.3.57: for best-height coins
    private int flips;
    private double pitchTravel, rollTravel;
    private double previousPitch, previousRoll;

    int currentScore() {
        return (int) Math.min(Integer.MAX_VALUE, Math.floor(maxHeight) + (double) FLIP_POINTS * flips);
    }

    boolean isActive() { return active; }

    /** Only successful manual/buffered launches start or continue a score series. */
    void launch(Rotation3f rotation) {
        if (!active) {
            active = true;
            maxHeight = 0;
            flips = 0;
        }
        airborne = false;
        resetRotation(rotation);
    }

    /** Start tracking an actual airborne segment; never count idle or ground rotation. */
    void takeoff(Rotation3f rotation) {
        if (!active) return;
        airborne = true;
        resetRotation(rotation);
    }

    void land() {
        airborne = false;
        rotationKnown = false;
        pitchTravel = rollTravel = 0;
    }

    void sampleHeight(World world, Vector3d position) {
        if (!active || !airborne || !Double.isFinite(position.y) || position.y <= 0) return;
        // Cast vertically down, never along the player's view. Use the top of
        // the first non-empty block, not absolute world Y or summed bounce heights.
        double rayY = Math.min(position.y, TOP_RAY_Y);
        var hit = TargetUtil.getTargetBlock(world, (id, fluid) -> id != 0,
            position.x, rayY, position.z, 0, -1, 0, rayY + 1);
        if (hit == null || hit.y < 0 || hit.y >= 320) return;
        // The native iterator may terminate on an unloaded column or the world
        // boundary and still return a coordinate. Do not score a phantom hit.
        SectionReader blocks = new SectionReader(world.getChunkStore());
        if (!blocks.hasStorageInMemory(hit.x, hit.y, hit.z) || blocks.getBlock(hit.x, hit.y, hit.z) == 0) return;
        maxHeight = Math.max(maxHeight, Math.max(0, position.y - (hit.y + 1.0)));
    }

    /** Returns how many new full flips were completed by this sample (0.3.54: coins). */
    int sampleRotation(Rotation3f rotation) {
        if (!active || !airborne) return 0;
        double pitch = rotation.pitch(), roll = rotation.roll();
        if (!Double.isFinite(pitch) || !Double.isFinite(roll)) {
            rotationKnown = false;
            return 0;
        }
        if (!rotationKnown) {
            resetRotation(rotation);
            return 0;
        }
        // Unwrap +/- pi transitions and keep the sign. Wiggling back and forth
        // cannot accumulate a full turn. Ignore yaw (ordinary camera turning).
        pitchTravel += wrap(pitch - previousPitch);
        rollTravel += wrap(roll - previousRoll);
        previousPitch = pitch;
        previousRoll = roll;
        int pitchTurns = (int) Math.floor((Math.abs(pitchTravel) + TURN_EPSILON) / TURN);
        int rollTurns = (int) Math.floor((Math.abs(rollTravel) + TURN_EPSILON) / TURN);
        int turns = Math.max(pitchTurns, rollTurns);
        if (turns == 0) return 0;
        flips = (int) Math.min(Integer.MAX_VALUE, (long) flips + turns);
        // A combined-axis maneuver is one flip, not a simultaneous double reward.
        // Consume full turns on the dominant axis and restart the other axis.
        if (pitchTurns >= rollTurns) {
            pitchTravel -= Math.copySign(TURN * turns, pitchTravel);
            rollTravel = 0;
        } else {
            rollTravel -= Math.copySign(TURN * turns, rollTravel);
            pitchTravel = 0;
        }
        if (Math.abs(pitchTravel) < TURN_EPSILON) pitchTravel = 0;
        if (Math.abs(rollTravel) < TURN_EPSILON) rollTravel = 0;
        return turns;
    }

    /** Finalize even on a crash, then clear the current score. Idempotent. */
    int finish() {
        int result = currentScore();
        active = airborne = rotationKnown = false;
        maxHeight = 0;
        flips = 0;
        pitchTravel = rollTravel = 0;
        return result;
    }

    private void resetRotation(Rotation3f rotation) {
        pitchTravel = rollTravel = 0;
        previousPitch = rotation.pitch();
        previousRoll = rotation.roll();
        rotationKnown = Double.isFinite(previousPitch) && Double.isFinite(previousRoll);
    }

    private static double wrap(double angle) {
        return Math.atan2(Math.sin(angle), Math.cos(angle));
    }
}
