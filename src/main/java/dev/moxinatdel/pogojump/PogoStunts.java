package dev.moxinatdel.pogojump;

import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.math.shape.Box;
import com.hypixel.hytale.math.vector.Rotation3f;
import com.hypixel.hytale.protocol.ChangeVelocityType;
import com.hypixel.hytale.server.core.entity.knockback.KnockbackComponent;
import com.hypixel.hytale.server.core.modules.entity.component.BoundingBox;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.modules.entity.damage.Damage;
import com.hypixel.hytale.server.core.modules.entity.damage.DamageCause;
import com.hypixel.hytale.server.core.modules.entity.damage.DamageSystems;
import com.hypixel.hytale.server.core.modules.entitystats.EntityStatMap;
import com.hypixel.hytale.server.core.modules.splitvelocity.VelocityConfig;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.core.util.TargetUtil;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 0.3.27: wall kicks and stomps, one instance per rider.
 *
 * Wall kick: a click (left click) in the air right next to a wall pushes off it. The kick
 * goes along the pogo's axis; if the pogo leans into the wall, the direction is mirrored off the
 * wall (like a ball bouncing off it). You can't kick the same wall twice in a row before landing,
 * so climbing means going back and forth between two walls (a chimney).
 * Space can't be used for this: the game client only reports Space when it actually jumps,
 * which never happens in the air (checked in DEL's 0.3.26 log: no packet for mid-air Space).
 *
 * Stomp: coming down on top of something living. Players get launched into the air (no damage).
 * Mobs take damage from the height/speed of the fall and can die from it. You bounce back up.
 */
final class PogoStunts {
    // ---- wall kick ----
    /** How far past the edge of your hitbox a wall still counts as "next to you" (blocks). */
    static final double WALL_REACH = 0.45;
    /** Speed of a kick along the pogo's axis (blocks/s). A normal first bounce is 16. */
    static final double WALL_KICK_SPEED = 22.0;
    /** A kick always goes up at least this fast... */
    static final double WALL_MIN_UP = 15.0;
    /** ...and away from the wall at least this fast, at most WALL_MAX_SIDE sideways in total. */
    static final double WALL_MIN_OUT = 7.0;
    static final double WALL_MAX_SIDE = 16.0;
    /** Minimum time between kicks. */
    static final long WALL_COOLDOWN_NANOS = 250_000_000L;
    /** 0.3.29: a single tall wall pushes you out at least this fast. */
    static final double SINGLE_WALL_MIN_OUT = 10.0;

    // ---- 0.3.29 chimney climbing ----
    /** A wall straight across from the one you kick, within this many blocks, makes it a chimney. */
    static final double CHIMNEY_MAX_GAP = 10.0;
    /** Chimney kick: up at least this fast... */
    static final double CHIMNEY_UP = 20.0;
    /** ...and reach the far wall after this long (while still rising), plus a little extra. */
    static final double CHIMNEY_CROSS_SECONDS = 0.5;
    static final double CHIMNEY_EXTRA = 1.15;
    static final double CHIMNEY_MAX_OUT = 24.0;
    /** Drift along the walls is kept small so you stay in the chimney. */
    static final double CHIMNEY_MAX_ALONG = 3.0;
    /** The game's knockback drag (0.96 per update) kills sideways speed in a fraction of a second,
     *  which is why kicks only got halfway across. Chimney kicks use almost no air drag. */
    static final float CHIMNEY_AIR_RESISTANCE = 0.995f;

    // ---- 0.3.29 wall assist ----
    /** In the air with no WASD held, near a tall wall (3 blocks high beside you, within this far of
     *  your hitbox), the pogo eases to lean away from it so the foot points at the wall. */
    static final double ASSIST_REACH = 2.0;
    static final double ASSIST_ANGLE = Math.toRadians(25.0);
    static final double ASSIST_SPEED = Math.toRadians(300.0);   // degrees per second

    /** A wall kick: the velocity plus the knockback settings to send it with. */
    record Kick(Vector3d velocity, VelocityConfig config, boolean chimney) {}

    // ---- stomp ----
    /** Need to be coming down at least this fast (blocks/s), or have just landed after a fall. */
    static final double STOMP_MIN_SPEED = 4.0;
    /** Mob damage: base + per block of fall height (height from the top of your bounce, or from speed). */
    static final double STOMP_BASE_DAMAGE = 5.0;
    static final double STOMP_DAMAGE_PER_BLOCK = 2.0;
    static final double STOMP_MAX_DAMAGE = 999.0;
    /** 0.3.44: a fall shorter than this does only STOMP_LOW_DAMAGE (0.3.45: 1, so mobs still react). */
    static final double STOMP_MIN_DAMAGE_HEIGHT = 10.0;
    static final double STOMP_LOW_DAMAGE = 1.0;
    /** Stomped players fly up at 16 + 0.8 per block fallen, up to 45 (blocks/s), and 8 outward. */
    static final double PLAYER_LAUNCH_MIN = 16.0;
    static final double PLAYER_LAUNCH_PER_BLOCK = 0.8;
    static final double PLAYER_LAUNCH_MAX = 45.0;
    static final double PLAYER_LAUNCH_OUT = 8.0;
    /** 0.3.39: stomped players and friendly mobs go 50% higher (and further): launch speed x sqrt(1.5),
     *  since height grows with speed squared. Set to 1.0 for the 0.3.38 launch. */
    static final double PLAYER_LAUNCH_SCALE = Math.sqrt(1.5);
    /** Your own rebound: 16 + 0.3 x fall speed, up to 32. */
    static final double REBOUND_MIN = 16.0;
    static final double REBOUND_PER_SPEED = 0.3;
    static final double REBOUND_MAX = 32.0;
    static final double GRAVITY = 32.0;
    /** The same target can't be stomped again this soon. */
    static final long TARGET_COOLDOWN_NANOS = 500_000_000L;

    // ---- 0.3.30 bigger stomp area + stomp mode ----
    /** How far outside a target's hitbox your pogo foot can be and still hit it (blocks). */
    static final double STOMP_REACH = 0.75;
    static final double STOMP_MODE_REACH = 1.25;
    /** Stomp mode (crouch held in the air): extra downward acceleration (blocks/s^2, on top of
     *  gravity; the 60 blocks/s falling limit still applies). */
    static final double STOMP_DIVE_ACCEL = 70.0;
    /** 0.3.31: after pressing crouch you get this long to line up before the dive starts... */
    static final double STOMP_DIVE_DELAY = 0.4;
    /** ...then the dive builds up gradually (ease-in) to full strength over this long. */
    static final double STOMP_DIVE_RAMP = 0.8;
    /** 0.3.31: the auto-angle only helps next to walls at least this tall (blocks). */
    static final int ASSIST_MIN_WALL_HEIGHT = 10;
    /** Stomp mode: WASD pushes you this hard sideways (blocks/s^2). Air drag caps it at roughly
     *  10 blocks/s. */
    static final double STOMP_AIR_ACCEL = 24.0;   // 0.3.33: back to 24 (0.3.31 doubled it to 48; too much with the eased dive)
    /** Stomp mode: WASD can't lean the pogo past this. */
    static final double STOMP_MAX_TILT = Math.toRadians(30.0);
    /** Ground slam: landing in stomp mode (from more than 2 blocks) also hits everything around you. */
    static final double SLAM_RADIUS = 2.5;
    static final double SLAM_MIN_HEIGHT = 2.0;
    /** Slam damage at the edge of the radius, as a share of a direct stomp (full at the centre). */
    static final double SLAM_EDGE_SHARE = 0.5;

    private int lastWallX, lastWallZ;
    private long lastKickAt;

    private boolean inAir;
    private double peakY;
    private double lastY = Double.NaN;
    private long lastYAt;
    private double fallSpeed;          // positive = going down (blocks/s)
    private double lastAirFallSpeed;   // fall speed just before touching down
    private double lastDrop;           // 0.3.37: how far the last landing fell (peak to ground)

    /** 0.3.37: drop height for the boost window: in the air, how far you've come down from the top
     *  of this hop so far; on the ground, how far the last landing fell. */
    double dropHeight(double y) { return inAir ? Math.max(0, peakY - y) : lastDrop; }
    private final Map<Ref<EntityStore>, Long> hitAt = new HashMap<>();
    /** 0.3.57: coins for stomps: killing a hostile mob, or launching a player / friendly mob at least
     *  COIN_LAUNCH_HEIGHT blocks up. A launched target only pays once per COIN_COOLDOWN (no farming a friend). */
    static final double COIN_LAUNCH_HEIGHT = 10.0;
    static final long COIN_COOLDOWN_NANOS = 10_000_000_000L;
    private final Map<Ref<EntityStore>, Long> paidAt = new HashMap<>();
    /** 0.3.58: coins per stomp kill of a hostile mob, and per 10+ block launch of a player / friendly. */
    static final int COINS_KILL = 5, COINS_FRIENDLY = 2;
    private int coinHits;   // coins earned by stomps since the last take
    int takeCoinHits() { int n = coinHits; coinHits = 0; return n; }
    /** 0.3.73 stats: hostile mobs stomped to death, and players / friendly mobs launched. */
    private int killHits, launchHits;
    int takeKills() { int n = killHits; killHits = 0; return n; }
    int takeLaunches() { int n = launchHits; launchHits = 0; return n; }

    /** Back on the ground: either wall can be kicked again. */
    void landed() {
        lastWallX = 0;
        lastWallZ = 0;
    }

    /** A launch of any kind starts a new flight: fall height is measured from its new top. */
    void launched(double y) {
        peakY = y;
        inAir = true;
    }

    /** 0.3.34: would a wall kick work right now? Same checks as wallKick (any wall height, cooldown,
     *  not the same wall twice), without kicking. extraReach lets the jump charm go in just before
     *  you're in kick range, so Space is ready when you get there. */
    boolean kickReady(World world, Vector3d feet, Box box, Rotation3f tilt, double extraReach) {
        if (world == null || feet == null || box == null || tilt == null) return false;
        if (System.nanoTime() - lastKickAt < WALL_COOLDOWN_NANOS) return false;
        Vector3d axis = new Vector3d(0, 1, 0).rotateX(tilt.pitch()).rotateZ(tilt.roll()).rotateY(tilt.yaw());
        int[] wall = findWall(world, feet, box, axis, WALL_REACH + extraReach);
        if (wall == null) return false;
        return !(wall[0] == lastWallX && wall[1] == lastWallZ && (wall[0] != 0 || wall[1] != 0));
    }

    /** Kick velocity for a click in the air, or null when there's no usable wall. */
    Kick wallKick(World world, Vector3d feet, Box box, Rotation3f tilt, String who) {
        long now = System.nanoTime();
        if (world == null || feet == null || box == null || tilt == null) return null;
        if (now - lastKickAt < WALL_COOLDOWN_NANOS) return null;

        // Pogo axis (foot to handles), same rotation order as the bounce launch.
        Vector3d axis = new Vector3d(0, 1, 0).rotateX(tilt.pitch()).rotateZ(tilt.roll()).rotateY(tilt.yaw());

        int[] wall = findWall(world, feet, box, axis);
        if (wall == null) return null;
        int nx = wall[0], nz = wall[1];   // points away from the wall
        if (nx == lastWallX && nz == lastWallZ && (nx != 0 || nz != 0)) {
            PogoLog.log("[PogoJump] " + who + " wall kick refused: same wall twice (switch walls or land first)");
            return null;
        }
        double nLen = Math.hypot(nx, nz);
        double ux = nx / nLen, uz = nz / nLen;

        double ax = axis.x, ay = axis.y, az = axis.z;
        double into = ax * ux + az * uz;
        if (into < 0) {   // leaning into the wall: mirror off it
            ax -= 2 * into * ux;
            az -= 2 * into * uz;
        }
        double vx, vy, vz;
        double halfW = Math.max(Math.max(Math.abs(box.getMin().x), Math.abs(box.getMax().x)),
                                Math.max(Math.abs(box.getMin().z), Math.abs(box.getMax().z)));
        double gap = oppositeGap(world, feet, ux, uz, halfW);
        boolean chimney = gap > 0;
        VelocityConfig config = new VelocityConfig();
        if (chimney) {
            // 0.3.29: aim for the far wall. Cross the gap in ~0.5 s while still going up, so every
            // kick lands you higher on the other wall, leaning ready for the next one.
            vy = Math.max(CHIMNEY_UP, ay * WALL_KICK_SPEED);
            double out = Math.min(CHIMNEY_MAX_OUT, Math.max(WALL_MIN_OUT, gap / CHIMNEY_CROSS_SECONDS * CHIMNEY_EXTRA));
            // Along the wall: whatever the pogo's lean gives, kept small.
            double tx = -uz, tz = ux;
            double along = Math.max(-CHIMNEY_MAX_ALONG, Math.min(CHIMNEY_MAX_ALONG, (ax * tx + az * tz) * WALL_KICK_SPEED));
            vx = ux * out + tx * along;
            vz = uz * out + tz * along;
            config.setAirResistance(CHIMNEY_AIR_RESISTANCE);
        } else {
            vx = ax * WALL_KICK_SPEED; vy = ay * WALL_KICK_SPEED; vz = az * WALL_KICK_SPEED;
            double out = vx * ux + vz * uz;
            if (out < SINGLE_WALL_MIN_OUT) {
                vx += (SINGLE_WALL_MIN_OUT - out) * ux;
                vz += (SINGLE_WALL_MIN_OUT - out) * uz;
            }
            double side = Math.hypot(vx, vz);
            if (side > WALL_MAX_SIDE) {
                vx *= WALL_MAX_SIDE / side;
                vz *= WALL_MAX_SIDE / side;
            }
            if (vy < WALL_MIN_UP) vy = WALL_MIN_UP;
        }

        lastKickAt = now;
        lastWallX = nx;
        lastWallZ = nz;
        launched(feet.y);
        PogoLog.log(String.format(Locale.ROOT,
            "[PogoJump] %s WALL KICK off wall (%d,%d) pogo axis (%.2f, %.2f, %.2f)%s %s -> velocity (%.1f, %.1f, %.1f)",
            who, -nx, -nz, axis.x, axis.y, axis.z, into < 0 ? " mirrored" : "",
            chimney ? String.format(Locale.ROOT, "CHIMNEY gap %.1f", gap) : "single wall", vx, vy, vz));
        return new Kick(new Vector3d(vx, vy, vz), config, chimney);
    }

    /** 0.3.33: true when there is a wall within `reach` blocks of your hitbox (any side). Used to hand
     *  out the mid-air jump charm only next to walls. */
    static boolean wallNear(World world, Vector3d feet, Box box, double reach) {
        if (world == null || feet == null || box == null) return false;
        return findWall(world, feet, box, new Vector3d(0, 1, 0), reach) != null;
    }

    private static int[] findWall(World world, Vector3d feet, Box box, Vector3d axis) {
        return findWall(world, feet, box, axis, WALL_REACH);
    }

    /** Direction away from the nearest wall beside you, as (x, z) in -1..1, or null. A corner gives
     *  a diagonal. Walls on both opposite sides (a 1-wide shaft): push away from the side the pogo
     *  leans toward. */
    private static int[] findWall(World world, Vector3d feet, Box box, Vector3d axis, double wallReach) {
        var blocks = new com.hypixel.hytale.server.core.universe.world.accessor.SectionReader(world.getChunkStore());
        double halfX = Math.max(Math.abs(box.getMin().x), Math.abs(box.getMax().x));
        double halfZ = Math.max(Math.abs(box.getMin().z), Math.abs(box.getMax().z));
        double top = Math.max(1.0, box.getMax().y);
        int[][] dirs = { { 1, 0 }, { -1, 0 }, { 0, 1 }, { 0, -1 } };
        boolean[] hit = new boolean[4];
        for (int d = 0; d < 4; d++) {
            double reach = (dirs[d][0] != 0 ? halfX : halfZ) + wallReach;
            int bx = (int) Math.floor(feet.x + dirs[d][0] * reach);
            int bz = (int) Math.floor(feet.z + dirs[d][1] * reach);
            for (double dy = 0.1; dy < top && !hit[d]; dy += 0.45) {
                int by = (int) Math.floor(feet.y + dy);
                if (by < 0 || by >= com.hypixel.hytale.math.util.ChunkUtil.HEIGHT) continue;
                if (!blocks.hasStorageInMemory(bx, by, bz)) continue;
                if (SpawnPogoInteraction.isSolid(blocks.getBlock(bx, by, bz))) hit[d] = true;
            }
        }
        int nx = 0, nz = 0;
        if (hit[0] && hit[1]) nx = axis.x >= 0 ? -1 : 1;
        else if (hit[0]) nx = -1;
        else if (hit[1]) nx = 1;
        if (hit[2] && hit[3]) nz = axis.z >= 0 ? -1 : 1;
        else if (hit[2]) nz = -1;
        else if (hit[3]) nz = 1;
        if (nx != 0 && nz != 0) {
            // 0.4.20: in a corner of a chimney (two parallel walls with a third across the end), kick
            // off the chimney wall only, so the end wall doesn't push you out of the chimney.
            int along = chimneyAxis(blocks, feet, halfX, halfZ);
            if (along == -2) along = Math.abs(axis.x) >= Math.abs(axis.z) ? 0 : 1;   // tube: the way the pogo leans
            if (along == 0) nz = 0;
            else if (along == 1) nx = 0;
        }
        if (nx == 0 && nz == 0) return null;
        return new int[] { nx, nz };
    }

    /** 0.3.29: open distance from your hitbox to a wall straight across (direction ux,uz), checked at
     *  knee and chest height; 0 when there's none within CHIMNEY_MAX_GAP. */
    private static double oppositeGap(World world, Vector3d feet, double ux, double uz, double halfW) {
        var blocks = new com.hypixel.hytale.server.core.universe.world.accessor.SectionReader(world.getChunkStore());
        for (double d = halfW + 0.25; d <= halfW + CHIMNEY_MAX_GAP; d += 0.25) {
            int bx = (int) Math.floor(feet.x + ux * d);
            int bz = (int) Math.floor(feet.z + uz * d);
            for (double dy : new double[] { 0.5, 1.5 }) {
                int by = (int) Math.floor(feet.y + dy);
                if (by < 0 || by >= com.hypixel.hytale.math.util.ChunkUtil.HEIGHT) continue;
                if (!blocks.hasStorageInMemory(bx, by, bz)) return 0;
                if (SpawnPogoInteraction.isSolid(blocks.getBlock(bx, by, bz))) {
                    // Distance to that block's face along the direction.
                    double face = ux > 0.5 ? bx : ux < -0.5 ? bx + 1 : uz > 0.5 ? bz : bz + 1;
                    double from = Math.abs(ux) > 0.5 ? feet.x : feet.z;
                    return Math.max(0.1, Math.abs(face - from) - halfW);
                }
            }
        }
        return 0;
    }

    /** 0.3.29: direction (x, z) pointing away from the nearest tall wall beside you (solid at foot,
     *  middle and head height), or null. Used to lean the pogo away from it in the air.
     *  0.4.20: a third value is 1 when that wall is one side of a chimney, else 0. */
    static double[] assistAway(World world, Vector3d feet, Box box) { return assistAway(world, feet, box, -1); }

    /** preferAxis: in a tube (chimney walls both ways), which pair to use: 0 = X walls, 1 = Z walls,
     *  -1 = none (then the nearest wall, as outside chimneys). */
    static double[] assistAway(World world, Vector3d feet, Box box, int preferAxis) {
        if (world == null || feet == null || box == null) return null;
        var blocks = new com.hypixel.hytale.server.core.universe.world.accessor.SectionReader(world.getChunkStore());
        double halfX = Math.max(Math.abs(box.getMin().x), Math.abs(box.getMax().x));
        double halfZ = Math.max(Math.abs(box.getMin().z), Math.abs(box.getMax().z));
        int[][] dirs = { { 1, 0 }, { -1, 0 }, { 0, 1 }, { 0, -1 } };
        int feetY = (int) Math.floor(feet.y);
        double best = Double.MAX_VALUE;
        int bestD = -1;
        for (int d = 0; d < 4; d++) {
            double half = dirs[d][0] != 0 ? halfX : halfZ;
            for (double r = half + 0.1; r <= half + ASSIST_REACH && r < best; r += 0.2) {
                int bx = (int) Math.floor(feet.x + dirs[d][0] * r);
                int bz = (int) Math.floor(feet.z + dirs[d][1] * r);
                boolean tall = true;
                for (double dy : new double[] { 0.2, 1.2, 2.2 }) {
                    int by = (int) Math.floor(feet.y + dy);
                    if (by < 0 || by >= com.hypixel.hytale.math.util.ChunkUtil.HEIGHT
                        || !blocks.hasStorageInMemory(bx, by, bz)
                        || !SpawnPogoInteraction.isSolid(blocks.getBlock(bx, by, bz))) { tall = false; break; }
                }
                // 0.3.31: only a really tall wall (ASSIST_MIN_WALL_HEIGHT solid blocks in a row in this
                // column, through your height) counts, so ordinary 3-5 block walls are left alone.
                if (tall && wallHeight(blocks, bx, feetY, bz) >= ASSIST_MIN_WALL_HEIGHT) { best = r; bestD = d; break; }
            }
        }
        if (bestD < 0) return null;
        // 0.4.20: two parallel walls within CHIMNEY_MAX_GAP of each other make a chimney. Any other wall
        // (like the end wall of a U) is ignored, so you lean for the chimney walls, not away from it.
        int along = chimneyAxis(blocks, feet, halfX, halfZ);
        if (along == -2) along = preferAxis;   // 0.4.20 tube: the pair across the way you're steering
        if (along >= 0 && (bestD < 2 ? 0 : 1) != along) {
            bestD = -1;
            best = Double.MAX_VALUE;
            for (int d = along * 2; d < along * 2 + 2; d++) {
                double half = dirs[d][0] != 0 ? halfX : halfZ;
                for (double r = half + 0.1; r <= half + ASSIST_REACH && r < best; r += 0.2) {
                    int bx = (int) Math.floor(feet.x + dirs[d][0] * r);
                    int bz = (int) Math.floor(feet.z + dirs[d][1] * r);
                    boolean tall = true;
                    for (double dy : new double[] { 0.2, 1.2, 2.2 }) {
                        int by = (int) Math.floor(feet.y + dy);
                        if (by < 0 || by >= com.hypixel.hytale.math.util.ChunkUtil.HEIGHT
                            || !blocks.hasStorageInMemory(bx, by, bz)
                            || !SpawnPogoInteraction.isSolid(blocks.getBlock(bx, by, bz))) { tall = false; break; }
                    }
                    if (tall && wallHeight(blocks, bx, feetY, bz) >= ASSIST_MIN_WALL_HEIGHT) { best = r; bestD = d; break; }
                }
            }
            if (bestD < 0) return null;   // between the chimney walls: no lean, you steer
        }
        return new double[] { -dirs[bestD][0], -dirs[bestD][1], along >= 0 ? 1 : 0 };
    }

    /** 0.4.20: which way a chimney runs across you: 0 = walls on both X sides, 1 = on both Z sides,
     *  -1 = neither, -2 = both (a tube). A wall counts when it's within CHIMNEY_MAX_GAP of your hitbox
     *  at knee or chest height and at least ASSIST_MIN_WALL_HEIGHT (10) blocks tall there. */
    static int chimneyAxis(com.hypixel.hytale.server.core.universe.world.accessor.SectionReader blocks,
                           Vector3d feet, double halfX, double halfZ) {
        boolean x = wallWithin(blocks, feet, 1, 0, halfX) && wallWithin(blocks, feet, -1, 0, halfX);
        boolean z = wallWithin(blocks, feet, 0, 1, halfZ) && wallWithin(blocks, feet, 0, -1, halfZ);
        return x && z ? -2 : x ? 0 : z ? 1 : -1;
    }

    private static boolean wallWithin(com.hypixel.hytale.server.core.universe.world.accessor.SectionReader blocks,
                                      Vector3d feet, int ux, int uz, double half) {
        int lastX = Integer.MIN_VALUE, lastZ = Integer.MIN_VALUE;
        for (double d = half + 0.1; d <= half + CHIMNEY_MAX_GAP; d += 0.5) {
            int bx = (int) Math.floor(feet.x + ux * d);
            int bz = (int) Math.floor(feet.z + uz * d);
            if (bx == lastX && bz == lastZ) continue;
            lastX = bx; lastZ = bz;
            for (double dy : new double[] { 0.5, 1.5 }) {
                int by = (int) Math.floor(feet.y + dy);
                if (by < 0 || by >= com.hypixel.hytale.math.util.ChunkUtil.HEIGHT || !blocks.hasStorageInMemory(bx, by, bz)) continue;
                if (SpawnPogoInteraction.isSolid(blocks.getBlock(bx, by, bz)))   // first wall across: tall enough?
                    return wallHeight(blocks, bx, (int) Math.floor(feet.y), bz) >= ASSIST_MIN_WALL_HEIGHT
                        || wallHeight(blocks, bx, by, bz) >= ASSIST_MIN_WALL_HEIGHT;
            }
        }
        return false;
    }

    /** 0.3.31: solid blocks in a row in column (x, z), counted up and down from y (at most 2x the minimum). */
    private static int wallHeight(com.hypixel.hytale.server.core.universe.world.accessor.SectionReader blocks,
                                  int x, int y, int z) {
        int n = 0;
        for (int yy = y; yy < y + ASSIST_MIN_WALL_HEIGHT && n < ASSIST_MIN_WALL_HEIGHT; yy++) {
            if (!solidAt(blocks, x, yy, z)) break;
            n++;
        }
        for (int yy = y - 1; yy > y - ASSIST_MIN_WALL_HEIGHT && n < ASSIST_MIN_WALL_HEIGHT; yy--) {
            if (!solidAt(blocks, x, yy, z)) break;
            n++;
        }
        return n;
    }

    private static boolean solidAt(com.hypixel.hytale.server.core.universe.world.accessor.SectionReader blocks,
                                   int x, int y, int z) {
        return y >= 0 && y < com.hypixel.hytale.math.util.ChunkUtil.HEIGHT && blocks.hasStorageInMemory(x, y, z)
            && SpawnPogoInteraction.isSolid(blocks.getBlock(x, y, z));
    }

    /** 0.3.29: pitch/roll (relative to yaw) that lean the pogo's top toward world direction (ax, az). */
    static float[] leanToward(double ax, double az, float yaw, double angle) {
        // Inverse of axis = up.rotateX(pitch).rotateZ(roll).rotateY(yaw).
        double c = Math.cos(yaw), s = Math.sin(yaw);
        double lx = ax * c - az * s;
        double lz = ax * s + az * c;
        double pitch = Math.asin(Math.max(-1, Math.min(1, lz * Math.sin(angle))));
        double roll = Math.asin(Math.max(-1, Math.min(1, -lx * Math.sin(angle) / Math.cos(pitch))));
        return new float[] { (float) pitch, (float) roll };
    }

    /** 0.3.37: how an NPC feels about the rider (HOSTILE, NEUTRAL, FRIENDLY, ...), or null if it
     *  isn't an NPC or the game can't tell (then it's treated as hostile, as before). */
    static String attitudeToward(Ref<EntityStore> npc, Ref<EntityStore> rider, CommandBuffer<EntityStore> commands) {
        try {
            var ws = commands.getComponent(npc, com.hypixel.hytale.server.npc.role.support.WorldSupport.getComponentType());
            if (ws == null) return null;
            com.hypixel.hytale.server.core.asset.type.attitude.Attitude a = null;
            try { a = ws.getAttitude(npc, rider, commands); } catch (RuntimeException ignored) { }
            if (a == null) a = ws.getDefaultPlayerAttitude();
            return a == null ? null : a.name();
        } catch (RuntimeException ex) {
            return null;
        }
    }

    /** Per tick. Returns your rebound speed (blocks/s up) when something was stomped, else 0.
     *  Call it once per tick, also on ticks you launched (pass launched=true; then it only tracks). */
    double fallSpeed() { return fallSpeed; }

    double stompTick(Ref<EntityStore> self, Ref<EntityStore> prop, Vector3d pos, boolean grounded,
                     boolean launched, boolean stompMode, CommandBuffer<EntityStore> commands, String who) {
        long now = System.nanoTime();
        double prevY = Double.isNaN(lastY) ? pos.y : lastY;
        if (!Double.isNaN(lastY) && lastYAt != 0) {
            double dt = (now - lastYAt) / 1e9;
            if (dt >= 0.02 && dt < 0.5) fallSpeed = (lastY - pos.y) / dt;
        }
        lastY = pos.y;
        lastYAt = now;

        boolean justLanded = grounded && inAir;
        if (!grounded) {
            if (!inAir) { inAir = true; peakY = pos.y; }
            if (pos.y > peakY) peakY = pos.y;
            lastAirFallSpeed = fallSpeed;
        }
        double speed = justLanded ? Math.max(fallSpeed, lastAirFallSpeed) : fallSpeed;
        double height = Math.max(0, Math.max(peakY - pos.y, speed > 0 ? speed * speed / (2 * GRAVITY) : 0));
        if (justLanded) lastDrop = Math.max(0, peakY - pos.y);   // 0.3.37 for the boost window
        if (grounded) inAir = false;
        if (launched) return 0;
        if (!(justLanded && height > 1.0) && !(!grounded && speed >= STOMP_MIN_SPEED)) return 0;
        if (prevY < pos.y) prevY = pos.y;

        // Everything near the pogo foot, from where it was last tick down to where it is now.
        double reach = stompMode ? STOMP_MODE_REACH : STOMP_REACH;
        double box = Math.max(2.0, reach + 1.5);
        boolean slam = stompMode && justLanded && height >= SLAM_MIN_HEIGHT;
        if (slam) box = Math.max(box, SLAM_RADIUS + 1.0);
        Vector3d min = new Vector3d(pos.x - box, pos.y - 2.5, pos.z - box);
        Vector3d max = new Vector3d(pos.x + box, prevY + (slam ? 2.0 : 0.5), pos.z + box);
        List<Ref<EntityStore>> near = new ArrayList<>(TargetUtil.getAllEntitiesInBox(min, max, commands));
        if (slam) {
            PogoSounds.at(PogoSounds.STOMP_LAND, pos, commands);   // 0.3.32 stomp-mode landing thud
            PogoFx.stompCrack(commands.getExternalData().getWorld(), pos, height, commands);   // 0.3.42
        }
        hitAt.values().removeIf(t -> now - t > TARGET_COOLDOWN_NANOS * 4);

        double rebound = 0;
        int slamHits = 0;
        for (Ref<EntityStore> target : near) {
            if (target == null || !target.isValid() || target.equals(self) || target.equals(prop)) continue;
            Long last = hitAt.get(target);
            if (last != null && now - last < TARGET_COOLDOWN_NANOS) continue;
            if (commands.getComponent(target, EntityStatMap.getComponentType()) == null) continue;   // not alive
            TransformComponent t = commands.getComponent(target, TransformComponent.getComponentType());
            BoundingBox bb = commands.getComponent(target, BoundingBox.getComponentType());
            if (t == null || bb == null) continue;
            Vector3d tp = t.getPosition();
            Box b = bb.getBoundingBox();
            double headY = tp.y + b.getMax().y;
            // Foot over the target (with some slack) and passing its head from above.
            boolean direct = pos.x >= tp.x + b.getMin().x - reach && pos.x <= tp.x + b.getMax().x + reach
                && pos.z >= tp.z + b.getMin().z - reach && pos.z <= tp.z + b.getMax().z + reach
                && pos.y <= headY + (stompMode ? 0.6 : 0.3) && prevY >= headY - 1.0;
            double share = 1.0;
            if (!direct) {
                // 0.3.30 ground slam: landed in stomp mode next to it.
                if (!slam) continue;
                double d = Math.hypot(tp.x - pos.x, tp.z - pos.z);
                if (d > SLAM_RADIUS || Math.abs(tp.y - pos.y) > 1.5) continue;
                share = 1.0 - (1.0 - SLAM_EDGE_SHARE) * (d / SLAM_RADIUS);
                slamHits++;
            }

            hitAt.put(target, now);
            paidAt.values().removeIf(t2 -> now - t2 > COIN_COOLDOWN_NANOS);
            double dx = tp.x - pos.x, dz = tp.z - pos.z;
            double d = Math.hypot(dx, dz);
            if (d < 0.1) { double a = Math.random() * Math.PI * 2; dx = Math.cos(a); dz = Math.sin(a); d = 1; }
            dx /= d; dz /= d;
            boolean isPlayer = commands.getComponent(target,
                com.hypixel.hytale.server.core.entity.entities.Player.getComponentType()) != null;
            String how = direct ? "STOMP" : "GROUND SLAM";
            // 0.3.37: mobs that aren't hostile to you (animals, villagers...) get the harmless player
            // bounce instead of damage.
            String attitude = isPlayer ? null : attitudeToward(target, self, commands);
            boolean friendly = attitude != null && !"HOSTILE".equals(attitude);
            if (isPlayer || friendly) {
                double up = Math.min(PLAYER_LAUNCH_MAX, PLAYER_LAUNCH_MIN + PLAYER_LAUNCH_PER_BLOCK * height)
                    * share * PLAYER_LAUNCH_SCALE;
                double out = PLAYER_LAUNCH_OUT * PLAYER_LAUNCH_SCALE;
                knock(target, new Vector3d(dx * out, up, dz * out),
                    ChangeVelocityType.Set, commands);
                if (isPlayer) {   // 0.3.64: ice arena points for stomping another player
                    var byRef = commands.getComponent(self, com.hypixel.hytale.server.core.universe.PlayerRef.getComponentType());
                    var targetRef = commands.getComponent(target, com.hypixel.hytale.server.core.universe.PlayerRef.getComponentType());
                    if (byRef != null && targetRef != null) PogoIceArena.onPlayerStomp(byRef.getUuid(), targetRef.getUuid());
                }
                launchHits++;
                double launchHeight = up * up / (2 * GRAVITY);
                if (launchHeight >= COIN_LAUNCH_HEIGHT && !paidAt.containsKey(target)) { paidAt.put(target, now); coinHits += COINS_FRIENDLY; }
                PogoSounds.on(PogoSounds.STOMP_PLAYER, target, commands);   // 0.3.32 squeak
                PogoLog.log(String.format(Locale.ROOT,
                    "[PogoJump] %s %s %s (fell %.1f blocks, %.0f b/s%s): launched at %.0f b/s",
                    who, how, isPlayer ? "player" : "non-hostile mob (" + attitude + ")",
                    height, speed, stompMode ? ", stomp mode" : "", up));
            } else {
                double damage = height < STOMP_MIN_DAMAGE_HEIGHT ? STOMP_LOW_DAMAGE
                    : Math.min(STOMP_MAX_DAMAGE, STOMP_BASE_DAMAGE + STOMP_DAMAGE_PER_BLOCK * height) * share;
                DamageCause cause = DamageCause.PHYSICAL != null ? DamageCause.PHYSICAL
                    : DamageCause.getAssetMap().getAsset("Physical");
                if (cause != null && damage > 0 && wouldKill(target, damage, commands)) { coinHits += COINS_KILL; killHits++; }   // 0.3.57: kill = coin
                if (cause != null && damage > 0) DamageSystems.executeDamage(target, commands,
                    new Damage(new Damage.EntitySource(self), cause, (float) damage));
                // A shove out from under you (harder for a slam).
                knock(target, new Vector3d(dx * (direct ? 4.0 : 7.0), direct ? 3.0 : 5.0, dz * (direct ? 4.0 : 7.0)),
                    ChangeVelocityType.Add, commands);
                PogoSounds.on(PogoSounds.STOMP_SQUASH, target, commands);   // 0.3.32 squash (even when harmless)
                PogoLog.log(String.format(Locale.ROOT,
                    "[PogoJump] %s %s mob (fell %.1f blocks, %.0f b/s%s): %.0f damage",
                    who, how, height, speed, stompMode ? ", stomp mode" : "", damage));
            }
            if (direct) rebound = Math.max(rebound,
                Math.min(REBOUND_MAX, REBOUND_MIN + REBOUND_PER_SPEED * Math.max(0, speed)));
        }
        if (slamHits > 0) PogoLog.log("[PogoJump] " + who + " ground slam hit " + slamHits);
        if (rebound > 0) launched(pos.y);
        return rebound;
    }

    /** 0.3.57: does this much damage finish the target off? */
    private static boolean wouldKill(Ref<EntityStore> target, double damage, CommandBuffer<EntityStore> commands) {
        try {
            EntityStatMap stats = commands.getComponent(target, EntityStatMap.getComponentType());
            if (stats == null) return false;
            var health = stats.get(com.hypixel.hytale.server.core.modules.entitystats.asset.DefaultEntityStatTypes.getHealth());
            return health != null && health.get() > 0 && health.get() - damage <= 0;
        } catch (RuntimeException ex) {
            return false;
        }
    }

    private static void knock(Ref<EntityStore> target, Vector3d v, ChangeVelocityType type,
                              CommandBuffer<EntityStore> commands) {
        KnockbackComponent kb = new KnockbackComponent();
        kb.setVelocity(v);
        kb.setVelocityType(type);
        kb.setVelocityConfig(new VelocityConfig());
        kb.setDuration(0f);
        commands.putComponent(target, KnockbackComponent.getComponentType(), kb);
    }
}
