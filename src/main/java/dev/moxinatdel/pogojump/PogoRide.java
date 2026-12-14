package dev.moxinatdel.pogojump;

import com.hypixel.hytale.component.*;
import com.hypixel.hytale.component.dependency.Dependency;
import com.hypixel.hytale.component.dependency.Order;
import com.hypixel.hytale.component.dependency.SystemDependency;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.EntityEventSystem;
import com.hypixel.hytale.component.system.tick.EntityTickingSystem;
import com.hypixel.hytale.math.vector.Rotation3f;
import com.hypixel.hytale.math.shape.Box;
import com.hypixel.hytale.protocol.PlayerSkinUpdate;
import com.hypixel.hytale.protocol.PlayerSkin;
import com.hypixel.hytale.protocol.Direction;
import com.hypixel.hytale.protocol.ModelTransform;
import com.hypixel.hytale.protocol.TransformUpdate;
import com.hypixel.hytale.server.core.modules.entity.teleport.PendingTeleport;
import com.hypixel.hytale.server.core.modules.collision.CollisionModule;
import com.hypixel.hytale.server.core.modules.collision.CollisionResult;
import com.hypixel.hytale.server.core.modules.entity.player.PlayerSkinComponent;
import com.hypixel.hytale.server.core.inventory.InventoryComponent;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.modules.entity.component.BoundingBox;
import com.hypixel.hytale.server.core.modules.entity.component.HeadRotation;
import com.hypixel.hytale.server.core.modules.entity.teleport.Teleport;
import com.hypixel.hytale.protocol.ChangeVelocityType;
import com.hypixel.hytale.protocol.ComponentUpdate;
import com.hypixel.hytale.protocol.ComponentUpdateType;
import com.hypixel.hytale.protocol.EntityUpdate;
import com.hypixel.hytale.protocol.ModelUpdate;
import com.hypixel.hytale.protocol.packets.entities.EntityUpdates;
import com.hypixel.hytale.server.core.modules.entity.tracker.NetworkId;
import com.hypixel.hytale.server.core.modules.entity.tracker.EntityTrackerSystems;
import com.hypixel.hytale.server.core.modules.entity.tracker.EntityVisibilityFilter;
import com.hypixel.hytale.server.core.asset.type.model.config.Model;
import com.hypixel.hytale.server.core.asset.type.model.config.ModelAttachment;
import com.hypixel.hytale.server.core.modules.entity.component.Interactable;
import com.hypixel.hytale.server.core.modules.entity.component.Intangible;
import com.hypixel.hytale.protocol.InteractionType;
import com.hypixel.hytale.protocol.AnimationSlot;
import com.hypixel.hytale.server.core.entity.AnimationUtils;
import com.hypixel.hytale.server.core.entity.movement.MovementStatesComponent;
import com.hypixel.hytale.protocol.MovementSettings;
import com.hypixel.hytale.protocol.MovementStates;
import com.hypixel.hytale.protocol.Packet;
import com.hypixel.hytale.protocol.packets.interaction.SyncInteractionChains;
import com.hypixel.hytale.protocol.packets.player.ClientMovement;
import com.hypixel.hytale.protocol.packets.inventory.SetActiveSlot;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.command.system.CommandContext;
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractPlayerCommand;
import com.hypixel.hytale.server.core.entity.entities.player.movement.MovementManager;
import com.hypixel.hytale.server.core.event.events.ecs.UseEntityEvent;
import com.hypixel.hytale.server.core.io.adapter.PlayerPacketFilter;
import com.hypixel.hytale.server.core.modules.entity.component.ModelComponent;
import com.hypixel.hytale.server.core.modules.entity.damage.Damage;
import com.hypixel.hytale.server.core.modules.entity.damage.DamageCause;
import com.hypixel.hytale.server.core.modules.entity.damage.DamageEventSystem;
import com.hypixel.hytale.server.core.modules.entity.damage.DamageModule;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.modules.entity.player.PlayerSystems;
import com.hypixel.hytale.server.core.modules.physics.component.Velocity;
import com.hypixel.hytale.server.core.modules.splitvelocity.VelocityConfig;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.joml.Vector3d;
import javax.annotation.Nonnull;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.ArrayList;
import java.util.List;

/** The placed prop is a hidden logical ride anchor; the ridden pogo is a native player model attachment. */
public final class PogoRide implements Component<EntityStore> {
    // 0.2.4: 0 so the player origin sits at the pogo origin (ground), as in DEL's animations.
    private static final double FOOT_OFFSET = 0.0;
    private Ref<EntityStore> other;
    private UUID riderId;
    /** 0.3.27: wall kicks and stomps. */
    final PogoStunts stunts = new PogoStunts();
    /** 0.3.29: knockback settings of the last launch (the handoff must use the same ones). */
    VelocityConfig launchConfig;
    /** 0.3.30: crouch held in the air = stomp mode (dive, WASD steers, tilt capped at 30). */
    boolean stompMode;
    long stompPushAt;
    String platformArea;   // 0.4.20: name of the platform area you're in, or null
    long stillSince;       // 0.4.33: when the rider stopped moving (0 = moving)
    long noBounceUntil;    // 0.4.36: landed on ice that breaks: no launch until then
    boolean crashCam;      // 0.4.36: wiping out: keep third person until you get back up
    long platformPushAt;
    boolean soundGrounded;   // 0.4.42: last tick's ground state, for landing sounds
    long stompStartAt;   // 0.3.31: when stomp mode began (the dive waits, then eases in)
    private boolean playerSide;
    private boolean flipPaid;   // 0.3.57: this bounce already paid its flip coin
    // 0.3.73 leaderboard stats
    private double distAcc;
    private Vector3d distLast;
    private long distFlushAt;
    private int perfectStreak, statHeight;
    private boolean statsSeeded;
    /** 0.3.50: true on the rider side of a pogo ride (for the ice). */
    static boolean riding(PogoRide s) { return s != null && s.playerSide && !s.detached; }
    // Only the pogo-side marker owns the active bounce state.
    private PogoBounce bounce;
    private InputTrace.Sample inputSession;
    private MovementSettings saved;
    private Box originalBox;
    private ModelComponent lastClientModel;
    private Model originalRideModel;
    private Model mountedRideModel;
    private long lastPuffAt;   // 0.3.44: landing and take-off puffs, never two at once
    private PogoSounds.Theme rideTheme;   // 0.3.42: the skin whose trail is on the ride model
    private String rideTrail;             // 0.3.75: the trail particle system on the ride model
    private String rideCrown;             // 0.3.77: the record crown on the ride model (0.3.81: its colour, null = none)
    private boolean crownSpinning;        // 0.3.79: the crown spin animation has been started
    private long crownSpinAt;             // 0.3.80: when to start it (nanoTime), 0 = not scheduled
    private Rotation3f crownLean;         // 0.3.91: the rider's actual lean, for the crown
    private String rideTexture;   // 0.3.47: the skin texture on the ride model (Mox's skins / colours)
    // 0.3.47 (Mox): live score of one bounce series, shown on the HUD; best score is saved in PogoPlayerData.
    private final PogoScoreTracker scoreTracker = new PogoScoreTracker();
    private int finishedScore;
    private long scoreFinishedAt;
    private boolean finishedNewRecord;
    public int getCurrentScore() { return scoreTracker.currentScore(); }
    boolean isRider() { return playerSide; }
    /** 0.4.52: the pogo this rider is on (rider side only), or null. */
    Ref<EntityStore> ridden() { return playerSide && !detached ? other : null; }
    boolean hasActiveScore() { return scoreTracker.isActive(); }
    int getFinishedScore() { return finishedScore; }
    long getScoreFinishedAt() { return scoreFinishedAt; }
    boolean isFinishedNewRecord() { return finishedNewRecord; }
    private boolean removedInteractable;
    private boolean addedIntangible;
    static final String ATTACHMENT_MODEL = "Items/PogoJump/PogoStick_Attachment.blockymodel";
    private static final String ATTACHMENT_TEXTURE = "Items/PogoJump/Textures/PogoStickTexture_Red_Grey_Amber.png";
    /** ItemPlayerAnimations asset (Server/Item/Animations/PogoJump.json) holding the ride clips. */
    private static final String RIDE_ANIMATIONS = "PogoJump";
    private com.hypixel.hytale.protocol.Model originalClientModel;
    private boolean modelSent;
    // Authoritative requested body tilt, independent of client movement feedback.
    private Rotation3f desiredBodyRotation;
    private boolean wasdTiltActive;
    private final PogoFlipSpin flipSpin = new PogoFlipSpin();   // 0.2.8 accelerating flips
    private final PogoFlipSpin rollSpin = new PogoFlipSpin();   // 0.3.25 side flips (A/D)
    private boolean detached;   // 0.3.1
    // RiderLeave owns the item return. The transferred component may still need model recovery.
    private boolean leaveReturnQueued;
    // 0.2.5 resting animation: 0 none, 1 PogoRest, 2 PogoRestCrouch (looping, Action slot).
    private int restAnim;
    private long restAnimDueAt;
    // 0.2.7 controls: Shift dismounts (rising edge, after a short grace), F while riding = menu (todo).
    private long mountedAt;
    private boolean lastShift;   // 0.2.9: Shift held = sprint mode
    private long sprintOffSince; // 0.3.4
    private double lastLaunchX, lastLaunchZ;   // 0.3.4 momentum carry
    private long skipTiltUntil;  // 0.3.4 step-up teleport in flight
    private long lastTiltSentAt; // 0.3.5
    private Vector3d lastBodyPos, prevBodyPos; // 0.3.5 motion estimate
    /** 0.3.10: recent body positions (ring) for a smoothed horizontal speed. Cleared on launch. */
    private final long[] histAt = new long[8];
    private final double[] histX = new double[8], histZ = new double[8];
    private int histHead, histCount;
    private Rotation3f prevTiltTarget;   // 0.3.11: last tick's tilt target (CALM step check)
    private double fallPrevY = Double.NaN, fallPrevX, fallPrevZ;   // 0.3.19 falling speed limit
    private long fallPrevAt;
    private long fallFixAt;   // 0.3.21: last falling-speed correction (hybrid mode)
    private long handoffAt;    // 0.3.22: when to move the bounce's up/down speed into normal velocity
    private double handoffY;
    private String leanClip;   // 0.3.22: lean animation currently shown on the ServerAction slot
    private long leanLogAt;    // 0.3.23 lean debug log
    private long leanFixAt;    // 0.3.23 last out-of-sync correction
    private long leanFixWindow;
    private int leanFixCount;
    // 0.3.20: the hidden pogo's world section, held awake while riding (see keepPropAwake).
    private com.hypixel.hytale.server.core.universe.world.chunk.section.ChunkSection pinnedSection;
    private boolean propFrozen;   // 0.3.20: rider is far above the world top; the hidden pogo waits
    private boolean charmOn;      // 0.3.33: the mid-air jump charm is in (only next to walls)
    private boolean gliderArmed;  // 0.4.52: Pogo > Glider: a double tap in the air would open the glider
    private long charmWallAt;     // 0.3.33: last time a wall was close
    private long lastBodyAt, prevBodyAt;
    private float rideYaw;
    private boolean rotationOnly;
    private Rotation3f lastSentTilt;

    static void setDesiredBodyRotation(ComponentAccessor<EntityStore> access,
                                       Ref<EntityStore> rider,
                                       ComponentType<EntityStore, PogoRide> type,
                                       Rotation3f body) {
        PogoRide state = access.getComponent(rider, type);
        if (state == null || !state.playerSide) return;
        // A neutral tilt releases yaw back to the normal player controller.
        state.desiredBodyRotation = body.pitch() == 0f && body.roll() == 0f
            ? null : new Rotation3f(body.pitch(), body.yaw(), body.roll());
    }

    /** Follow the same rotation convention as the visual pogo's foot offset.
     * Keep ground jumps upward, even if a buffered input lands during an airborne flip. */
    private static Vector3d jumpVelocity(double force, Rotation3f rotation) {
        return jumpVelocity(force, rotation, false);
    }

    private static Vector3d jumpVelocity(double force, Rotation3f rotation, boolean sprint) {
        PogoTiltControl.Angles grounded = PogoTiltControl.step(rotation.pitch(), rotation.roll(),
            0.0, 0.0, 0f, true, 0f);
        Vector3d axis = new Vector3d(0, 1, 0)
            .rotateX(grounded.pitch()).rotateZ(grounded.roll()).rotateY(rotation.yaw());
        // 0.2.8: leaning no longer costs height (full force upward) and pushes much harder
        // in the lean direction, so the pogo actually gets you somewhere.
        double hx = axis.x;
        double hz = axis.z;
        double lean = Math.hypot(hx, hz);            // sin of the lean angle
        double push = LEAN_PUSH;
        double max = MAX_LEAN_SPEED;
        double up = force;
        if (sprint) {
            // 0.3.0 sprint mode: lower hops, much more speed, always straight where you face
            // (the camera). W (shown as a small forward lean) pushes a bit harder.
            push = SPRINT_PUSH;
            max = SPRINT_MAX_SPEED;
            up = force * SPRINT_HEIGHT;
            double amount = grounded.pitch() < -Math.toRadians(5.0) ? SPRINT_W_LEAN : SPRINT_MIN_LEAN;
            // Yaw 0 looks toward -Z, same as a forward (W) lean.
            hx = -Math.sin(rotation.yaw()) * amount;
            hz = -Math.cos(rotation.yaw()) * amount;
        }
        if (!sprint) up = force * (1.0 - LEAN_HEIGHT_LOSS * lean);   // 0.3.4: leaning trades height for distance
        hx *= force * push;
        hz *= force * push;
        double horizontal = Math.hypot(hx, hz);
        if (horizontal > max) {
            hx *= max / horizontal;
            hz *= max / horizontal;
        }
        return new Vector3d(hx, up, hz);
    }

    /** 0.3.0 sprint mode: the small forward lean shown while W is held. */
    static final double SPRINT_TILT = Math.toRadians(15.0);
    /** 0.3.0 sprint mode: extra push (sin of lean) while W is held. */
    static final double SPRINT_W_LEAN = Math.sin(Math.toRadians(38.0));

    /** 0.2.9 sprint mode (hold Shift): fraction of the normal height. */
    static final double SPRINT_HEIGHT = 0.6;
    /** 0.2.9 sprint mode: horizontal push per unit of lean and force (normal is LEAN_PUSH). */
    static final double SPRINT_PUSH = 3.2;
    /** 0.2.9 sprint mode: top horizontal launch speed, blocks per second. */
    static final double SPRINT_MAX_SPEED = 48.0;
    /** 0.2.9 sprint mode: minimum lean used for the push (sin 25 degrees). */
    static final double SPRINT_MIN_LEAN = Math.sin(Math.toRadians(25.0));

    /** 0.2.8: horizontal push per unit of lean (sin of the tilt) and force. Was effectively 1. */
    static final double LEAN_PUSH = 2.0;
    /** 0.2.8: top horizontal launch speed in blocks per second. */
    static final double MAX_LEAN_SPEED = 55.0;   // 0.3.4: was 34
    /** 0.3.4: height lost per unit of lean (sin of tilt): about 30% less height at full 40 degree lean. */
    static final double LEAN_HEIGHT_LOSS = 0.45;

    private static boolean teleportPending(Ref<EntityStore> rider, ComponentAccessor<EntityStore> access) {
        // The target server API does not expose isEmpty(). The pending component itself
        // represents an outstanding client acknowledgement.
        return access.getComponent(rider, Teleport.getComponentType()) != null
            || access.getComponent(rider, PendingTeleport.getComponentType()) != null;
    }

    /** Native collision sweep for the first 50 ms of a proposed launch. Ignore floor
     * contacts we move away from, but reject motion into a blocking surface. */
    private static boolean launchBlocked(World world, Box box, Vector3d position, Vector3d velocity,
                                         ComponentAccessor<EntityStore> access) {
        // 0.3.4: only the first moment of the hop (one frame, at most 0.6 blocks). The old check
        // looked 1/20 s ahead, which at high speed reached into terrain metres away and turned
        // fast leaning/sprint bounces into straight-up ones.
        Vector3d travel = new Vector3d(velocity).mul(1.0 / 60.0);
        double travelLength = travel.length();
        if (travelLength > 0.6) travel.mul(0.6 / travelLength);
        CollisionResult result = new CollisionResult(true, false);
        CollisionModule.findCollisions(box, new Vector3d(position), travel, false, result, access);
        for (int i = 0; i < result.getBlockCollisionCount(); i++) {
            var hit = result.getBlockCollision(i);
            if (hit.collisionStart > 1.0) continue;
            if (hit.collisionNormal.dot(travel) < -1e-6) return true;
            if (hit.overlapping && hit.collisionNormal.lengthSquared() < 1e-10) return true;
        }
        // Short-distance collisions can have no usable normal. Validate the endpoint too.
        return CollisionModule.get().validatePosition(world, box,
            new Vector3d(position).add(travel), new CollisionResult()) == CollisionModule.VALIDATE_INVALID;
    }

    static final long DISMOUNT_GRACE_NANOS = 400_000_000L;
    /** 0.3.62: Q counts as released when no repeat has come for this long; held this long = menu. */
    static final long Q_RELEASE_NANOS = 200_000_000L;   // repeats come every ~50-60 ms while held
    static final long Q_HOLD_MENU_NANOS = 1_000_000_000L;
    /** 0.3.5: minimum time between tilt teleports. */
    static final long TILT_SEND_GAP_NANOS = 90_000_000L;
    /** 0.3.7: normal (non-sprint) riding sends a tilt update every server tick it changes
     *  (about every 0.033 s, the fastest the server runs) and no position lead, like before 0.3.5.
     *  The 0.09 s gap and the lead above are now for sprint mode only. */
    static final long NORMAL_TILT_GAP_NANOS = 0L;
    static final double NORMAL_POSITION_LEAD = 0.0;
    /** 0.3.8: how normal (non-sprint) riding below flip height sends tilt updates; /pogosync cycles it.
     *  Above flip height it is always every tick, and sprint is always the 0.09 s gap.
     *  0 GAP:  like sprint, at most one per 0.09 s, with the 0.05 s position lead.
     *  1 CALM (default since 0.3.10): every tick, but only while moving up/down slower than CALM_VERTICAL_SPEED
     *          (top of the bounce and on the ground), when the server's position is closest to yours.
     *  2 TICK: every tick, no lead (0.3.7). */
    static final int SYNC_MODE = 1;   // 0.3.10: CALM is the default (DEL's test: best of the three)
    static final String[] SYNC_NAMES = { "GAP (0.09 s, like sprint)", "CALM (only near the top of a bounce and on the ground)", "TICK (every tick, like 0.3.7)" };
    static final double CALM_VERTICAL_SPEED = 5.0;
    /** 0.3.17: no tilt updates (teleports) while moving faster than this, in blocks/s. */
    static final double FAST_NO_TILT_SPEED = 30.0;
    /** 0.3.10: /pogocalm cycles the CALM vertical speed limit through these (blocks/s). */
    static final double[] CALM_SPEEDS = { 5.0, 3.0, 8.0, 12.0 };
    /** 0.3.11: CALM only sends a new tilt once it has moved this far (degrees) from the last one
     *  sent, or once it stops changing. Fewer teleports, fewer snaps. /pogostep cycles it. */
    static final double CALM_MIN_STEP = 2.0;
    static final double[] CALM_STEPS = { 2.0, 0.5, 4.0, 8.0 };
    /** 0.3.7: a wiped-out pogo lies flat; this lifts it so it doesn't sink into the ground. */
    static final double LYING_LIFT = 0.12;
    /** 0.3.16: highest y the pogo entity may be at (the world ends at ChunkUtil.HEIGHT = 320). */
    static final double PROP_MAX_Y = com.hypixel.hytale.math.util.ChunkUtil.HEIGHT - 2;
    record Lay(Vector3d position, Rotation3f rotation, boolean flat) {}
    /** 0.3.5: seconds of motion added to the position in a tilt teleport. */
    static final double TILT_POSITION_LEAD = 0.05;
    /** 0.3.4: Shift must read "off" this long before sprint mode ends. */
    static final long SPRINT_OFF_NANOS = 600_000_000L;
    /** 0.3.4: share of the last hop's sideways speed carried into the next bounce. */
    static final double MOMENTUM_CARRY = 0.5;
    /** 0.3.4: how high an obstacle the pogo hops onto automatically. */
    static final double STEP_UP = 1.05;
    /** 0.3.0: horizontal push kept on Ctrl-brake bounces. */
    static final double BRAKE_PUSH = 0.3;
    /** 0.3.0: landing tilted more than this (pitch/roll combined) is a wipeout. Normal lean max is 40. */
    static final double CRASH_TILT = Math.toRadians(60.0);   // 0.3.4: was 70
    /** 0.4.36: after landing on ice that breaks, launches are refused this long (you drop through). */
    static final long NO_BOUNCE_NANOS = 400_000_000L;
    /** 0.3.0: how long you stay down after a wipeout. */
    static final long CRASH_NANOS = 1_600_000_000L;
    record Crash(long until, MovementSettings saved) {}
    static final java.util.Map<UUID, Crash> CRASHES = new java.util.concurrent.ConcurrentHashMap<>();

    private static double tiltMagnitude(Rotation3f r) {
        double p = Math.atan2(Math.sin(r.pitch()), Math.cos(r.pitch()));
        double q = Math.atan2(Math.sin(r.roll()), Math.cos(r.roll()));
        return Math.hypot(p, q);
    }

    /** Wipeout: get off, drop the pogo, lie on the ground for CRASH_NANOS, then get up. */
    private static void crash(Ref<EntityStore> rider, PogoRide state,
                              ComponentType<EntityStore, PogoRide> type, InputTrace trace,
                              CommandBuffer<EntityStore> commands, PlayerRef player) {
        MovementSettings saved = state.saved == null ? null : state.saved.clone();
        RECENT_DISMOUNTS.put(state.riderId, System.nanoTime());
        state.perfectStreak = 0;   // 0.3.73
        finishScore(rider, state, commands, "wipeout");   // 0.3.47: a wipeout still banks the score
        PogoSounds.on(PogoSounds.WIPEOUT, rider, commands);   // 0.3.32
        TransformComponent crashAt = commands.getComponent(rider, TransformComponent.getComponentType());
        if (crashAt != null) PogoFx.wipeoutCloud(commands.getExternalData().getWorld(),
            new Vector3d(crashAt.getPosition()), commands);   // 0.3.44
        if (crashAt != null) PogoIce.impact(commands.getExternalData().getWorld(),
            new Vector3d(crashAt.getPosition()), 2, false, state.riderId);   // 0.3.68: a wipeout hits the ice hard
        state.crashCam = true;   // 0.4.36: stay in third person to see the splat; CrashRecovery hands the camera back
        detach(rider, state, type, trace, commands, layFlat(rider, state.desiredBodyRotation, commands));
        MovementManager movement = commands.getComponent(rider, MovementManager.getComponentType());
        if (movement != null && movement.getSettings() != null && saved != null) {
            movement.getSettings().baseSpeed = 0;
            movement.getSettings().jumpForce = 0;
            movement.update(player.getPacketHandler());
        }
        // 0.3.2: one of the two vanilla fall-death poses at random.
        playRide(rider, java.util.concurrent.ThreadLocalRandom.current().nextBoolean() ? "PogoCrash" : "PogoCrash2", commands);
        CRASHES.put(state.riderId, new Crash(System.nanoTime() + CRASH_NANOS, saved));
        message(player, "Wipeout!");
    }

    /** 0.3.7: where and how a wiped-out pogo lies: on the first solid block under the rider,
     *  fallen over in the direction the rider was leaning. Null if no ground is found close by. */
    private static Lay layFlat(Ref<EntityStore> rider, Rotation3f lean, CommandBuffer<EntityStore> commands) {
        TransformComponent body = commands.getComponent(rider, TransformComponent.getComponentType());
        if (body == null) return null;
        Vector3d pos = body.getPosition();
        World world = commands.getExternalData().getWorld();
        if (world == null) return null;
        var blocks = new com.hypixel.hytale.server.core.universe.world.accessor.SectionReader(world.getChunkStore());
        int x = (int) Math.floor(pos.x);
        int z = (int) Math.floor(pos.z);
        Integer groundAt = columnTop(blocks, x, z, (int) Math.floor(pos.y + 0.5), 8);
        if (groundAt == null) return null;
        int ground = groundAt;
        Rotation3f r = lean != null ? lean : body.getRotation();
        double p = Math.atan2(Math.sin(r.pitch()), Math.cos(r.pitch()));
        double q = Math.atan2(Math.sin(r.roll()), Math.cos(r.roll()));
        float flat = (float) Math.toRadians(90.0);
        float sign;
        float yaw;
        if (Math.abs(p) >= Math.abs(q)) { sign = p >= 0 ? flat : -flat; yaw = r.yaw(); }
        else { sign = q >= 0 ? flat : -flat; yaw = r.yaw() + flat; }
        // 0.3.9: try the way you fell, then left, right and behind. The pogo rests on the highest
        // ground along its length (so on stairs it lies on the top step and overhangs the lower
        // ones); a direction is out if anything along it is more than one block above your ground.
        float[][] tries = { { sign, yaw }, { sign, yaw + flat }, { sign, yaw - flat }, { -sign, yaw } };
        String[] names = { "the way you fell", "turned left", "turned right", "behind" };
        for (int i = 0; i < tries.length; i++) {
            Integer rest = restHeight(blocks, pos, ground, tries[i][0], tries[i][1]);
            if (rest == null) continue;
            PogoLog.log("[PogoJump] wipeout pogo lies " + names[i]
                + (rest > ground ? " (resting one block up)" : ""));
            return new Lay(new Vector3d(pos.x, rest + LYING_LIFT, pos.z),
                new Rotation3f(tries[i][0], tries[i][1], 0f), true);
        }
        PogoLog.log("[PogoJump] wipeout pogo has no room to lie down; standing it up");
        return new Lay(new Vector3d(pos.x, ground, pos.z), new Rotation3f(0f, r.yaw(), 0f), false);
    }

    /** 0.3.9: length of the pogo lying down, base to handles (blocks). */
    static final double LYING_LENGTH = 1.7;

    /** Top of the first solid block at or below startY in this column, or null if none within depth. */
    private static Integer columnTop(com.hypixel.hytale.server.core.universe.world.accessor.SectionReader blocks,
                                     int x, int z, int startY, int depth) {
        for (int y = startY; y > startY - depth; y--) {
            if (!blocks.hasStorageInMemory(x, y, z)) return null;
            if (SpawnPogoInteraction.isSolid(blocks.getBlock(x, y, z))) return y + 1;
        }
        return null;
    }

    /** Height the pogo would rest at lying along this rotation, or null if a wall or a step of more
     *  than one block is in the way. Tip direction: pitch +90 points the top toward (sin yaw, cos yaw). */
    private static Integer restHeight(com.hypixel.hytale.server.core.universe.world.accessor.SectionReader blocks,
                                      Vector3d base, int ground, float pitch, float yaw) {
        double dx = Math.sin(yaw), dz = Math.cos(yaw);
        if (pitch < 0) { dx = -dx; dz = -dz; }
        int rest = ground;
        for (double t = 0.0; t <= LYING_LENGTH + 1e-6; t += LYING_LENGTH / 4.0) {
            int cx = (int) Math.floor(base.x + dx * t);
            int cz = (int) Math.floor(base.z + dz * t);
            if (!blocks.hasStorageInMemory(cx, ground + 1, cz)) return null;
            // Two blocks above your ground is solid: a wall, not a step.
            if (SpawnPogoInteraction.isSolid(blocks.getBlock(cx, ground + 1, cz))) return null;
            Integer top = columnTop(blocks, cx, cz, ground, 9);
            if (top != null && top > rest) rest = top;   // no ground at all: it overhangs there
        }
        return rest;
    }

    /** True for a pogo lying on its side after a wipeout. */
    static boolean isLying(Rotation3f r) {
        if (r == null) return false;
        double p = Math.atan2(Math.sin(r.pitch()), Math.cos(r.pitch()));
        double q = Math.atan2(Math.sin(r.roll()), Math.cos(r.roll()));
        return Math.abs(p) > Math.toRadians(45) || Math.abs(q) > Math.toRadians(45);
    }

    // Temporary, opt-in portal diagnostics. Never change ride state from these helpers.
    private static String debugModel(Model model) {
        if (model == null) return "null";
        return model.getModelAssetId() + "@" + Integer.toHexString(System.identityHashCode(model))
            + "[attachments=" + (model.getAttachments() == null ? 0 : model.getAttachments().length) + "]";
    }

    private static String debugState(PogoRide state) {
        if (state == null) return "null";
        return "state@" + Integer.toHexString(System.identityHashCode(state))
            + " rider=" + state.riderId + " playerSide=" + state.playerSide
            + " detached=" + state.detached + " leaveReturnQueued=" + state.leaveReturnQueued
            + " modelSent=" + state.modelSent
            + " originalClientModel=" + (state.originalClientModel != null)
            + " original=" + debugModel(state.originalRideModel)
            + " mounted=" + debugModel(state.mountedRideModel);
    }

    private static void debugTransfer(String phase, Ref<EntityStore> ref, PogoRide state,
                                      ComponentAccessor<EntityStore> access) {
        if (!PogoLog.verbose) return;
        try {
            if (ref == null || !ref.isValid()) {
                PogoLog.log("[PogoTransfer] " + phase + " invalidRef " + debugState(state));
                return;
            }
            PlayerRef player = access.getComponent(ref, PlayerRef.getComponentType());
            ModelComponent component = access.getComponent(ref, ModelComponent.getComponentType());
            Model current = component == null ? null : component.getModel();
            ModelComponent storedComponent = ref.getStore().getComponent(ref, ModelComponent.getComponentType());
            Model stored = storedComponent == null ? null : storedComponent.getModel();
            NetworkId network = access.getComponent(ref, NetworkId.getComponentType());
            UUID uuid = player != null ? player.getUuid() : state == null ? null : state.riderId;
            boolean propValid = state != null && state.other != null && state.other.isValid();
            PogoLog.log("[PogoTransfer] " + phase + " player=" + uuid
                + " playerRef=" + (player != null) + " store@" + Integer.toHexString(System.identityHashCode(ref.getStore()))
                + " networkId=" + (network == null ? "null" : Integer.toString(network.getId()))
                + " current=" + debugModel(current) + " stored=" + debugModel(stored)
                + " sameAsMounted=" + (state != null && current != null && current == state.mountedRideModel)
                + " propValid=" + propValid
                + " propSameStore=" + (propValid && state.other.getStore() == ref.getStore())
                + " pendingReturn=" + (uuid != null && PogoReturns.isPending(uuid))
                + " " + debugState(state));
        } catch (RuntimeException ex) {
            PogoLog.log("[PogoTransfer] " + phase + " diagnostic failed: " + ex);
        }
    }

    /** 0.3.1: a rider leaving the world (logout, world unload) takes the pogo with them:
     * the prop is removed and the item comes back next time they are in the world. */
    public static final class RiderLeave extends com.hypixel.hytale.component.system.RefSystem<EntityStore> {
        private final ComponentType<EntityStore, PogoRide> type;
        private final InputTrace trace;
        public RiderLeave(ComponentType<EntityStore, PogoRide> type, InputTrace trace) {
            this.type = type;
            this.trace = trace;
        }
        @Nonnull @Override public Query<EntityStore> getQuery() {
            return Query.and(PlayerRef.getComponentType(), type);
        }
        @Override public void onEntityAdded(@Nonnull Ref<EntityStore> ref,
            @Nonnull com.hypixel.hytale.component.AddReason reason, @Nonnull Store<EntityStore> store,
            @Nonnull CommandBuffer<EntityStore> commands) {
            if (PogoLog.verbose) debugTransfer("RiderLeave.add " + reason, ref, store.getComponent(ref, type), commands);
        }
        @Override public void onEntityRemove(@Nonnull Ref<EntityStore> ref,
            @Nonnull com.hypixel.hytale.component.RemoveReason reason, @Nonnull Store<EntityStore> store,
            @Nonnull CommandBuffer<EntityStore> commands) {
            PogoRide state = store.getComponent(ref, type);
            debugTransfer("RiderLeave.remove " + reason, ref, state, commands);
            if (state == null || !state.playerSide || state.detached) return;
            Ref<EntityStore> prop = state.other;
            // 0.4.52: only riders with Return to Sender on take the pogo with them. Everyone else
            // leaves it where they were (dropped to the ground if they were in the air).
            PogoPlayerData data = store.getComponent(ref, PogoPlayerData.getComponentType());
            boolean takeIt = data != null && data.isAddonOn(PogoAddons.RETURN_TO_SENDER);
            if (!takeIt && !state.propFrozen && prop != null && prop.isValid() && prop.getStore() == store
                && leavePogo(ref, state, prop, store, commands)) {
                PogoLog.log("[PogoJump] " + state.riderId + " left the world while riding (" + reason
                    + "): pogo left where they were");
                return;
            }
            PogoLog.log("[PogoJump] " + state.riderId + " left the world while riding (" + reason
                + "): pogo removed, item returned on next login");
            try { detach(ref, state, type, trace, commands); }
            catch (RuntimeException ex) {
                PogoLog.log("[PogoJump] detach on leave failed: " + ex);
                if (PogoLog.verbose) ex.printStackTrace();
            }
            debugTransfer("RiderLeave.afterDetach", ref, state, commands);
            PogoReturns.add(state.riderId);
            state.leaveReturnQueued = true;
            debugTransfer("RiderLeave.returnQueued", ref, state, commands);
            if (prop != null && prop.isValid() && prop.getStore() == store) {
                try { commands.removeEntity(prop, com.hypixel.hytale.component.RemoveReason.REMOVE); }
                catch (RuntimeException ex) { PogoLog.log("[PogoJump] could not remove pogo prop: " + ex); }
            }
        }
    }

    /** 0.4.52: a rider without Return to Sender left the world: get them off and leave the pogo
     *  standing where they were, dropping to the ground if they were in the air. False if there's no
     *  ground under it (the caller then takes it with them as before). */
    private static boolean leavePogo(Ref<EntityStore> rider, PogoRide state, Ref<EntityStore> prop,
                                     Store<EntityStore> store, CommandBuffer<EntityStore> commands) {
        var type = RIDE_TYPE;
        if (type == null) return false;
        TransformComponent t = store.getComponent(prop, TransformComponent.getComponentType());
        World world = store.getExternalData().getWorld();
        Vector3d at = t == null ? null : new Vector3d(t.getPosition());
        Double ground = at == null ? null : groundBelow(world, at);
        if (ground == null) return false;
        try { detach(rider, state, type, RIDE_TRACE, commands); }
        catch (RuntimeException ex) { PogoLog.log("[PogoJump] detach on leave failed: " + ex); }
        if (commands.getComponent(prop, type) != null) commands.removeComponent(prop, type);
        if (at.y - ground > 0.05) PropFall.start(prop, at, ground, commands);
        return true;
    }

    /** 0.4.52 Pogo > Glider: off the pogo in mid-air, the pogo into your inventory (or dropped to the
     *  ground if there's no room), and the glider in hand and opening. */
    private static void glideOff(Ref<EntityStore> self, PogoRide state, ComponentType<EntityStore, PogoRide> type,
                                 InputTrace trace, PlayerRef player, Ref<EntityStore> other,
                                 Store<EntityStore> store, CommandBuffer<EntityStore> commands) {
        PogoLog.log("[PogoJump] " + state.riderId + " pogo > glider");
        finishScore(self, state, commands, "glider");
        RECENT_DISMOUNTS.put(state.riderId, System.nanoTime());
        Ref<EntityStore> prop = state.other;
        World world = store.getExternalData().getWorld();
        TransformComponent body = commands.getComponent(self, TransformComponent.getComponentType());
        HeadRotation head = commands.getComponent(self, HeadRotation.getComponentType());
        float yaw = head != null ? head.getRotation().yaw() : body != null ? body.getRotation().yaw() : 0f;
        Vector3d feet = body == null ? null : new Vector3d(body.getPosition());
        detach(self, state, type, trace, commands);
        commands.removeComponent(self, type);
        if (other != null && other.isValid() && commands.getComponent(other, type) != null) commands.removeComponent(other, type);
        boolean gliding = PogoGlider.start(self, player, commands);
        if (prop != null && prop.isValid() && prop.getStore() == store) {
            ItemStack item = new ItemStack(heldItemFor(self, commands), 1);
            boolean stored = false;
            var hotbar = commands.getComponent(self, InventoryComponent.Hotbar.getComponentType());
            if (hotbar != null) stored = hotbar.getInventory().addItemStack(item).succeeded();
            if (!stored) {
                var storage = commands.getComponent(self, InventoryComponent.Storage.getComponentType());
                if (storage != null) stored = storage.getInventory().addItemStack(item).succeeded();
            }
            if (stored) {
                PogoBreakSystems.forgetCracks(prop);
                commands.removeEntity(prop, com.hypixel.hytale.component.RemoveReason.REMOVE);
            } else {
                Vector3d from = feet == null ? null : dropStart(world, feet, yaw);
                Double ground = from == null ? null : groundBelow(world, from);
                if (ground != null) PropFall.start(prop, from, ground, commands);
                message(player, "No room in your inventory for the pogo - it dropped to the ground.");
            }
        }
        if (!gliding) message(player, "Couldn't find your glider.");
    }

    /** 0.3.20 diagnostics: logs why a ridden (hidden) pogo was removed by anything. */
    public static final class PropLeave extends com.hypixel.hytale.component.system.RefSystem<EntityStore> {
        private final ComponentType<EntityStore, PogoRide> type;
        public PropLeave(ComponentType<EntityStore, PogoRide> type) { this.type = type; }
        @Nonnull @Override public Query<EntityStore> getQuery() {
            return Query.and(type, TransformComponent.getComponentType());
        }
        @Override public void onEntityAdded(@Nonnull Ref<EntityStore> ref,
            @Nonnull com.hypixel.hytale.component.AddReason reason, @Nonnull Store<EntityStore> store,
            @Nonnull CommandBuffer<EntityStore> commands) { }
        @Override public void onEntityRemove(@Nonnull Ref<EntityStore> ref,
            @Nonnull com.hypixel.hytale.component.RemoveReason reason, @Nonnull Store<EntityStore> store,
            @Nonnull CommandBuffer<EntityStore> commands) {
            PogoRide marker = store.getComponent(ref, type);
            if (marker == null || marker.playerSide) return;
            TransformComponent t = store.getComponent(ref, TransformComponent.getComponentType());
            PogoLog.log("[PogoJump] ridden pogo entity removed (" + reason + ") at "
                + (t == null ? "?" : t.getPosition()));
        }
    }

    /** Gets a wiped-out rider back up: movement back, crash pose stopped. */
    /** 0.3.34: the charm goes in this much (blocks) before you're in wall-kick range (0.45 past your hitbox). */
    static final double CHARM_EXTRA_REACH = 0.1;
    /** 0.3.34: the charm stays this long after a kick stops being possible (was 0.3 s). */
    static final long CHARM_LINGER_NANOS = 100_000_000L;

    /** 0.3.32: how far you step away from the pogo when getting off on the ground. */
    static final double STEP_OFF_DISTANCE = 1.0;

    /** 0.3.32: a free spot one block from the pogo: behind you, then left, right, in front.
     *  A spot with ground under it wins over one at a ledge. Null if nowhere is free. */
    private static Vector3d stepOffSpot(World world, Vector3d feet, Box box, float yaw) {
        if (world == null || feet == null || box == null) return null;
        double fx = -Math.sin(yaw), fz = -Math.cos(yaw);   // yaw 0 looks toward -Z
        double[][] dirs = { { -fx, -fz }, { fz, -fx }, { -fz, fx }, { fx, fz } };
        var blocks = new com.hypixel.hytale.server.core.universe.world.accessor.SectionReader(world.getChunkStore());
        Vector3d ledge = null;
        for (double[] d : dirs) {
            Vector3d to = new Vector3d(feet.x + d[0] * STEP_OFF_DISTANCE, feet.y, feet.z + d[1] * STEP_OFF_DISTANCE);
            try {
                if (CollisionModule.get().validatePosition(world, box, to, new CollisionResult())
                    == CollisionModule.VALIDATE_INVALID) continue;
            } catch (RuntimeException ex) { continue; }
            int bx = (int) Math.floor(to.x), bz = (int) Math.floor(to.z), by = (int) Math.floor(to.y - 0.05);
            boolean ground = blocks.hasStorageInMemory(bx, by, bz) && SpawnPogoInteraction.isSolid(blocks.getBlock(bx, by, bz));
            if (ground) return to;
            if (ledge == null) ledge = to;
        }
        return ledge;
    }

    /** 0.3.32: where a pogo dropped in mid-air starts falling: a block behind you if that column is
     *  clear, else right where you are. */
    private static Vector3d dropStart(World world, Vector3d at, float yaw) {
        if (world == null) return at;
        double bx = Math.sin(yaw), bz = Math.cos(yaw);   // behind you
        Vector3d to = new Vector3d(at.x + bx * STEP_OFF_DISTANCE, at.y, at.z + bz * STEP_OFF_DISTANCE);
        var blocks = new com.hypixel.hytale.server.core.universe.world.accessor.SectionReader(world.getChunkStore());
        int x = (int) Math.floor(to.x), z = (int) Math.floor(to.z), y = (int) Math.floor(to.y);
        for (int dy = 0; dy <= 1; dy++) {
            if (!blocks.hasStorageInMemory(x, y + dy, z) || SpawnPogoInteraction.isSolid(blocks.getBlock(x, y + dy, z))) return at;
        }
        return to;
    }

    /** 0.3.32: how far down a dropped pogo looks for ground. */
    static final int DROP_SEARCH_DEPTH = 160;

    /** Top of the first solid block under this point, or null if none is loaded within DROP_SEARCH_DEPTH. */
    static Double groundBelow(World world, Vector3d at) {
        if (world == null || at == null) return null;
        var blocks = new com.hypixel.hytale.server.core.universe.world.accessor.SectionReader(world.getChunkStore());
        Integer top = columnTop(blocks, (int) Math.floor(at.x), (int) Math.floor(at.z),
            (int) Math.floor(at.y + 0.5), DROP_SEARCH_DEPTH);
        return top == null ? null : (double) top;
    }

    /** 0.3.32: a pogo let go of in mid-air falls to the ground (gravity, landing upright). */
    public static final class PropFall extends EntityTickingSystem<EntityStore> {
        static final double GRAVITY = 32.0;
        static final double MAX_SPEED = 50.0;
        private static final class Fall { double groundY; double speed; }
        private static final java.util.Map<Ref<EntityStore>, Fall> FALLING = new java.util.concurrent.ConcurrentHashMap<>();

        static void start(Ref<EntityStore> prop, Vector3d from, double groundY, ComponentAccessor<EntityStore> access) {
            TransformComponent t = access.getComponent(prop, TransformComponent.getComponentType());
            if (t == null) return;
            if (from != null) {
                Vector3d start = new Vector3d(from);
                if (start.y > PROP_MAX_Y) start.y = PROP_MAX_Y;   // the pogo can't sit above the world top
                t.setPosition(start);
            }
            double y = t.getPosition().y;
            if (y <= groundY + 0.01) {
                Vector3d p = new Vector3d(t.getPosition());
                p.y = groundY;
                t.setPosition(p);
                return;
            }
            Fall f = new Fall();
            f.groundY = groundY;
            FALLING.put(prop, f);
            PogoLog.log(String.format(java.util.Locale.ROOT,
                "[PogoJump] dropped pogo falls %.1f blocks", y - groundY));
        }

        @Nonnull @Override public Query<EntityStore> getQuery() {
            return Query.and(ModelComponent.getComponentType(), TransformComponent.getComponentType());
        }

        @Override public void tick(float dt, int index, @Nonnull ArchetypeChunk<EntityStore> chunk,
            @Nonnull Store<EntityStore> store, @Nonnull CommandBuffer<EntityStore> commands) {
            if (FALLING.isEmpty()) return;
            Ref<EntityStore> ref = chunk.getReferenceTo(index);
            Fall f = FALLING.get(ref);
            if (f == null) return;
            TransformComponent t = chunk.getComponent(index, TransformComponent.getComponentType());
            if (t == null || !ref.isValid()) { FALLING.remove(ref); return; }
            f.speed = Math.min(MAX_SPEED, f.speed + GRAVITY * dt);
            Vector3d p = new Vector3d(t.getPosition());
            p.y -= f.speed * dt;
            if (p.y <= f.groundY) {
                p.y = f.groundY;
                FALLING.remove(ref);
                FALLING.keySet().removeIf(r -> !r.isValid());
            }
            t.setPosition(p);
        }
    }

    public static final class CrashRecovery extends EntityTickingSystem<EntityStore> {
        @Nonnull @Override public Query<EntityStore> getQuery() {
            return Query.and(PlayerRef.getComponentType(), MovementManager.getComponentType());
        }
        @Override public void tick(float dt, int index, @Nonnull ArchetypeChunk<EntityStore> chunk,
            @Nonnull Store<EntityStore> store, @Nonnull CommandBuffer<EntityStore> commands) {
            if (CRASHES.isEmpty()) return;
            PlayerRef player = chunk.getComponent(index, PlayerRef.getComponentType());
            if (player == null) return;
            Crash crash = CRASHES.get(player.getUuid());
            if (crash == null || System.nanoTime() < crash.until()) return;
            CRASHES.remove(player.getUuid());
            PogoCam.stop(player);   // 0.4.36: back up: first person again
            Ref<EntityStore> self = chunk.getReferenceTo(index);
            MovementManager movement = chunk.getComponent(index, MovementManager.getComponentType());
            if (movement != null && movement.getSettings() != null && crash.saved() != null) {
                movement.getSettings().baseSpeed = crash.saved().baseSpeed;
                movement.getSettings().jumpForce = crash.saved().jumpForce;
                movement.update(player.getPacketHandler());
            }
            try { AnimationUtils.stopAnimation(self, AnimationSlot.Action, true, commands); }
            catch (RuntimeException ignored) { }
        }
    }
    /** 0.2.8: the same F press that got you off must not put you straight back on. */
    static final long REMOUNT_GRACE_NANOS = 600_000_000L;
    static final java.util.Map<UUID, Long> RECENT_DISMOUNTS = new java.util.concurrent.ConcurrentHashMap<>();

    /** Delay after PogoStop starts before the looping rest pose takes over (Stop clip is 42 frames). */
    static final long REST_ANIM_DELAY_NANOS = 700_000_000L;
    /** Same for PogoStopCrouch (20 frames). */
    static final long REST_CROUCH_ANIM_DELAY_NANOS = 330_000_000L;

    /** Blocks of clear air needed under the rider before W/S can flip the pogo. */
    static final int FLIP_HEIGHT = 15;   // 0.3.5: was 20 (0.3.4) / 4

    /** True when the FLIP_HEIGHT blocks below the rider's feet are all empty (and loaded). */
    private static boolean highAboveGround(World world, Vector3d feet) {
        if (world == null || feet == null) return false;
        var blocks = new com.hypixel.hytale.server.core.universe.world.accessor.SectionReader(world.getChunkStore());
        int x = (int) Math.floor(feet.x);
        int z = (int) Math.floor(feet.z);
        // The rider stands on a pogo ~1 block tall; start under the pogo tip.
        int top = (int) Math.floor(feet.y) - 1;
        for (int y = top; y > top - FLIP_HEIGHT; y--) {
            // 0.3.14: above the top of the world (no cap on bounce height now) is always air.
            if (y >= com.hypixel.hytale.math.util.ChunkUtil.HEIGHT) continue;
            if (!blocks.hasStorageInMemory(x, y, z)) return false;
            if (blocks.getBlock(x, y, z)
                != com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType.EMPTY_ID) return false;
        }
        return true;
    }

    /** 0.3.25: each player's flip style (PogoFlipSpin.SMOOTH by default), set with /pogoflipstyle. */
    static final java.util.Map<UUID, Integer> FLIP_STYLES = new java.util.concurrent.ConcurrentHashMap<>();

    /** 0.3.47: set and save a player's flip style (menu dropdown and /pogoflipstyle). */
    static void setFlipStyle(Ref<EntityStore> ref, ComponentAccessor<EntityStore> access, UUID player, int style) {
        FLIP_STYLES.put(player, style);
        var type = PogoPlayerData.getComponentType();
        PogoPlayerData data = type == null || ref == null ? null : access.getComponent(ref, type);
        if (data != null) data.setFlipStyle(style);
    }

    static int flipStyle(UUID player) {
        Integer style = player == null ? null : FLIP_STYLES.get(player);
        return style == null ? PogoFlipSpin.SMOOTH : style;
    }

    /** 0.2.8: high in the air W/S drive a flip spin (PogoFlipSpin). 0.3.25: A/D too (side flips).
     *  Only one axis can flip at a time: whichever is further over is the flip, and the other
     *  stays a normal lean (up to MAX_TILT). Everywhere else the normal tilt rules apply. */
    private static PogoTiltControl.Angles tiltStep(PogoRide state, PogoTiltControl.Angles angles,
                                                   double x, double z, boolean grounded,
                                                   boolean flipAllowed, float dt) {
        if (!flipAllowed || grounded) {
            state.flipSpin.reset();
            state.rollSpin.reset();
            return PogoTiltControl.step(angles.pitch(), angles.roll(), x, z, 0f, grounded, false, dt);
        }
        int style = flipStyle(state.riderId);
        int forward = z < -1e-5 ? 1 : z > 1e-5 ? -1 : 0;   // W = +1 (pitch goes negative)
        int right = x > 1e-5 ? 1 : x < -1e-5 ? -1 : 0;     // D = +1 (roll goes negative)
        double pitch = state.flipSpin.step(angles.pitch(), forward, dt, style);
        double roll = state.rollSpin.step(angles.roll(), right, dt, style);
        double max = PogoTiltControl.MAX_TILT;
        double wp = Math.abs(Math.atan2(Math.sin(pitch), Math.cos(pitch)));
        double wr = Math.abs(Math.atan2(Math.sin(roll), Math.cos(roll)));
        if (wp >= wr) {
            if (wr > max) { roll = Math.signum(Math.atan2(Math.sin(roll), Math.cos(roll))) * max; state.rollSpin.reset(); }
        } else if (wp > max) {
            pitch = Math.signum(Math.atan2(Math.sin(pitch), Math.cos(pitch))) * max;
            state.flipSpin.reset();
        }
        return new PogoTiltControl.Angles((float) pitch, (float) roll);
    }

    public static final class FlipStyleCommand extends AbstractPlayerCommand {
        public FlipStyleCommand() {
            super("pogoflipstyle", "Cycle your flip style: Smooth / Manual / Momentum / Classic");
            requireNoPermission();   // 0.3.45: a per-player setting; plugin commands need a permission otherwise
        }
        @Override protected void execute(@Nonnull CommandContext context, @Nonnull Store<EntityStore> store,
            @Nonnull Ref<EntityStore> ref, @Nonnull PlayerRef player, @Nonnull World world) {
            int next = (flipStyle(player.getUuid()) + 1) % PogoFlipSpin.STYLE_NAMES.length;
            setFlipStyle(ref, store, player.getUuid(), next);
            PogoLog.log("[PogoJump] " + player.getUuid() + " flip style: " + PogoFlipSpin.STYLE_NAMES[next]);
            message(player, "Flip style: " + PogoFlipSpin.STYLE_NAMES[next]);
        }
    }

    /** 0.3.33 test: pick a pogo skin's sounds (and the snowman's snow). Using the same command again
     *  goes back to the plain pogo. The skin UI will replace these; they don't change the texture. */
    public static final class SkinCommand extends AbstractPlayerCommand {
        private final String skinId;
        private final String label;
        public SkinCommand(String name, String skinId, String label) {
            super(name, "Admin/test: equip the " + label + " pogo (again to go back to the default)");
            this.skinId = skinId;
            this.label = label;
            // 0.3.45: without this the command needs a permission node the player doesn't have,
            // so the server leaves it out of their command list ("Command not found!").
            requireNoPermission();
        }
        @Override protected void execute(@Nonnull CommandContext context, @Nonnull Store<EntityStore> store,
            @Nonnull Ref<EntityStore> ref, @Nonnull PlayerRef player, @Nonnull World world) {
            if (!PogoAdmin.check(player)) return;   // 0.4.17: admins only
            // 0.3.47: equips the real skin (texture, model, sounds, trail, light); test commands
            // unlock every skin so the score requirement doesn't block testing.
            PogoPlayerData data = store.getComponent(ref, PogoPlayerData.getComponentType());
            if (data == null) { message(player, "No pogo player data yet - try again in a moment."); return; }
            data.setUnlockAll(true);
            boolean on = !skinId.equals(data.getEquippedSkin().id());
            data.equipSkin(on ? skinId : PogoSkinRegistry.DEFAULT_SKIN_ID);
            PogoSounds.setTheme(player.getUuid(), data.getEquippedSkin().theme());
            PogoTrails.set(player.getUuid(), data.getTrail());   // 0.3.78
            PogoDrops.set(player.getUuid(), data.getDrop());     // 0.4.39
            PogoSounds.setSlots(player.getUuid(), data.getSoundSlots());   // 0.4.41
            PogoLight.setWhite(player.getUuid(), data.usesWhiteLight());   // 0.4.43
            PogoLog.log("[PogoJump] " + player.getUuid() + " skin: " + data.getEquippedSkin().id());
            message(player, on ? label + " pogo ON" + (PogoSounds.Theme.SNOWMAN == data.getEquippedSkin().theme()
                ? " - snow where you bounce (melts after " + PogoSnow.MELT_SECONDS + " s)." : ".")
                : "Back to the default pogo.");
        }
    }

    /** 0.3.47: /pogounlockall - every skin unlocked for you (testing), again to lock them by score. */
    /** 0.3.65: /pogo reset <player> - wipe a player's pogo progress (run twice to confirm).
     *  Anyone can reset themselves; resetting someone else needs the pogojump.admin permission (ops have it). */
    static com.hypixel.hytale.server.core.command.system.basecommands.AbstractCommandCollection pogoCommand() {
        var root = new com.hypixel.hytale.server.core.command.system.basecommands.AbstractCommandCollection("pogo", "PogoJump commands") { };
        root.requireNoPermission();
        root.addSubCommand(new ResetPlayerCommand());
        root.addSubCommand(new DummiesCommand());
        root.addSubCommand(new DebugLogCommand());   // 0.4.23
        root.addSubCommand(new BoostTimingCommand());   // 0.4.29
        return root;
    }

    /** 0.4.29: /pogo boosttiming [percent]: how forgiving the perfect bounce (boost) timing is, server-wide.
     *  100 = normal, up to 400 (4x the window, for laggy servers), 0 = no boosts at all. Admins only. */
    static final class BoostTimingCommand extends com.hypixel.hytale.server.core.command.system.basecommands.AbstractPlayerCommand {
        static final com.hypixel.hytale.server.core.command.system.arguments.types.SingleArgumentType<String> PERCENT =
            PogoArgs.choices("0", "50", "75", "100", "125", "150", "200", "300", "400");
        BoostTimingCommand() {
            super("boosttiming", "Show the boost (perfect bounce) timing window, server-wide (100% = normal)");
            requireNoPermission();
            addUsageVariant(new SetVariant());
        }
        @Override protected void execute(@javax.annotation.Nonnull com.hypixel.hytale.server.core.command.system.CommandContext context,
            @javax.annotation.Nonnull com.hypixel.hytale.component.Store<EntityStore> store,
            @javax.annotation.Nonnull Ref<EntityStore> ref, @javax.annotation.Nonnull PlayerRef player,
            @javax.annotation.Nonnull com.hypixel.hytale.server.core.universe.world.World world) {
            if (!PogoAdmin.check(player)) return;
            message(player, "Boost timing is " + PogoSettings.boostTiming + "% of normal. Change it with /pogo boosttiming <0-400>"
                + " (higher = easier, for laggy servers; 0 = no boosts).");
        }

        static final class SetVariant extends com.hypixel.hytale.server.core.command.system.basecommands.AbstractPlayerCommand {
            private final com.hypixel.hytale.server.core.command.system.arguments.system.RequiredArg<String> percent =
                withRequiredArg("percent", "0 to 400 (100 = normal, higher = easier)", PERCENT);
            SetVariant() { super("Set the boost (perfect bounce) timing window, 0-400% of normal"); requireNoPermission(); }
            @Override protected void execute(@javax.annotation.Nonnull com.hypixel.hytale.server.core.command.system.CommandContext context,
                @javax.annotation.Nonnull com.hypixel.hytale.component.Store<EntityStore> store,
                @javax.annotation.Nonnull Ref<EntityStore> ref, @javax.annotation.Nonnull PlayerRef player,
                @javax.annotation.Nonnull com.hypixel.hytale.server.core.universe.world.World world) {
                if (!PogoAdmin.check(player)) return;
                String text = percent.get(context).trim().replace("%", "");
                int p;
                try { p = Integer.parseInt(text); }
                catch (NumberFormatException ex) { message(player, "Give a whole number from 0 to 400, e.g. /pogo boosttiming 200."); return; }
                if (p < 0 || p > PogoSettings.BOOST_TIMING_MAX) { message(player, "Boost timing must be 0 to 400 (%)."); return; }
                PogoSettings.setBoostTiming(p);
                message(player, "Boost timing set to " + p + "% of normal" + (p == 0 ? " (no boosts)." : p > 100 ? " (easier)." : p < 100 ? " (harder)." : ".")
                    + " It's saved and applies to everyone straight away.");
                PogoLog.log("[PogoJump] " + player.getUsername() + " set boost timing to " + p + "% (settings saved)");
            }
        }
    }

    /** 0.4.23: /pogo debuglog turns the detailed log lines on or off (admins; off after a restart). */
    static final class DebugLogCommand extends com.hypixel.hytale.server.core.command.system.basecommands.AbstractPlayerCommand {
        DebugLogCommand() {
            super("debuglog", "Turn PogoJump's detailed log lines on or off (for bug reports; off again after a restart)");
            requireNoPermission();
        }
        @Override protected void execute(@javax.annotation.Nonnull com.hypixel.hytale.server.core.command.system.CommandContext context,
            @javax.annotation.Nonnull com.hypixel.hytale.component.Store<EntityStore> store,
            @javax.annotation.Nonnull Ref<EntityStore> ref, @javax.annotation.Nonnull PlayerRef player,
            @javax.annotation.Nonnull com.hypixel.hytale.server.core.universe.world.World world) {
            if (!PogoAdmin.check(player)) return;
            PogoLog.verbose = !PogoLog.verbose;
            PogoLog.log("[PogoJump] debug logging " + (PogoLog.verbose ? "ON" : "off") + " (by " + player.getUsername() + ")");
            player.sendMessage(com.hypixel.hytale.server.core.Message.raw("[PogoJump] Detailed debug logging is now "
                + (PogoLog.verbose ? "ON. Run /pogo debuglog again to turn it off." : "off.")));
        }
    }

    /** 0.3.76: /pogo dummies - adds 5 test players to every leaderboard (run again to remove them).
     *  Admins, or anyone when they're the only player online (singleplayer). */
    static final class DummiesCommand extends AbstractPlayerCommand {
        DummiesCommand() { super("dummies", "Add or remove 5 test players on every pogo leaderboard"); requireNoPermission(); }

        @Override protected void execute(@Nonnull CommandContext context, @Nonnull Store<EntityStore> store,
            @Nonnull Ref<EntityStore> ref, @Nonnull PlayerRef player, @Nonnull World world) {
            if (!PogoAdmin.is(player) && com.hypixel.hytale.server.core.universe.Universe.get().getPlayers().size() > 1) {
                message(player, "Only admins (pogojump.admin) can add test dummies on a server with other players.");
                return;
            }
            boolean added = PogoStats.toggleDummies(player.getUuid());
            message(player, added
                ? "Added 5 test dummies to every leaderboard (3 above you, 2 below). Run /pogo dummies again to remove them."
                : "Removed the test dummies from every leaderboard.");
        }
    }

    private static final java.util.Map<String, Long> RESET_ASKED = new java.util.concurrent.ConcurrentHashMap<>();

    /** 0.3.73: /pogo reset all | <stat> | <player>. Run twice within 15 s to confirm.
     *  all / a stat need pogojump.admin and back up stats.txt first; anyone can reset themselves. */
    static final class ResetPlayerCommand extends AbstractPlayerCommand {
        private final com.hypixel.hytale.server.core.command.system.arguments.system.RequiredArg<String> who =
            withRequiredArg("target", "all, a board (score, height, kills, distance, streak, launches) or a player name",
                com.hypixel.hytale.server.core.command.system.arguments.types.ArgTypes.STRING);
        ResetPlayerCommand() { super("reset", "Reset pogo data: all, one leaderboard, or one player"); requireNoPermission(); }

        private static boolean confirm(PlayerRef player, String key, String warning) {
            Long asked = RESET_ASKED.get(key);
            long now = System.nanoTime();
            if (asked == null || now - asked > 15_000_000_000L) {
                RESET_ASKED.put(key, now);
                message(player, warning);
                return false;
            }
            RESET_ASKED.remove(key);
            return true;
        }

        @Override protected void execute(@Nonnull CommandContext context, @Nonnull Store<EntityStore> store,
            @Nonnull Ref<EntityStore> ref, @Nonnull PlayerRef player, @Nonnull World world) {
            String arg = who.get(context).trim();
            boolean admin = PogoAdmin.is(player);   // 0.4.17: + singleplayer owner
            if (arg.equalsIgnoreCase("all") || PogoStats.Stat.of(arg) != null) {
                if (!admin) { message(player, "Only admins (pogojump.admin) can reset leaderboards."); return; }
                PogoStats.Stat stat = PogoStats.Stat.of(arg);
                String what = stat == null ? "EVERY pogo leaderboard (all players, all stats)" : "the " + stat.label + " leaderboard";
                String cmdText = "/pogo reset " + (stat == null ? "all" : stat.id);
                if (!confirm(player, player.getUuid() + ">" + arg.toLowerCase(java.util.Locale.ROOT),
                    "This wipes " + what + ". A backup of stats.txt is saved first. Run " + cmdText + " again within 15 s to confirm.")) return;
                String backup = stat == null ? PogoStats.resetAll() : PogoStats.resetStat(stat);
                message(player, "Wiped " + what + "." + (backup != null ? " Backup: " + backup + " (in the PogoJump data folder)." : ""));
                PogoLog.log("[PogoJump] " + player.getUsername() + " reset " + what + (backup != null ? ", backup " + backup : ""));
                return;
            }
            PlayerRef target = null;
            for (PlayerRef p : com.hypixel.hytale.server.core.universe.Universe.get().getPlayers())
                if (p.getUsername().equalsIgnoreCase(arg)) { target = p; break; }
            if (target == null) { message(player, "No online player called " + arg + ". (Use all, or a board: score, height, kills, distance, streak, launches.)"); return; }
            boolean self = target.getUuid().equals(player.getUuid());
            if (!self && !admin) {
                message(player, "You can only reset your own pogo progress (/pogo reset " + player.getUsername() + ").");
                return;
            }
            if (!confirm(player, player.getUuid() + ">" + target.getUuid(),
                "This wipes " + target.getUsername() + "'s pogo high score, best height, coins, bought skins, colours and leaderboard entries. "
                    + "Run /pogo reset " + target.getUsername() + " again within 15 s to confirm.")) return;
            Ref<EntityStore> targetRef = target.getReference();
            if (targetRef == null || !targetRef.isValid()) { message(player, target.getUsername() + " isn't in a world right now."); return; }
            PlayerRef t = target;
            PogoStats.resetPlayer(t.getUuid());
            Runnable reset = () -> {
                if (!targetRef.isValid()) return;
                PogoPlayerData data = targetRef.getStore().getComponent(targetRef, PogoPlayerData.getComponentType());
                if (data == null) return;
                data.resetProgress();
                PogoSounds.setTheme(t.getUuid(), data.getEquippedSkin().theme());
                message(t, "Your pogo progress was reset: high score, best height, coins, skins, colours and leaderboard entries.");
                PogoLog.log("[PogoJump] " + player.getUsername() + " reset " + t.getUsername() + "'s pogo progress");
            };
            World targetWorld = targetRef.getStore().getExternalData().getWorld();
            if (targetWorld == world) reset.run(); else targetWorld.execute(reset);
            if (!self) message(player, "Reset " + target.getUsername() + "'s pogo progress.");
        }
    }

    public static final class UnlockAllCommand extends AbstractPlayerCommand {
        public UnlockAllCommand() { super("pogounlockall", "Admin/test: unlock every pogo skin and trail for you (again to undo)"); requireNoPermission(); }
        @Override protected void execute(@Nonnull CommandContext context, @Nonnull Store<EntityStore> store,
            @Nonnull Ref<EntityStore> ref, @Nonnull PlayerRef player, @Nonnull World world) {
            if (!PogoAdmin.check(player)) return;   // 0.4.17: admins only
            PogoPlayerData data = store.getComponent(ref, PogoPlayerData.getComponentType());
            if (data == null) return;
            data.setUnlockAll(!data.isUnlockAll());
            message(player, data.isUnlockAll() ? "All pogo skins unlocked (test)." : "Skins unlock by score again.");
        }
    }

    /** Integrate camera-relative movement, keep the tilt after key release, and avoid
     * sending a new teleport until the client acknowledges the previous one. */
    private static void updateWasdTilt(PogoRide state, InputTrace.Frame frame, float dt,
                                       Ref<EntityStore> rider, TransformComponent body, HeadRotation head,
                                       CommandBuffer<EntityStore> commands, boolean launchedThisTick,
                                       boolean flipAllowed, boolean atRest) {
        if (frame == null || head == null || !frame.groundKnown()) return;
        if (System.nanoTime() < state.skipTiltUntil) return;   // 0.3.4: step-up teleport in flight
        state.prevBodyPos = state.lastBodyPos;
        state.prevBodyAt = state.lastBodyAt;
        state.lastBodyPos = new Vector3d(body.getPosition());
        state.lastBodyAt = System.nanoTime();
        // 0.4.20: platform areas (marked by map makers): stay upright, WASD moves you in the air.
        PogoPlatforms.Area platform = PogoPlatforms.at(rider.getStore().getExternalData().getWorld().getName(), body.getPosition());
        String platformName = platform == null ? null : platform.name();
        if (!java.util.Objects.equals(platformName, state.platformArea)) {
            PogoLog.log("[PogoJump] " + state.riderId + (platformName != null ? " platform mode ON (" + platformName + ")" : " platform mode off"));
            state.platformArea = platformName;
            state.platformPushAt = 0;
        }
        // 0.3.10: keep a short history for the CALM horizontal lead; a launch starts a new flight.
        if (launchedThisTick || frame.grounded()) state.histCount = 0;
        state.histHead = (state.histHead + 1) % state.histAt.length;
        state.histAt[state.histHead] = state.lastBodyAt;
        state.histX[state.histHead] = state.lastBodyPos.x;
        state.histZ[state.histHead] = state.lastBodyPos.z;
        state.histCount = Math.min(state.histCount + 1, state.histAt.length);
        Rotation3f actual = body.getRotation();
        Rotation3f previous = state.desiredBodyRotation != null
            ? state.desiredBodyRotation : new Rotation3f(0f, state.rideYaw, 0f);
        // A press and release may both arrive before the next world tick. Replay
        // those completed, previously unconsumed direction segments before the held input.
        // 0.2.5: no tilting while the pogo is at rest; it eases back upright instead.
        boolean sprint = state.lastShift && !atRest && state.platformArea == null;   // 0.4.20: no sprint in platform areas
        boolean hasInput = !atRest && (sprint || !frame.pulses().isEmpty()
            || PogoTiltControl.hasInput(frame.localX(), frame.localZ()));
        if (hasInput) state.wasdTiltActive = true;
        PogoTiltControl.Angles angles = new PogoTiltControl.Angles(previous.pitch(), previous.roll());
        if (state.platformArea != null && !atRest) {
            // 0.4.20 platform mode: no tilting or flips; the pogo eases upright so every landing
            // bounces straight up. WASD moves you through the air instead (platformPush).
            state.flipSpin.reset();
            state.rollSpin.reset();
            angles = PogoTiltControl.easeTo(angles.pitch(), angles.roll(), 0f, 0f, dt);
        } else if (sprint) {
            // 0.3.0 sprint mode: no WASD tilting. The pogo faces the camera, and W only adds a
            // small fixed forward lean. Each bounce goes where you are looking.
            state.flipSpin.reset();
            state.rollSpin.reset();
            boolean w = frame.localZ() < -1e-5;
            for (InputTrace.TiltPulse pulse : frame.pulses()) w |= pulse.z() < -1e-5;
            angles = PogoTiltControl.easeTo(angles.pitch(), angles.roll(),
                w ? -(float) SPRINT_TILT : 0f, 0f, dt);
        } else if (atRest) {
            state.flipSpin.reset();
            state.rollSpin.reset();
            angles = PogoTiltControl.settleUpright(angles.pitch(), angles.roll(), dt);
        } else {
            boolean flips = flipAllowed && !state.stompMode;   // 0.3.30: no flips in stomp mode
            for (InputTrace.TiltPulse pulse : frame.pulses()) {
                angles = tiltStep(state, angles, pulse.x(), pulse.z(), pulse.grounded(),
                    flips && !pulse.grounded(), pulse.seconds());
            }
            angles = tiltStep(state, angles, frame.localX(), frame.localZ(), frame.grounded(), flips, dt);
            if (state.stompMode) {
                // 0.3.30: WASD steers you in stomp mode, so the lean stays small (max 30 degrees).
                double p = Math.atan2(Math.sin(angles.pitch()), Math.cos(angles.pitch()));
                double rr = Math.atan2(Math.sin(angles.roll()), Math.cos(angles.roll()));
                double mag = Math.hypot(p, rr);
                if (mag > PogoStunts.STOMP_MAX_TILT) {
                    double k = PogoStunts.STOMP_MAX_TILT / mag;
                    angles = new PogoTiltControl.Angles((float) (p * k), (float) (rr * k));
                }
            }
        }
        // Free native camera: aim WASD tilt relative to the current view, but do not
        // force the camera or send yaw-only corrections while the keys are released.
        state.rideYaw = hasInput ? head.getRotation().yaw() : actual.yaw();
        // 0.3.29 wall assist: in the air with no WASD held, next to a tall wall, ease the pogo to
        // lean away from it (foot toward the wall), ready for a wall kick. Never during a flip.
        // 0.4.20: in a chimney the help also works while you hold WASD: next to one of the chimney
        // walls it leans you away from it whatever you press, so you can zig-zag up sideways.
        // Everywhere else, holding WASD still turns the help off.
        boolean steering = !frame.pulses().isEmpty() || PogoTiltControl.hasInput(frame.localX(), frame.localZ());
        if (!frame.grounded() && !atRest && !launchedThisTick && !state.stompMode && state.platformArea == null
            && Math.abs(angleGap(angles.pitch(), 0f)) <= PogoTiltControl.MAX_TILT + 0.1
            && Math.abs(angleGap(angles.roll(), 0f)) <= PogoTiltControl.MAX_TILT + 0.1) {
            BoundingBox bb = commands.getComponent(rider, BoundingBox.getComponentType());
            // 0.4.20: in a tube, the walls across the way you're steering are the chimney (A/D = the walls
            // to your sides, W/S = in front and behind). No keys: nearest wall, as everywhere else.
            int preferAxis = -1;
            double ix = frame.localX(), iz = frame.localZ();
            if (!PogoTiltControl.hasInput(ix, iz) && !frame.pulses().isEmpty()) {
                InputTrace.TiltPulse last = frame.pulses().get(frame.pulses().size() - 1);
                ix = last.x(); iz = last.z();
            }
            if (steering && PogoTiltControl.hasInput(ix, iz)) {
                double cy = Math.cos(state.rideYaw), sy = Math.sin(state.rideYaw);
                double wx = ix * cy + iz * sy, wz = -ix * sy + iz * cy;   // same turn as the lean (W = -sin, -cos)
                preferAxis = Math.abs(wx) >= Math.abs(wz) ? 0 : 1;
            }
            double[] away = PogoStunts.assistAway(rider.getStore().getExternalData().getWorld(),
                body.getPosition(), bb == null ? null : bb.getBoundingBox(), preferAxis);
            if (away != null && steering && away[2] < 0.5) away = null;   // normal wall + WASD: you steer
            if (away != null && steering) angles = new PogoTiltControl.Angles(previous.pitch(), previous.roll());   // chimney wins over WASD
            if (away != null) {
                float[] t = PogoStunts.leanToward(away[0], away[1], state.rideYaw, PogoStunts.ASSIST_ANGLE);
                double dp = Math.atan2(Math.sin(t[0] - angles.pitch()), Math.cos(t[0] - angles.pitch()));
                double dr = Math.atan2(Math.sin(t[1] - angles.roll()), Math.cos(t[1] - angles.roll()));
                double dist = Math.hypot(dp, dr), step = PogoStunts.ASSIST_SPEED * Math.min(dt, 0.1f);
                angles = dist <= step ? new PogoTiltControl.Angles(t[0], t[1])
                    : new PogoTiltControl.Angles((float) (angles.pitch() + dp / dist * step),
                                                 (float) (angles.roll() + dr / dist * step));
                state.wasdTiltActive = true;
            }
        }
        Rotation3f target = new Rotation3f(angles.pitch(), state.rideYaw, angles.roll());
        state.crownLean = target;   // 0.3.91: the real lean, before the pose mode resets "target" to upright
        state.desiredBodyRotation = target;

        // 0.3.22: leaning up to 40 degrees is an animation pose on the ServerAction slot (DEL's test:
        // A poses on ServerAction stay leaned through every bounce). The body itself stays upright,
        // so no tilt teleports (no stutter). Flips past the pose range still use teleports.
        if (LEAN_MODE == 0) {
            String clip = leanClip(target);
            String want = clip;
            // 0.3.23 safety net: the body itself must stay upright here. If anything tilted it (a
            // teleport we didn't make, an old tilt that never got undone), put it back upright now.
            Rotation3f bodyRot = body.getRotation();
            boolean tilted = Math.abs(angleGap(bodyRot.pitch(), 0f)) > Math.toRadians(2.0)
                || Math.abs(angleGap(bodyRot.roll(), 0f)) > Math.toRadians(2.0);
            long nowFix = System.nanoTime();
            if (nowFix - state.leanFixWindow > 10_000_000_000L) { state.leanFixWindow = nowFix; state.leanFixCount = 0; }
            // Guard: if the game keeps reporting a tilted body no matter what, stop correcting
            // (each correction is a teleport) after 5 tries in 10 s, and say so in the log.
            boolean fix = tilted && state.leanFixCount < 5 && !teleportPending(rider, commands)
                && nowFix - state.leanFixAt > 300_000_000L
                && nowFix - state.lastTiltSentAt > 300_000_000L;
            leanDebug(state, target, body, fix);
            if (fix) {
                state.leanFixAt = nowFix;
                if (++state.leanFixCount == 5)
                    PogoLog.log("[PogoLean] " + state.riderId + " 5 corrections in 10 s: pausing auto-fix");
                state.lastSentTilt = null;   // forces the upright teleport below
            }
            if (!want.equals(state.leanClip)) {
                try {
                    AnimationUtils.playAnimation(rider, AnimationSlot.ServerAction, null, want, true, commands);
                    state.leanClip = want;
                } catch (RuntimeException e) {
                    diag(state, "lean animation failed: " + e);
                }
            }
            target = new Rotation3f(0f, target.yaw(), 0f);
        }

        if (launchedThisTick || teleportPending(rider, commands)) return;
        // Don't continually correct position on idle frames just because the client
        // locally changed its body orientation. Send a new rotation when the target changes.
        Rotation3f sent = state.lastSentTilt;
        // 0.3.5: each tilt update is a teleport that also resets the client's position to the
        // server's (slightly older) copy, which shows as camera stutter. Send fewer of them:
        // turning the camera alone never sends one, and at most one per TILT_SEND_GAP_NANOS.
        if (sent != null && !PogoTiltControl.differs(sent.pitch(), target.yaw(), sent.roll(),
            target.pitch(), target.yaw(), target.roll())) {
            if (state.rotationOnly) body.setRotation(target);
            return;
        }
        long nowSend = System.nanoTime();
        // 0.3.8: rider motion from the last two body positions (blocks per second).
        Vector3d motion = null;
        if (state.prevBodyPos != null && state.prevBodyAt != 0 && state.lastBodyPos != null) {
            double since = (state.lastBodyAt - state.prevBodyAt) / 1e9;
            if (since > 0 && since < 0.25) motion = new Vector3d(state.lastBodyPos).sub(state.prevBodyPos).div(since);
        }
        boolean nearGround = !sprint && !flipAllowed;
        int mode = SYNC_MODE;
        long gap = sprint || (nearGround && mode == 0) ? TILT_SEND_GAP_NANOS : NORMAL_TILT_GAP_NANOS;
        if (nearGround && mode == 1 && motion != null && Math.abs(motion.y) > CALM_VERTICAL_SPEED) return;
        // 0.3.17: every tilt update also puts you back where the server last saw you, which is
        // behind you by (speed x delay). At very high speed (DEL: falling at 129 blocks/s above
        // the world) each update yanked you back up several blocks, so you floated or even rose.
        // Above FAST_NO_TILT_SPEED no tilt updates are sent (not in sprint, which leans little).
        if (!sprint && motion != null && motion.length() > FAST_NO_TILT_SPEED) return;
        // 0.3.11: CALM waits for a real change (CALM_MIN_STEP), or for the tilt to stop moving.
        Rotation3f before = state.prevTiltTarget;
        state.prevTiltTarget = target;
        if (nearGround && mode == 1 && sent != null) {
            double change = Math.toDegrees(Math.max(angleGap(sent.pitch(), target.pitch()),
                angleGap(sent.roll(), target.roll())));
            boolean settled = before != null && Math.max(angleGap(before.pitch(), target.pitch()),
                angleGap(before.roll(), target.roll())) < Math.toRadians(0.1);
            if (change < CALM_MIN_STEP && !settled) return;
        }
        if (sent != null && nowSend - state.lastTiltSentAt < gap) return;
        state.lastTiltSentAt = nowSend;

        if (state.rotationOnly) {
            // Experimental owner update: no position and no teleport acknowledgement.
            // Vanilla only sends this update to other players; local acceptance needs testing.
            PlayerRef player = commands.getComponent(rider, PlayerRef.getComponentType());
            NetworkId id = commands.getComponent(rider, NetworkId.getComponentType());
            if (player == null || id == null) return;
            body.setRotation(target);
            TransformUpdate rotation = new TransformUpdate(new ModelTransform(null,
                new Direction(target.yaw(), target.pitch(), target.roll()), null));
            EntityUpdate update = new EntityUpdate(id.getId(), new ComponentUpdateType[0],
                new ComponentUpdate[] { rotation });
            player.getPacketHandler().writeNoCache(new EntityUpdates(new int[0], new EntityUpdate[] { update }));
        } else {
            Rotation3f h = head.getRotation();
            // 0.3.5: lead the position by the rider's recent motion so the snap-back is smaller.
            Vector3d at = new Vector3d(body.getPosition());
            double lead = sprint || (nearGround && mode == 0) ? TILT_POSITION_LEAD : NORMAL_POSITION_LEAD;
            if (lead > 0 && motion != null && motion.length() < 80) at.add(new Vector3d(motion).mul(lead));
            // 0.3.11: the 0.3.10 CALM sideways lead is gone: each teleport moved you ahead, the
            // next one led from there again, and it added up into big jumps.
            Teleport tilt = Teleport.createExact(at, target,
                new Rotation3f(h.pitch(), h.yaw(), h.roll()));
            tilt.withoutVelocityReset();
            commands.addComponent(rider, Teleport.getComponentType(), tilt);
        }
        state.lastSentTilt = new Rotation3f(target.pitch(), target.yaw(), target.roll());
    }

    /** Preserve every original model property, add one attachment and extend the model's hitbox.
     * Never mutate the shared asset or its cached protocol packet. The native tracker replicates
     * the new ModelComponent to other viewers, including players who arrive later. */
    private static Model createRideModel(Model original, PlayerSkin skin, UUID playerId,
                                         PogoSkinRegistry.Skin look) {
        Box box = original.getBoundingBox().clone();
        box.getMin().y -= FOOT_OFFSET;
        // 0.3.47: the skin's own pogo (snowman/gingerbread use the model with buttons/gumdrops).
        String rideModel = look == null ? ATTACHMENT_MODEL : look.rideModelPath();
        String texture = look == null ? ATTACHMENT_TEXTURE : look.texture();
        ModelAttachment pogo = new ModelAttachment(rideModel, texture, null, null, 1.0);
        return PogoRideSkin.build(original, skin, playerId, box, pogo,
            trailFor(playerId), PogoCrown.crownFor(playerId) == null ? null
                : PogoCrown.attachment(PogoCrown.crownFor(playerId)));   // 0.3.95: rigid crown on the head bone
    }

    /** 0.3.54: coins. Each award plays the retro coin sound (only the rider hears it). */
    /** 0.3.58: 2 per bounce with a flip in it, 1 per new 10 blocks of best height, 5 for a new best score.
     *  Stomps (PogoStunts): 5 per hostile mob killed, 2 per 10+ block launch of a player / friendly mob. */
    static final int COINS_FLIP = 2, COINS_RECORD = 5, COINS_PER_HEIGHT = 1, HEIGHT_STEP = 10;   // stomp coins: PogoStunts

    static void award(Ref<EntityStore> rider, ComponentAccessor<EntityStore> access, int amount, String why) {
        award(rider, access, amount, why, 0);
    }

    /** soundDelayMs (0.3.64): stomp coins play their sound a moment later, so it isn't lost under the
     *  squeak, squash and rebound boing that all play on the same tick. */
    static void award(Ref<EntityStore> rider, ComponentAccessor<EntityStore> access, int amount, String why, int soundDelayMs) {
        if (amount <= 0 || rider == null || !rider.isValid()) return;
        var dataType = PogoPlayerData.getComponentType();
        if (dataType == null) return;
        PogoPlayerData data = access.getComponent(rider, dataType);
        if (data == null) return;
        int before = data.getCoins();
        data.addCoins(amount);
        PlayerRef player = access.getComponent(rider, PlayerRef.getComponentType());
        if (player != null) {   // 0.3.75: Coins Earned board (first time: count the coins already held)
            if (PogoStats.get(player.getUuid(), PogoStats.Stat.COINS) == 0 && before > 0)
                PogoStats.add(player.getUuid(), player.getUsername(), PogoStats.Stat.COINS, before);
            PogoStats.add(player.getUuid(), player.getUsername(), PogoStats.Stat.COINS, amount);
        }
        if (player != null && soundDelayMs <= 0) PogoSounds.coin(player);
        else if (player != null) {
            // 0.3.68: played by the rider's own ride tick (the timer thread in 0.3.64 never got heard).
            PENDING_COIN_SOUND.put(player.getUuid(), new PendingCoin(player, System.nanoTime() + soundDelayMs * 1_000_000L));
        }
        PogoLog.log("[PogoJump] +" + amount + " coin(s) (" + why + "), now " + data.getCoins());
    }

    /** 0.3.57: going higher than ever before pays 1 coin for every new 10 blocks of height. */
    private static void heightCoins(Ref<EntityStore> rider, PogoRide state, ComponentAccessor<EntityStore> access) {
        var dataType = PogoPlayerData.getComponentType();
        PogoPlayerData data = dataType == null ? null : access.getComponent(rider, dataType);
        if (data == null) return;
        int h = (int) Math.floor(state.scoreTracker.maxHeight());
        if (h > state.statHeight) {   // 0.3.73 leaderboard
            state.statHeight = h;
            PlayerRef hp = access.getComponent(rider, PlayerRef.getComponentType());
            PogoStats.best(state.riderId, hp == null ? null : hp.getUsername(), PogoStats.Stat.HEIGHT, h, false);
        }
        int best = data.getBestHeight();
        if (h <= best) return;
        int steps = h / HEIGHT_STEP - best / HEIGHT_STEP;
        data.setBestHeight(h);
        if (steps > 0) award(rider, access, COINS_PER_HEIGHT * steps, "new best height " + h + " blocks");
    }

    /** 0.3.73: who is on a pogo right now (last ride tick), for pogo-only record announcements. */
    private static final java.util.Map<UUID, Long> RIDERS_SEEN = new java.util.concurrent.ConcurrentHashMap<>();

    static boolean isRidingNow(UUID id) {
        Long t = id == null ? null : RIDERS_SEEN.get(id);
        return t != null && System.nanoTime() - t < 1_500_000_000L;
    }

    /** 0.3.73: every ride tick: distance, kills and launches for the leaderboard. */
    private static void statsTick(PogoRide state, Ref<EntityStore> self, TransformComponent body,
                                  PlayerRef player, CommandBuffer<EntityStore> commands) {
        long now = System.nanoTime();
        UUID id = state.riderId;
        RIDERS_SEEN.put(id, now);
        String name = player.getUsername();
        if (!state.statsSeeded) {   // records from before the leaderboard existed
            state.statsSeeded = true;
            PogoPlayerData data = commands.getComponent(self, PogoPlayerData.getComponentType());
            if (data != null) {
                PogoStats.best(id, name, PogoStats.Stat.SCORE, data.getHighScore(), true);
                PogoStats.best(id, name, PogoStats.Stat.HEIGHT, data.getBestHeight(), true);
            }
            state.distFlushAt = now + 5_000_000_000L;
        }
        if (body != null) {
            Vector3d p = body.getPosition();
            if (state.distLast != null) {
                double d = Math.hypot(p.x - state.distLast.x, p.z - state.distLast.z);
                if (d < 3.0) state.distAcc += d;   // bigger jumps are teleports
            }
            state.distLast = new Vector3d(p);
        }
        if (now >= state.distFlushAt) {
            state.distFlushAt = now + 5_000_000_000L;
            long whole = (long) state.distAcc;
            if (whole > 0) { state.distAcc -= whole; PogoStats.add(id, name, PogoStats.Stat.DISTANCE, whole); }
        }
        int kills = state.stunts.takeKills();
        if (kills > 0) PogoStats.add(id, name, PogoStats.Stat.KILLS, kills);
        int launches = state.stunts.takeLaunches();
        if (launches > 0) PogoStats.add(id, name, PogoStats.Stat.LAUNCHES, launches);
    }

    record PendingCoin(PlayerRef player, long dueAt) {}
    static final java.util.Map<UUID, PendingCoin> PENDING_COIN_SOUND = new java.util.concurrent.ConcurrentHashMap<>();

    /** 0.3.68: a delayed coin sound that's due now. */
    static void playPendingCoin(UUID id) {
        PendingCoin c = PENDING_COIN_SOUND.get(id);
        if (c == null || System.nanoTime() < c.dueAt()) return;
        PENDING_COIN_SOUND.remove(id);
        PogoSounds.coin(c.player());
        PogoLog.log("[PogoJump] " + id + " coin sound (stomp)");
    }

    /** 0.3.47 (Mox): bank the live score; a new best is saved and plays the record sound. */
    private static void finishScore(Ref<EntityStore> rider, PogoRide state,
                                    ComponentAccessor<EntityStore> access, String reason) {
        if (!state.scoreTracker.isActive()) return;
        int score = state.scoreTracker.finish();
        var dataType = PogoPlayerData.getComponentType();
        if (dataType == null) return;
        PogoPlayerData data = access.getComponent(rider, dataType);
        if (data == null) return;
        boolean record = data.recordScore(score);
        state.finishedScore = score;
        state.scoreFinishedAt = System.nanoTime();
        state.finishedNewRecord = record;
        PlayerRef player = access.getComponent(rider, PlayerRef.getComponentType());
        if (player != null && score > 0) {
            message(player, "Score: " + score + (record ? " - new high score!" : " | Best: " + data.getHighScore()));
            if (record) PogoSounds.recordBroken(player);
        }
        if (record && score > 0) award(rider, access, COINS_RECORD, "new record");
        if (score > 0) PogoStats.best(state.riderId, player == null ? null : player.getUsername(),
            PogoStats.Stat.SCORE, score, false);   // 0.3.73 leaderboard
        PogoLog.log("[PogoJump] score series ended (" + reason + "): " + score + (record ? " NEW BEST" : ""));
    }

    /** 0.3.47: Skins tab "Equip". The ride and placed pogo update on the next tick (refreshTrail). */
    static boolean equipSkin(Ref<EntityStore> rider, Store<EntityStore> store,
                             ComponentType<EntityStore, PogoRide> type,
                             PogoRide expectedRide, String skinId) {
        PogoPlayerData data = store.getComponent(rider, PogoPlayerData.getComponentType());
        if (data == null || !data.equipSkin(skinId)) return false;
        PlayerRef player = store.getComponent(rider, PlayerRef.getComponentType());
        if (player != null) PogoSounds.setTheme(player.getUuid(), data.getEquippedSkin().theme());
        if (player != null) PogoTrails.set(player.getUuid(), data.getTrail());   // 0.3.78 festive skin trail
        if (player != null) PogoDrops.set(player.getUuid(), data.getDrop());     // 0.4.39 and its drop
        if (player != null) PogoSounds.setSlots(player.getUuid(), data.getSoundSlots());   // 0.4.41 and its sounds
        if (player != null) PogoLight.setWhite(player.getUuid(), data.usesWhiteLight());   // 0.4.43
        return true;
    }

    /** 0.3.47: Customize tab "Apply Colors" / "Reset" (null = back to red/grey/amber). */
    static boolean equipColors(Ref<EntityStore> rider, Store<EntityStore> store,
                               ComponentType<EntityStore, PogoRide> type,
                               PogoRide expectedRide, PogoColors colors) {
        PogoPlayerData data = store.getComponent(rider, PogoPlayerData.getComponentType());
        if (data == null || !data.canCustomize()) return false;
        data.setCustomColors(colors);
        return true;
    }

    static volatile ComponentType<EntityStore, PogoRide> RIDE_TYPE;
    static volatile InputTrace RIDE_TRACE;

    /** 0.3.49: knock a rider off their pogo (a wipeout), e.g. when they're out of the ice arena.
     *  Returns true if they were riding. */
    static boolean forceOff(Ref<EntityStore> rider, CommandBuffer<EntityStore> commands) {
        var type = RIDE_TYPE;
        if (type == null || rider == null || !rider.isValid()) return false;
        PogoRide state = commands.getComponent(rider, type);
        if (state == null || !state.playerSide) return false;
        PlayerRef player = commands.getComponent(rider, PlayerRef.getComponentType());
        if (player == null) return false;
        Ref<EntityStore> other = state.other;
        crash(rider, state, type, RIDE_TRACE, commands, player);
        commands.removeComponent(rider, type);
        if (other != null && other.isValid() && commands.getComponent(other, type) != null)
            commands.removeComponent(other, type);
        return true;
    }

    /** 0.3.50: get off cleanly (no wipeout, no prop left behind) and put the pogo back in the
     *  player's inventory, e.g. when they're knocked out of the ice arena. Returns true if they were riding. */
    static boolean pocket(Ref<EntityStore> rider, CommandBuffer<EntityStore> commands) {
        var type = RIDE_TYPE;
        if (type == null || rider == null || !rider.isValid()) return false;
        PogoRide state = commands.getComponent(rider, type);
        if (state == null || !state.playerSide) return false;
        PlayerRef player = commands.getComponent(rider, PlayerRef.getComponentType());
        if (player == null) return false;
        RECENT_DISMOUNTS.put(state.riderId, System.nanoTime());
        finishScore(rider, state, commands, "ice arena");
        Ref<EntityStore> prop = state.other;
        detach(rider, state, type, RIDE_TRACE, commands);
        commands.removeComponent(rider, type);
        if (prop != null && prop.isValid() && prop.getStore() == rider.getStore()) {
            if (commands.getComponent(prop, type) != null) commands.removeComponent(prop, type);
            PogoBreakSystems.forgetCracks(prop);
            commands.removeEntity(prop, com.hypixel.hytale.component.RemoveReason.REMOVE);
        }
        ItemStack item = new ItemStack(heldItemFor(rider, commands), 1);   // 0.3.55: in your skin
        boolean stored = false;
        var hotbar = commands.getComponent(rider, InventoryComponent.Hotbar.getComponentType());
        if (hotbar != null) stored = hotbar.getInventory().addItemStack(item).succeeded();
        if (!stored) {
            var storage = commands.getComponent(rider, InventoryComponent.Storage.getComponentType());
            if (storage != null) stored = storage.getInventory().addItemStack(item).succeeded();
        }
        if (!stored) PogoReturns.add(player.getUuid());   // full inventory: comes back on the next check
        PogoLog.log("[PogoJump] " + player.getUuid() + " pogo pocketed (ice arena), stored=" + stored);
        return true;
    }

    /** 0.3.53: menu key while riding (0.3.60: middle click), from the network thread: open the pogo menu on the next world task. */
    static void openMenuFromTab(PlayerRef player) {
        var type = RIDE_TYPE;
        Ref<EntityStore> ref = player.getReference();
        if (type == null || ref == null || !ref.isValid()) return;
        Store<EntityStore> store = ref.getStore();
        World world = store.getExternalData().getWorld();
        if (world == null) return;
        world.execute(() -> {
            if (!ref.isValid()) return;
            PogoRide state = store.getComponent(ref, type);
            if (state == null || !state.playerSide || state.detached
                || System.nanoTime() - state.mountedAt <= DISMOUNT_GRACE_NANOS) return;
            PogoLeaderboardPage.openNow(player, ref, store, type, state);
        });
    }

    /** 0.3.55: the pogo item matching this player's look (skin or custom colours). */
    static String heldItemFor(Ref<EntityStore> player, ComponentAccessor<EntityStore> access) {
        String id = lookOf(player, access).heldItemId();
        return PogoSkinRegistry.itemExists(id) ? id : "PogoStick";
    }

    /** 0.3.55: every pogo item in the hotbar and storage becomes the player's current look.
     *  Returns how many were swapped. */
    static int matchPogoItems(Ref<EntityStore> player, ComponentAccessor<EntityStore> access) {
        String want = heldItemFor(player, access);
        int swapped = 0;
        var hotbar = access.getComponent(player, InventoryComponent.Hotbar.getComponentType());
        var storage = access.getComponent(player, InventoryComponent.Storage.getComponentType());
        for (var inv : new com.hypixel.hytale.server.core.inventory.container.ItemContainer[] {
                hotbar == null ? null : hotbar.getInventory(), storage == null ? null : storage.getInventory() }) {
            if (inv == null) continue;
            for (short i = 0; i < inv.getCapacity(); i++) {
                ItemStack stack = inv.getItemStack(i);
                if (ItemStack.isEmpty(stack) || !PogoSkinRegistry.isPogoItem(stack.getItemId())
                    || want.equals(stack.getItemId())) continue;
                if (inv.setItemStackForSlot(i, new ItemStack(want, stack.getQuantity()), false).succeeded()) swapped++;
            }
        }
        return swapped;
    }

    /** 0.3.71: put a pogo item (in the player's look) into their hotbar or storage, or queue it. */
    static void givePogo(Ref<EntityStore> player, CommandBuffer<EntityStore> commands) {
        if (player == null || !player.isValid()) return;
        PlayerRef playerRef = commands.getComponent(player, PlayerRef.getComponentType());
        ItemStack item = new ItemStack(heldItemFor(player, commands), 1);
        boolean stored = false;
        var hotbar = commands.getComponent(player, InventoryComponent.Hotbar.getComponentType());
        if (hotbar != null) stored = hotbar.getInventory().addItemStack(item).succeeded();
        if (!stored) {
            var storage = commands.getComponent(player, InventoryComponent.Storage.getComponentType());
            if (storage != null) stored = storage.getInventory().addItemStack(item).succeeded();
        }
        if (!stored && playerRef != null) PogoReturns.add(playerRef.getUuid());
        if (playerRef != null) message(playerRef, "Your pogo stick is back in your inventory.");
    }

    /** 0.3.47: the player's saved look (skin or custom colours). */
    /** 0.4.36: the pogo you ride: your team's colour in a team game, else your own look. */
    static PogoSkinRegistry.Skin rideLook(Ref<EntityStore> rider, ComponentAccessor<EntityStore> access, UUID id) {
        PogoSkinRegistry.Skin team = PogoIceArena.teamLook(id);
        return team != null ? team : lookOf(rider, access);
    }

    static PogoSkinRegistry.Skin lookOf(Ref<EntityStore> rider, ComponentAccessor<EntityStore> access) {
        var type = PogoPlayerData.getComponentType();
        PogoPlayerData data = type == null ? null : access.getComponent(rider, type);
        return PogoPlayerData.appearanceOrDefault(data);
    }

    /** 0.3.47: the placed pogo wears the same skin (its saved model reference too). */
    static void applyPropSkin(Ref<EntityStore> prop, PogoSkinRegistry.Skin look, ComponentAccessor<EntityStore> access) {
        if (prop == null || !prop.isValid() || look == null) return;
        ModelComponent current = access.getComponent(prop, ModelComponent.getComponentType());
        if (current == null || current.getModel() == null) return;
        if (look.propModelId().equals(current.getModel().getModelAssetId())) return;
        var asset = com.hypixel.hytale.server.core.asset.type.model.config.ModelAsset.getAssetMap().getAsset(look.propModelId());
        if (asset == null) {
            PogoLog.log("[PogoJump] missing pogo skin model " + look.propModelId());
            return;
        }
        Model next = Model.createScaledModel(asset, current.getModel().getScale());
        access.putComponent(prop, ModelComponent.getComponentType(), new ModelComponent(next));
        var persistent = access.getComponent(prop,
            com.hypixel.hytale.server.core.modules.entity.component.PersistentModel.getComponentType());
        if (persistent != null) persistent.setModelReference(next.toReference());
        PogoBreakSystems.forgetCracks(prop);
    }

    /** 0.3.44: a ground puff on landing and on take-off; skipped if one just went off. */
    private static void puff(PogoRide state, World world, Vector3d feet, CommandBuffer<EntityStore> commands) {
        long now = System.nanoTime();
        if (now - state.lastPuffAt < 120_000_000L) return;
        state.lastPuffAt = now;
        PogoFx.groundPuff(world, feet, commands);
    }

    /** 0.3.42: festive skins leave a trail behind the pogo foot. 0.3.75: or the trail picked on Customize. */
    static com.hypixel.hytale.server.core.asset.type.model.config.ModelParticle[] trailFor(UUID playerId) {
        String system = TRAIL_PAUSED.contains(playerId) ? null : PogoTrails.systemFor(playerId);   // 0.4.33
        if (system == null) return null;
        return new com.hypixel.hytale.server.core.asset.type.model.config.ModelParticle[] {
            new com.hypixel.hytale.server.core.asset.type.model.config.ModelParticle(system,
                com.hypixel.hytale.protocol.EntityPart.Self, null, null, 1f,
                new org.joml.Vector3f(0f, 0.15f, 0f), null, false, true)
        };
    }

    /** 0.4.33: riders standing still: their trail is off until they move or bounce again. */
    static final java.util.Set<UUID> TRAIL_PAUSED = java.util.concurrent.ConcurrentHashMap.newKeySet();
    /** 0.4.40: riders who turned on "Continuous Trail" (Customize tab): their trail never pauses. */
    static final java.util.Set<UUID> TRAIL_CONTINUOUS = java.util.concurrent.ConcurrentHashMap.newKeySet();

    static void setTrailContinuous(UUID player, boolean on) {
        if (player == null) return;
        if (on) { TRAIL_CONTINUOUS.add(player); TRAIL_PAUSED.remove(player); }
        else TRAIL_CONTINUOUS.remove(player);
    }
    static final long TRAIL_STILL_NANOS = 400_000_000L;   // still this long before the trail stops
    static final double TRAIL_MOVING_SPEED = 0.6;         // blocks/s sideways that count as moving

    /** 0.4.33: the trail only runs while you move. Still (not bouncing and hardly moving) for a moment:
     *  it's paused, which rebuilds the ride model without it (refreshTrail); moving again turns it back on. */
    private static void updateTrailPause(PogoRide state, PogoBounce bounce) {
        double[] v = horizontalSpeed(state);
        boolean moving = (bounce != null && bounce.bouncing()) || (v != null && Math.hypot(v[0], v[1]) > TRAIL_MOVING_SPEED);
        long now = System.nanoTime();
        if (moving || TRAIL_CONTINUOUS.contains(state.riderId)) {   // 0.4.40: continuous trails never pause
            state.stillSince = 0;
            TRAIL_PAUSED.remove(state.riderId);
        } else if (state.stillSince == 0) {
            state.stillSince = now;
        } else if (now - state.stillSince > TRAIL_STILL_NANOS) {
            TRAIL_PAUSED.add(state.riderId);
        }
    }

    /** 0.3.42: switching skin mid-ride swaps the trail right away. */
    private static void refreshTrail(PogoRide state, Ref<EntityStore> rider, CommandBuffer<EntityStore> commands) {
        PogoSounds.Theme theme = PogoSounds.theme(state.riderId);
        PogoSkinRegistry.Skin look = rideLook(rider, commands, state.riderId);   // 0.3.47: skin menu / skin commands; 0.4.36 team colour
        String trailSystem = TRAIL_PAUSED.contains(state.riderId) ? null : PogoTrails.systemFor(state.riderId);   // 0.3.75, 0.4.33 paused when still
        String crown = PogoCrown.key(state.riderId);                  // 0.3.77, 0.3.81 colour
        if ((theme == state.rideTheme && look.texture().equals(state.rideTexture)
                && java.util.Objects.equals(trailSystem, state.rideTrail) && java.util.Objects.equals(crown, state.rideCrown))
            || state.mountedRideModel == null || state.originalRideModel == null) return;
        ModelComponent current = commands.getComponent(rider, ModelComponent.getComponentType());
        if (current == null || current.getModel() != state.mountedRideModel) return;
        PlayerSkinComponent skin = commands.getComponent(rider, PlayerSkinComponent.getComponentType());
        if (skin == null || skin.getPlayerSkin() == null) return;
        try {
            state.mountedRideModel = createRideModel(state.originalRideModel, skin.getPlayerSkin(), state.riderId, look);
        } catch (IllegalArgumentException ex) {
            return;
        }
        state.rideTheme = theme;
        state.rideTexture = look.texture();
        state.rideTrail = trailSystem;
        state.rideCrown = crown;
        state.crownSpinning = false;   // 0.3.79: new model, start the crown animation again
        state.crownSpinAt = 0;
        applyPropSkin(state.other, look, commands);
        PogoLog.log("[PogoJump] " + state.riderId + " pogo look now " + look.id() + " (" + look.texture() + ")");
        commands.putComponent(rider, ModelComponent.getComponentType(), new ModelComponent(state.mountedRideModel));
    }

    private static void restoreRideModel(PogoRide state, Ref<EntityStore> rider,
                                         ComponentAccessor<EntityStore> access) {
        ModelComponent current = access.getComponent(rider, ModelComponent.getComponentType());
        if (state.originalRideModel != null && current != null
            && current.getModel() == state.mountedRideModel) {
            debugTransfer("restoreRideModel.beforePut", rider, state, access);
            access.putComponent(rider, ModelComponent.getComponentType(), new ModelComponent(state.originalRideModel));
            markSkinDirty(rider, access);
            debugTransfer("restoreRideModel.afterPut", rider, state, access);
        } else {
            debugTransfer("restoreRideModel.SKIPPED", rider, state, access);
        }
    }

    private static boolean isPogoRideModel(Model model) {
        return model != null && model.getModelAssetId() != null
            && model.getModelAssetId().startsWith("PogoJump_Ride_");
    }

    /**
     * A world transfer can retain the ride component and model even after RiderLeave detached it.
     * Recover in the destination's normal tick, not in the source world's removal callback.
     * Keep the component until a subsequent tick sees the restored model in the actual store.
     */
    private static boolean recoverTransferredRide(PogoRide state, Ref<EntityStore> rider,
                                                   Store<EntityStore> store, CommandBuffer<EntityStore> commands) {
        ModelComponent component = store.getComponent(rider, ModelComponent.getComponentType());
        Model current = component == null ? null : component.getModel();
        if (current == null) {
            debugTransfer("transferRecovery.waitingForModel", rider, state, commands);
            return false;
        }
        if (isPogoRideModel(current)) {
            if (state.originalRideModel == null || isPogoRideModel(state.originalRideModel)) {
                debugTransfer("transferRecovery.invalidOriginal", rider, state, commands);
                return false;
            }
            debugTransfer("transferRecovery.queueOriginal", rider, state, commands);
            commands.putComponent(rider, ModelComponent.getComponentType(), new ModelComponent(state.originalRideModel));
            markSkinDirty(rider, commands);
            return false; // Verify the queued change in the store on a later tick.
        }

        // Do not overwrite another non-pogo model. Synchronize the verified current model
        // using the destination network ID, even though RiderLeave cleared modelSent.
        PlayerRef player = commands.getComponent(rider, PlayerRef.getComponentType());
        NetworkId network = commands.getComponent(rider, NetworkId.getComponentType());
        if (player == null || network == null) {
            debugTransfer("transferRecovery.waitingForClient", rider, state, commands);
            return false;
        }
        PlayerSkinComponent skin = commands.getComponent(rider, PlayerSkinComponent.getComponentType());
        restoreBox(state, rider, commands);
        markSkinDirty(rider, commands);
        sendModel(player, network.getId(), current.toPacket().clone(), skin == null ? null : skin.getPlayerSkin());
        state.modelSent = false;
        debugTransfer("transferRecovery.completed", rider, state, commands);
        return true;
    }

    /** Vanilla model reset also marks the existing cosmetic skin dirty. Without this,
     * the tracker can send a new model with no matching skin update to existing viewers. */
    private static void markSkinDirty(Ref<EntityStore> rider, ComponentAccessor<EntityStore> access) {
        PlayerSkinComponent skin = access.getComponent(rider, PlayerSkinComponent.getComponentType());
        if (skin != null) skin.setNetworkOutdated();
    }

    private static void hideProp(PogoRide marker, Ref<EntityStore> prop,
                                 ComponentAccessor<EntityStore> access) {
        if (access.getComponent(prop, Interactable.getComponentType()) != null) {
            marker.removedInteractable = true;
            access.removeComponent(prop, Interactable.getComponentType());
        }
        if (access.getComponent(prop, Intangible.getComponentType()) == null) {
            marker.addedIntangible = true;
            access.addComponent(prop, Intangible.getComponentType(), Intangible.INSTANCE);
        }
        // 0.3.3: the hidden pogo follows its rider, so it must not collide with anything.
        access.tryRemoveComponent(prop,
            com.hypixel.hytale.server.core.modules.entity.hitboxcollision.HitboxCollision.getComponentType());
    }

    private static void revealProp(PogoRide marker, Ref<EntityStore> prop,
                                   ComponentAccessor<EntityStore> access) {
        revealProp(marker, prop, access, null);
    }

    private static void revealProp(PogoRide marker, Ref<EntityStore> prop,
                                   ComponentAccessor<EntityStore> access, Lay lay) {
        if (marker == null || marker.playerSide || prop == null || !prop.isValid()) return;
        if (marker.removedInteractable && access.getComponent(prop, Interactable.getComponentType()) == null) {
            access.addComponent(prop, Interactable.getComponentType(), Interactable.INSTANCE);
        }
        if (marker.addedIntangible) access.tryRemoveComponent(prop, Intangible.getComponentType());
        var collisionType = com.hypixel.hytale.server.core.modules.entity.hitboxcollision.HitboxCollision.getComponentType();
        TransformComponent transform = access.getComponent(prop, TransformComponent.getComponentType());
        if (transform != null && transform.getPosition().y > PROP_MAX_Y) {
            Vector3d p = new Vector3d(transform.getPosition());
            p.y = PROP_MAX_Y;
            transform.setPosition(p);
        }
        if (lay != null) {
            if (transform != null) {
                transform.setPosition(lay.position());
                transform.setRotation(lay.rotation());
            }
            // 0.3.7: wipeout - the pogo lies flat on the ground, with no upright hitbox to bump into.
            // 0.3.9: no room to lie down: it stands up on the ground instead, hitbox and all.
            if (lay.flat()) return;
        }
        if (access.getComponent(prop, collisionType) == null) {
            var collision = PogoBreakSystems.newCollision();
            if (collision != null) access.addComponent(prop, collisionType, collision);
        }
        if (transform != null) transform.setRotation(new Rotation3f(0f, transform.getRotation().yaw(), 0f));
    }

    /** Send the owner the same model with its native attachment and extended hitbox. */
    private static boolean sendClientHitbox(PogoRide state, Ref<EntityStore> ref,
                                             ComponentAccessor<EntityStore> access, PlayerRef player) {
        ModelComponent model = access.getComponent(ref, ModelComponent.getComponentType());
        NetworkId id = access.getComponent(ref, NetworkId.getComponentType());
        PlayerSkinComponent skin = access.getComponent(ref, PlayerSkinComponent.getComponentType());
        if (model == null || model.getModel() == null || id == null || skin == null || skin.getPlayerSkin() == null) return false;
        if (state.modelSent && state.lastClientModel == model) return true;
        if (model.getModel() != state.mountedRideModel) return false;
        com.hypixel.hytale.protocol.Model original = state.originalRideModel.toPacket().clone();
        com.hypixel.hytale.protocol.Model extended = model.getModel().toPacket().clone();
        if (original.hitbox == null || extended.hitbox == null) return false;
        state.originalClientModel = original;
        state.lastClientModel = model;
        sendModel(player, id.getId(), extended, null);
        state.modelSent = true;
        PogoLog.log("[PogoAttach] Owner ModelUpdate: hitbox.minY "
            + original.hitbox.minY + " -> " + extended.hitbox.minY);
        return true;
    }

    private static void sendModel(PlayerRef player, int networkId, com.hypixel.hytale.protocol.Model model, PlayerSkin skin) {
        // Apply the model first, then explicitly reapply the player's own cosmetic skin.
        // Separate updates avoid relying on component ordering inside a single update.
        EntityUpdate update = new EntityUpdate(networkId, new ComponentUpdateType[0],
            new ComponentUpdate[] { new ModelUpdate(model, 1f) });
        player.getPacketHandler().writeNoCache(new EntityUpdates(new int[0], new EntityUpdate[] { update }));
        if (skin != null) {
            EntityUpdate skinUpdate = new EntityUpdate(networkId, new ComponentUpdateType[0],
                new ComponentUpdate[] { new PlayerSkinUpdate(skin) });
            player.getPacketHandler().writeNoCache(new EntityUpdates(new int[0], new EntityUpdate[] { skinUpdate }));
        }
    }

    private static void restoreClientHitbox(PogoRide state, Ref<EntityStore> ref,
                                                ComponentAccessor<EntityStore> access, PlayerRef player) {
        debugTransfer("restoreClientHitbox.enter", ref, state, access);
        if (!state.modelSent || state.originalClientModel == null) {
            debugTransfer("restoreClientHitbox.SKIPPED.noSnapshot", ref, state, access);
            return;
        }
        NetworkId id = access.getComponent(ref, NetworkId.getComponentType());
        ModelComponent current = access.getComponent(ref, ModelComponent.getComponentType());
        if (id != null) {
            com.hypixel.hytale.protocol.Model original = current != null && current.getModel() != null
                && current.getModel() != state.mountedRideModel
                ? current.getModel().toPacket().clone() : state.originalClientModel;
            PlayerSkinComponent skin = access.getComponent(ref, PlayerSkinComponent.getComponentType());
            debugTransfer("restoreClientHitbox.sending", ref, state, access);
            sendModel(player, id.getId(), original, skin == null ? null : skin.getPlayerSkin());
            PogoLog.log("[PogoAttach] Owner ModelUpdate: original hitbox restored.");
        } else {
            debugTransfer("restoreClientHitbox.SKIPPED.noNetworkId", ref, state, access);
        }
        state.modelSent = false;
    }
    private static final String INPUT_ITEM = "PogoJump_InputController";
    private byte previousSlot = -1;
    private byte controllerSlot = -1;
    private short backupSlot = -1;
    private ItemStack backedUpItem = ItemStack.EMPTY;

    private static boolean isController(ItemStack item) {
        return !ItemStack.isEmpty(item) && INPUT_ITEM.equals(item.getItemId());
    }

    /** Removes every pogo controller from the player's hotbar, storage, backpack and utility slots.
     * Returns how many were removed. 0.2.7: controllers must never outlive a ride. */
    static int purgeControllers(Ref<EntityStore> player, ComponentAccessor<EntityStore> access) {
        int removed = 0;
        java.util.List<com.hypixel.hytale.server.core.inventory.container.ItemContainer> containers = new java.util.ArrayList<>();
        var hotbar = access.getComponent(player, InventoryComponent.Hotbar.getComponentType());
        if (hotbar != null) containers.add(hotbar.getInventory());
        var storage = access.getComponent(player, InventoryComponent.Storage.getComponentType());
        if (storage != null) containers.add(storage.getInventory());
        var backpack = access.getComponent(player, InventoryComponent.Backpack.getComponentType());
        if (backpack != null) containers.add(backpack.getInventory());
        var utility = access.getComponent(player, InventoryComponent.Utility.getComponentType());
        if (utility != null) containers.add(utility.getInventory());
        for (var c : containers) {
            if (c == null) continue;
            for (short i = 0; i < c.getCapacity(); i++) {
                if (isController(c.getItemStack(i)) && c.setItemStackForSlot(i, ItemStack.EMPTY, false).succeeded()) {
                    removed++;
                }
            }
        }
        return removed;
    }

    /** Cleans up controllers left over from older versions, relogs mid-ride or crashes. */
    public static final class ControllerSweep extends EntityTickingSystem<EntityStore> {
        private final ComponentType<EntityStore, PogoRide> type;
        private final java.util.Map<Ref<EntityStore>, Long> lastCheck = new java.util.concurrent.ConcurrentHashMap<>();
        static final java.util.Map<java.util.UUID, Long> RECENT_MOUNTS = new java.util.concurrent.ConcurrentHashMap<>();
        public ControllerSweep(ComponentType<EntityStore, PogoRide> type) { this.type = type; }
        @Nonnull @Override public Query<EntityStore> getQuery() {
            return Query.and(PlayerRef.getComponentType(), InventoryComponent.Hotbar.getComponentType());
        }
        @Override public void tick(float dt, int index, @Nonnull ArchetypeChunk<EntityStore> chunk,
            @Nonnull Store<EntityStore> store, @Nonnull CommandBuffer<EntityStore> commands) {
            Ref<EntityStore> self = chunk.getReferenceTo(index);
            long now = System.nanoTime();
            Long last = lastCheck.get(self);
            if (last != null && now - last < 1_000_000_000L) return;
            lastCheck.keySet().removeIf(r -> !r.isValid());
            lastCheck.put(self, now);
            PogoRide state = chunk.getComponent(index, type);
            if (last == null) debugTransfer("ControllerSweep.firstSeen", self, state, commands);
            if (state != null && state.playerSide) return;          // riding: the controller belongs there
            PlayerRef player = chunk.getComponent(index, PlayerRef.getComponentType());
            Long mounted = player == null ? null : RECENT_MOUNTS.get(player.getUuid());
            if (mounted != null && now - mounted < 3_000_000_000L) return;   // mount still being applied
            int removed = purgeControllers(self, commands);
            if (removed > 0) PogoLog.log("[PogoJump] removed " + removed + " leftover pogo controller(s)");
            int charms = PogoJumpCharm.take(self, commands);   // 0.3.28 test: never keep the charm off the pogo
            if (charms != 0) PogoLog.log("[PogoJump] removed leftover jump charm / 5th armour slot (" + charms + ")");
            // 0.3.55: pogo items you carry wear your chosen skin / colours (crafted ones, picked-up ones...).
            int swapped = matchPogoItems(self, commands);
            if (swapped > 0) PogoLog.log("[PogoJump] " + (player == null ? "?" : player.getUuid())
                + " " + swapped + " pogo item(s) now " + heldItemFor(self, commands));
            // 0.3.1: logged out while riding last time: the pogo comes back as an item.
            if (player != null && PogoReturns.isPending(player.getUuid())) {
                debugTransfer("ControllerSweep.pendingReturn", self, state, commands);
                ItemStack item = new ItemStack(heldItemFor(self, commands), 1);   // 0.3.55: in your skin
                boolean stored = false;
                var hotbar = commands.getComponent(self, InventoryComponent.Hotbar.getComponentType());
                if (hotbar != null) stored = hotbar.getInventory().addItemStack(item).succeeded();
                if (!stored) {
                    var storage = commands.getComponent(self, InventoryComponent.Storage.getComponentType());
                    if (storage != null) stored = storage.getInventory().addItemStack(item).succeeded();
                }
                if (stored) {
                    PogoReturns.done(player.getUuid());
                    debugTransfer("ControllerSweep.returnCompleted", self, state, commands);
                    message(player, "Your pogo stick is back in your inventory.");
                    PogoLog.log("[PogoJump] " + player.getUuid() + " pogo returned after logout");
                }
            }
        }
    }

    private static void selectController(Ref<EntityStore> rider, ComponentAccessor<EntityStore> access,
                                         PlayerRef player, byte slot) {
        var hotbar = access.getComponent(rider, InventoryComponent.Hotbar.getComponentType());
        if (hotbar == null || slot < 0 || slot >= hotbar.getInventory().getCapacity()) return;
        hotbar.setActiveSlot(slot, rider, access);
        player.getPacketHandler().writeNoCache(new SetActiveSlot(InventoryComponent.HOTBAR_SECTION_ID, slot));
    }

    /** 0.3.16: puts a PogoStick item in the player's hotbar or storage (or queues it for later). */
    private static void giveBack(Ref<EntityStore> player, CommandBuffer<EntityStore> commands, PlayerRef playerRef) {
        ItemStack item = new ItemStack(heldItemFor(player, commands), 1);   // 0.3.55: in your skin
        boolean stored = false;
        var hotbar = commands.getComponent(player, InventoryComponent.Hotbar.getComponentType());
        if (hotbar != null) stored = hotbar.getInventory().addItemStack(item).succeeded();
        if (!stored) {
            var storage = commands.getComponent(player, InventoryComponent.Storage.getComponentType());
            if (storage != null) stored = storage.getInventory().addItemStack(item).succeeded();
        }
        if (stored) message(playerRef, "Your pogo stick is back in your inventory.");
        else PogoReturns.add(playerRef.getUuid());
        PogoLog.log("[PogoJump] " + playerRef.getUuid() + " pogo entity was lost; item returned=" + stored);
    }

    /** Removes a placed pogo prop and returns the PogoStick item to the player's hotbar or storage. */
    private static void pickUp(Ref<EntityStore> pogo, Ref<EntityStore> player,
                               CommandBuffer<EntityStore> commands, PlayerRef playerRef) {
        ItemStack item = new ItemStack(heldItemFor(player, commands), 1);   // 0.3.55: in your skin
        boolean stored = false;
        var hotbar = commands.getComponent(player, InventoryComponent.Hotbar.getComponentType());
        if (hotbar != null) stored = hotbar.getInventory().addItemStack(item).succeeded();
        if (!stored) {
            var storage = commands.getComponent(player, InventoryComponent.Storage.getComponentType());
            if (storage != null) stored = storage.getInventory().addItemStack(item).succeeded();
        }
        if (!stored) {
            message(playerRef, "No room in your inventory to pick up the pogo.");
            return;
        }
        commands.removeEntity(pogo, com.hypixel.hytale.component.RemoveReason.REMOVE);
        PogoLog.log("[PogoJump] " + playerRef.getUuid() + " picked up a pogo prop");
    }

    private static boolean equipController(PogoRide state, Ref<EntityStore> rider,
                                           ComponentAccessor<EntityStore> access, PlayerRef player) {
        var hotbar = access.getComponent(rider, InventoryComponent.Hotbar.getComponentType());
        if (hotbar == null) return false;
        var h = hotbar.getInventory();
        state.previousSlot = hotbar.getActiveSlot();
        if (state.previousSlot < 0 || state.previousSlot >= h.getCapacity()) {
            message(player, "Select a hotbar slot first.");
            return false;
        }
        byte slot = state.previousSlot;
        ItemStack original = h.getItemStack(slot);
        // Reuse a controller already in hand; otherwise prefer an empty slot.
        if (!isController(original) && !ItemStack.isEmpty(original)) {
            for (short i = 0; i < h.getCapacity(); i++) {
                if (ItemStack.isEmpty(h.getItemStack(i))) {
                    slot = (byte) i;
                    break;
                }
            }
        }
        state.controllerSlot = slot;
        original = h.getItemStack(slot);
        if (!ItemStack.isEmpty(original) && !isController(original)) {
            var storage = access.getComponent(rider, InventoryComponent.Storage.getComponentType());
            if (storage == null) return false;
            var s = storage.getInventory();
            for (short i = 0; i < s.getCapacity(); i++) {
                if (ItemStack.isEmpty(s.getItemStack(i))) {
                    state.backupSlot = i;
                    break;
                }
            }
            if (state.backupSlot < 0) {
                message(player, "Need one free hotbar or storage slot to equip the pogo controller.");
                return false;
            }
            // Keep the player's real item in persistent inventory during the ride.
            state.backedUpItem = original;
            if (!h.setItemStackForSlot(slot, ItemStack.EMPTY, false).succeeded()) return false;
            if (!s.setItemStackForSlot(state.backupSlot, original, false).succeeded()) {
                h.setItemStackForSlot(slot, original, false);
                return false;
            }
        }
        if (!isController(original)
            && !h.setItemStackForSlot(slot, new ItemStack(INPUT_ITEM, 1), false).succeeded()) {
            restoreController(state, rider, access, player);
            return false;
        }
        // 0.3.28 test: hidden 5th armour slot with an extra-jump charm, so mid-air Space reaches us.
        PogoLog.log("[PogoJump] " + player.getUuid() + " jump charm: " + PogoJumpCharm.prepare(rider, access));
        selectController(rider, access, player, slot);
        return true;
    }

    private static void restoreController(PogoRide state, Ref<EntityStore> rider,
                                             ComponentAccessor<EntityStore> access, PlayerRef player) {
        var hotbar = access.getComponent(rider, InventoryComponent.Hotbar.getComponentType());
        if (hotbar == null || state.controllerSlot < 0) return;
        var h = hotbar.getInventory();
        if (state.controllerSlot >= h.getCapacity()) return;
        ItemStack current = h.getItemStack(state.controllerSlot);
        if (isController(current)) {
            if (!h.setItemStackForSlot(state.controllerSlot, ItemStack.EMPTY, false).succeeded()) {
                message(player, "Could not remove pogo controller.");
                return;
            }
        }
        // Never overwrite an unexpected item or recreate a missing backup.
        if (state.backupSlot >= 0) {
            var storage = access.getComponent(rider, InventoryComponent.Storage.getComponentType());
            if (storage != null) {
                var s = storage.getInventory();
                if (state.backupSlot < s.getCapacity()) {
                    ItemStack backup = s.getItemStack(state.backupSlot);
                    if (ItemStack.isEmpty(h.getItemStack(state.controllerSlot))
                        && !ItemStack.isEmpty(backup) && backup.equals(state.backedUpItem)) {
                        if (s.setItemStackForSlot(state.backupSlot, ItemStack.EMPTY, false).succeeded()
                            && !h.setItemStackForSlot(state.controllerSlot, backup, false).succeeded()) {
                            s.setItemStackForSlot(state.backupSlot, backup, false);
                        }
                    } else {
                        message(player, "Inventory changed; your original item remains in storage if still present.");
                    }
                }
            }
        }
        selectController(rider, access, player, state.previousSlot);
    }

    private static void extendBox(BoundingBox bounding, Box original) {
        Box current = bounding.getBoundingBox();
        double minY = original.getMin().y - FOOT_OFFSET;
        if (Math.abs(current.getMin().y - minY) < 0.0001) return;
        Box extended = original.clone();
        extended.getMin().y = minY;
        bounding.setBoundingBox(extended);
    }

    private static void restoreBox(PogoRide state, Ref<EntityStore> rider,
                                   ComponentAccessor<EntityStore> access) {
        BoundingBox bounding = access.getComponent(rider, BoundingBox.getComponentType());
        if (bounding != null && state.originalBox != null) {
            bounding.setBoundingBox(state.originalBox.clone());
        }
    }

    @Nonnull @Override public PogoRide clone() {
        if (PogoLog.verbose) PogoLog.log("[PogoTransfer] clone -> empty PogoRide " + debugState(this));
        return new PogoRide();
    }

    // 0.2.6 Space as the bounce key: a tiny jump force so the client still performs (and reports)
    // a jump, plus a jump buffer so Space pressed just before landing fires on touchdown.
    static final float JUMP_PROBE_FORCE = 0.5f;
    // 0.2.9: no client jump buffer. A Space press before touchdown would fire on the first grounded
    // frame, which looks exactly like Space held through the landing. Press during ground contact.
    static final float JUMP_BUFFER_SECONDS = 0f;

    private static boolean lock(MovementSettings s) {
        boolean changed = s.baseSpeed != 0 || s.jumpForce != JUMP_PROBE_FORCE
            || s.airControlMinMultiplier != 0 || s.airControlMaxMultiplier != 0
            || s.jumpBufferDuration != JUMP_BUFFER_SECONDS || s.jumpBufferMaxYVelocity != 1000f;
        s.baseSpeed = 0;
        s.jumpForce = JUMP_PROBE_FORCE;
        s.airControlMinMultiplier = 0;
        s.airControlMaxMultiplier = 0;
        s.jumpBufferDuration = JUMP_BUFFER_SECONDS;
        s.jumpBufferMaxYVelocity = 1000f;
        // 0.2.8: keep the launch speed through the whole hop (no air drag / air friction).
        changed |= s.airDragMin != 0 || s.airDragMax != 0 || s.airFrictionMin != 0 || s.airFrictionMax != 0;
        // 0.3.2: no creative flying on a pogo (double-tap Space would otherwise start flying).
        changed |= s.fly != com.hypixel.hytale.protocol.FlyMode.Disabled;
        s.fly = com.hypixel.hytale.protocol.FlyMode.Disabled;
        s.airDragMin = 0;
        s.airDragMax = 0;
        s.airFrictionMin = 0;
        s.airFrictionMax = 0;
        return changed;
    }

    private static void restore(PogoRide state, MovementManager movement, PlayerRef rider) {
        if (state.saved == null || movement == null || movement.getSettings() == null) return;
        MovementSettings s = movement.getSettings();
        s.baseSpeed = state.saved.baseSpeed;
        s.jumpForce = state.saved.jumpForce;
        s.airControlMinMultiplier = state.saved.airControlMinMultiplier;
        s.airControlMaxMultiplier = state.saved.airControlMaxMultiplier;
        s.jumpBufferDuration = state.saved.jumpBufferDuration;
        s.jumpBufferMaxYVelocity = state.saved.jumpBufferMaxYVelocity;
        s.airDragMin = state.saved.airDragMin;
        s.airDragMax = state.saved.airDragMax;
        s.airFrictionMin = state.saved.airFrictionMin;
        s.airFrictionMax = state.saved.airFrictionMax;
        s.fly = state.saved.fly;
        movement.update(rider.getPacketHandler());
    }

    private static final java.util.Map<String, Long> DIAG_TIMES = new java.util.concurrent.ConcurrentHashMap<>();
    /** Rate-limited diagnostic line (once per 2 s per rider + message). */
    private static void diag(PogoRide state, String message) {
        String key = state.riderId + message;
        long now = System.nanoTime();
        Long last = DIAG_TIMES.get(key);
        if (last != null && now - last < 2_000_000_000L) return;
        DIAG_TIMES.put(key, now);
        PogoLog.log("[PogoJump] " + state.riderId + " " + message);
    }

    /** Play one of the combined rider + pogo clips for everyone who can see the rider, rider included. */
    private static void playRide(Ref<EntityStore> rider, String clip, ComponentAccessor<EntityStore> access) {
        try {
            AnimationUtils.playAnimation(rider, AnimationSlot.Action, RIDE_ANIMATIONS, clip, true, access);
        } catch (RuntimeException ex) {
            PogoLog.log("[PogoJump] Could not play " + clip + ": " + ex);
        }
    }

    private static void message(PlayerRef player, String text) {
        player.sendMessage(Message.raw("[PogoAttach] " + text));
    }

    private static void detach(Ref<EntityStore> rider, PogoRide state,
                               ComponentType<EntityStore, PogoRide> type,
                               InputTrace trace, ComponentAccessor<EntityStore> access) {
        detach(rider, state, type, trace, access, null);
    }

    private static void detach(Ref<EntityStore> rider, PogoRide state,
                               ComponentType<EntityStore, PogoRide> type,
                               InputTrace trace, ComponentAccessor<EntityStore> access, Lay lay) {
        detach(rider, state, type, trace, access, lay, null);
    }

    /** stepTo (0.3.32): where the rider is put on getting off (one block from the pogo), or null to stay. */
    private static void detach(Ref<EntityStore> rider, PogoRide state,
                               ComponentType<EntityStore, PogoRide> type,
                               InputTrace trace, ComponentAccessor<EntityStore> access, Lay lay, Vector3d stepTo) {
        if (state != null && state.riderId != null) TRAIL_PAUSED.remove(state.riderId);   // 0.4.33
        if (state != null) PogoGlider.forget(state.riderId);   // 0.4.52
        debugTransfer("detach.enter", rider, state, access);
        if (state == null || !state.playerSide || state.detached) {
            debugTransfer("detach.SKIPPED", rider, state, access);
            return;
        }
        state.detached = true;   // 0.3.1: never detach twice (RiderLeave also sees normal dismounts)
        PogoSoundCarrier.release(rider);   // 0.3.36
        PogoLight.forget(rider);   // 0.3.45: the tick system removes the beam
        releasePin(state);   // 0.3.20
        PlayerRef player = access.getComponent(rider, PlayerRef.getComponentType());
        debugTransfer("detach.playerRefChecked", rider, state, access);
        if (player != null) {
            if (!state.crashCam) PogoCam.stop(player);   // 0.4.15: unlock the camera (0.4.36: a wipeout keeps it until you're up)
            restoreController(state, rider, access, player);
            purgeControllers(rider, access);
            int charms = PogoJumpCharm.take(rider, access);   // 0.3.28 test
            PogoLog.log("[PogoJump] " + player.getUuid() + " jump charm removed (" + charms + ")");
            restoreRideModel(state, rider, access);
            restoreBox(state, rider, access);
            restoreClientHitbox(state, rider, access, player);
            restore(state, access.getComponent(rider, MovementManager.getComponentType()), player);
            try { AnimationUtils.stopAnimation(rider, AnimationSlot.Action, true, access); }
            catch (RuntimeException ignored) { }
            try { AnimationUtils.stopAnimation(rider, AnimationSlot.ServerAction, true, access); }   // 0.3.22 lean
            catch (RuntimeException ignored) { }
            state.leanClip = null;
            // Restore an upright body without changing the camera or velocity.
            // 0.3.32: getting off on the ground also steps you one block away from the pogo.
            if ((state.wasdTiltActive || stepTo != null) && !teleportPending(rider, access)) {
                TransformComponent body = access.getComponent(rider, TransformComponent.getComponentType());
                HeadRotation head = access.getComponent(rider, HeadRotation.getComponentType());
                if (body != null && head != null) {
                    Rotation3f h = head.getRotation();
                    Teleport upright = Teleport.createExact(
                        stepTo != null ? new Vector3d(stepTo) : new Vector3d(body.getPosition()),
                        new Rotation3f(0f, body.getRotation().yaw(), 0f),
                        new Rotation3f(h.pitch(), h.yaw(), h.roll()));
                    upright.withoutVelocityReset();
                    access.addComponent(rider, Teleport.getComponentType(), upright);
                }
            }
            message(player, "Got off the pogo.");
        } else {
            debugTransfer("detach.SKIPPED.playerCleanup.noPlayerRef", rider, state, access);
        }
        if (state.other != null && state.other.isValid() && state.other.getStore() == rider.getStore()) {
            PogoRide marker = access.getComponent(state.other, type);
            if (marker != null && rider.equals(marker.other)) revealProp(marker, state.other, access, lay);
        }
        trace.deactivate(state.riderId, state.inputSession);
        debugTransfer("detach.completed", rider, state, access);
    }

    /** Cancel only fall damage, and only while a valid reciprocal pogo attachment exists. */
    public static final class FallDamageFilter extends DamageEventSystem {
        private final ComponentType<EntityStore, PogoRide> type;

        public FallDamageFilter(ComponentType<EntityStore, PogoRide> type) {
            this.type = type;
        }

        @Nonnull @Override public SystemGroup<EntityStore> getGroup() {
            return DamageModule.get().getFilterDamageGroup();
        }

        @Nonnull @Override public Query<EntityStore> getQuery() {
            return Query.and(type, PlayerRef.getComponentType());
        }

        @Override public void handle(int index, @Nonnull ArchetypeChunk<EntityStore> chunk,
            @Nonnull Store<EntityStore> store, @Nonnull CommandBuffer<EntityStore> commands,
            @Nonnull Damage damage) {
            DamageCause cause = DamageCause.getAssetMap().getAsset(damage.getDamageCauseIndex());
            if (cause == null || !"Fall".equalsIgnoreCase(cause.getId())) return;

            Ref<EntityStore> rider = chunk.getReferenceTo(index);
            PogoRide state = commands.getComponent(rider, type);
            if (state == null || !state.playerSide || state.other == null
                || !state.other.isValid() || state.other.getStore() != store) return;

            PogoRide marker = commands.getComponent(state.other, type);
            if (marker == null || marker.playerSide || !rider.equals(marker.other)
                || state.inputSession == null || marker.inputSession != state.inputSession) return;

            damage.setCancelled(true);
        }
    }

    public static final class UseSystem extends EntityEventSystem<EntityStore, UseEntityEvent.Pre> {
        private final ComponentType<EntityStore, PogoRide> type;
        private final InputTrace trace;
        public UseSystem(ComponentType<EntityStore, PogoRide> type, InputTrace trace) {
            super(UseEntityEvent.Pre.class);
            this.type = type;
            this.trace = trace;
        }
        @Nonnull @Override public Query<EntityStore> getQuery() { return Query.any(); }

        @Override public void handle(int index, @Nonnull ArchetypeChunk<EntityStore> chunk,
            @Nonnull Store<EntityStore> store, @Nonnull CommandBuffer<EntityStore> commands,
            @Nonnull UseEntityEvent.Pre event) {
            InteractionType kind = event.getInteractionType();
            if (kind != InteractionType.Use && kind != InteractionType.Primary) return;
            Ref<EntityStore> pogo = event.getTargetEntity();
            Ref<EntityStore> rider = event.getContext().getEntity();
            if (pogo == null || !pogo.isValid() || rider == null || !rider.isValid()
                || pogo.getStore() != store || rider.getStore() != store) return;
            if (commands.getComponent(pogo, PlayerRef.getComponentType()) != null) return;
            ModelComponent model = commands.getComponent(pogo, ModelComponent.getComponentType());
            if (model == null || model.getModel() == null
                || !PogoSkinRegistry.isPogoModel(model.getModel().getModelAssetId())) return;
            if (kind == InteractionType.Primary) {
                // 0.3.3: left click on a placed pogo counts as a hit (block-style breaking).
                event.setCancelled(true);
                if (commands.getComponent(pogo, type) == null) PogoBreakSystems.hit(pogo, rider, commands, "left click");
                return;
            }
            PlayerRef player = commands.getComponent(rider, PlayerRef.getComponentType());
            MovementManager movement = commands.getComponent(rider, MovementManager.getComponentType());
            if (player == null || movement == null || movement.getSettings() == null) return;
            event.setCancelled(true);
            Long left = RECENT_DISMOUNTS.get(player.getUuid());
            if (left != null && System.nanoTime() - left < REMOUNT_GRACE_NANOS) return;

            PogoRide existing = commands.getComponent(rider, type);
            if (existing != null && existing.playerSide) {
                if (!pogo.equals(existing.other)) {
                    message(player, "Detach your current pogo first.");
                    return;
                }
                detach(rider, existing, type, trace, commands);
                commands.removeComponent(rider, type);
                PogoRide marker = commands.getComponent(pogo, type);
                if (marker != null && rider.equals(marker.other)) commands.removeComponent(pogo, type);
                return;
            }
            if (commands.getComponent(pogo, type) != null) {
                message(player, "This pogo already has a rider.");
                return;
            }
            // Crouch + Use picks the pogo back up as an item.
            MovementStatesComponent riderStates = commands.getComponent(rider, MovementStatesComponent.getComponentType());
            if (riderStates != null && riderStates.getMovementStates() != null
                && (riderStates.getMovementStates().crouching || riderStates.getMovementStates().forcedCrouching)) {
                pickUp(pogo, rider, commands, player);
                return;
            }

            if (mount(pogo, rider, store, commands, type, trace, player, movement))
                PogoReturnToSender.onMount(pogo, rider, player.getUuid(), commands);   // 0.4.52
        }
    }

    /** 0.4.38 (world thread): the ice arena's auto-mount: put this player on the pogo just spawned for
     *  them, with the same checks as pressing F. True once they're riding. */
    static boolean autoMount(Ref<EntityStore> pogo, Ref<EntityStore> rider, CommandBuffer<EntityStore> commands) {
        var type = RIDE_TYPE;
        InputTrace trace = RIDE_TRACE;
        if (type == null || trace == null || pogo == null || rider == null || !pogo.isValid() || !rider.isValid()) return false;
        Store<EntityStore> store = rider.getStore();
        if (pogo.getStore() != store) return false;
        PogoRide existing = commands.getComponent(rider, type);
        if (existing != null && existing.playerSide) return !existing.detached;
        if (commands.getComponent(pogo, type) != null) return false;
        ModelComponent model = commands.getComponent(pogo, ModelComponent.getComponentType());
        if (model == null || model.getModel() == null || !PogoSkinRegistry.isPogoModel(model.getModel().getModelAssetId())) return false;
        PlayerRef player = commands.getComponent(rider, PlayerRef.getComponentType());
        MovementManager movement = commands.getComponent(rider, MovementManager.getComponentType());
        if (player == null || movement == null || movement.getSettings() == null) return false;
        if (CRASHES.containsKey(player.getUuid())) return false;   // still lying down after a wipeout
        return mount(pogo, rider, store, commands, type, trace, player, movement);
    }

    /** 0.4.38: put this player on this placed pogo (taken out of UseSystem so the ice arena can
     *  auto-mount players at the start of a game). Returns true if they're on. */
    static boolean mount(Ref<EntityStore> pogo, Ref<EntityStore> rider, Store<EntityStore> store,
                         CommandBuffer<EntityStore> commands, ComponentType<EntityStore, PogoRide> type,
                         InputTrace trace, PlayerRef player, MovementManager movement) {
        PogoRide state = new PogoRide();
        state.other = pogo;
        state.playerSide = true;
        state.riderId = player.getUuid();
        state.saved = movement.getSettings().clone();
        BoundingBox bounding = commands.getComponent(rider, BoundingBox.getComponentType());
        TransformComponent body = commands.getComponent(rider, TransformComponent.getComponentType());
        HeadRotation head = commands.getComponent(rider, HeadRotation.getComponentType());
        if (bounding == null || bounding.getBoundingBox() == null || body == null || head == null
            || commands.getComponent(rider, Teleport.getComponentType()) != null) {
            message(player, "Missing player hitbox/transform or pending teleport.");
            return false;
        }
        ModelComponent playerModel = commands.getComponent(rider, ModelComponent.getComponentType());
        if (playerModel == null || playerModel.getModel() == null
            || playerModel.getModel().getBoundingBox() == null) {
            message(player, "Missing player model for pogo attachment.");
            return false;
        }
        PlayerSkinComponent playerSkin = commands.getComponent(rider, PlayerSkinComponent.getComponentType());
        if (playerSkin == null || playerSkin.getPlayerSkin() == null) {
            message(player, "Missing player skin; cannot create pogo attachment.");
            return false;
        }
        if (isPogoRideModel(playerModel.getModel())) {
            message(player, "Cannot mount: previous pogo model has not been restored.");
            debugTransfer("mount.SKIPPED.orphanedModel", rider, state, commands);
            return false;
        }
        state.originalRideModel = playerModel.getModel();
        debugTransfer("mount.originalCaptured", rider, state, commands);
        // 0.3.47: the saved skin decides the pogo's look and its sound/trail theme.
        PogoSkinRegistry.Skin look = rideLook(rider, commands, player.getUuid());   // 0.4.36: team colour in team games
        {   // 0.3.47: saved flip style
            var dataType = PogoPlayerData.getComponentType();
            PogoPlayerData saved = dataType == null ? null : commands.getComponent(rider, dataType);
            if (saved != null && saved.getFlipStyle() >= 0) FLIP_STYLES.put(player.getUuid(), saved.getFlipStyle());
        }
        PogoSounds.setTheme(player.getUuid(), PogoPlayerData.equippedOrDefault(
            PogoPlayerData.getComponentType() == null ? null
                : commands.getComponent(rider, PogoPlayerData.getComponentType())).theme());
        {   // 0.3.75: the trail picked on the Customize tab
            PogoPlayerData td = PogoPlayerData.getComponentType() == null ? null
                : commands.getComponent(rider, PogoPlayerData.getComponentType());
            PogoTrails.set(player.getUuid(), td == null ? PogoTrails.DEFAULT : td.getTrail());
            PogoDrops.set(player.getUuid(), td == null ? PogoDrops.DEFAULT : td.getDrop());   // 0.4.39
            PogoSounds.setSlots(player.getUuid(), td == null ? null : td.getSoundSlots());   // 0.4.41
            PogoLight.setWhite(player.getUuid(), td != null && td.usesWhiteLight());   // 0.4.43
            PogoCrown.setShown(player.getUuid(), td == null || td.isCrownShown());   // 0.3.82
            setTrailContinuous(player.getUuid(), td != null && td.isTrailContinuous());   // 0.4.40
            PogoCam.mounted(player.getUuid());   // 0.4.15: lock third person again on this ride
        }
        try {
            state.mountedRideModel = createRideModel(state.originalRideModel, playerSkin.getPlayerSkin(), player.getUuid(), look);
            state.rideTheme = PogoSounds.theme(player.getUuid());
            state.rideTexture = look.texture();
            state.rideTrail = PogoTrails.systemFor(player.getUuid());
            state.rideCrown = PogoCrown.key(player.getUuid());
        } catch (IllegalArgumentException ex) {
            message(player, "Cannot build pogo skin: " + ex.getMessage());
            return false;
        }
        state.originalBox = bounding.getBoundingBox().clone();
        state.rideYaw = head.getRotation().yaw();
        state.desiredBodyRotation = new Rotation3f(0f, state.rideYaw, 0f);
        if (!equipController(state, rider, commands, player)) {
            message(player, "Could not equip pogo controller.");
            return false;
        }
        extendBox(bounding, state.originalBox);
        Rotation3f b = body.getRotation();
        Rotation3f h = head.getRotation();
        // 0.3.5: like vanilla mounts, the rider moves onto the pogo (not the pogo to the rider).
        Vector3d mountAt = new Vector3d(body.getPosition());
        TransformComponent pogoBody = commands.getComponent(pogo, TransformComponent.getComponentType());
        if (pogoBody != null && pogoBody.getPosition().distanceSquared(mountAt) < 64.0
            && CollisionModule.get().validatePosition(store.getExternalData().getWorld(),
                bounding.getBoundingBox(), new Vector3d(pogoBody.getPosition()), new CollisionResult())
                != CollisionModule.VALIDATE_INVALID) {
            mountAt = new Vector3d(pogoBody.getPosition());
        }
        Teleport lift = Teleport.createExact(mountAt.add(0, FOOT_OFFSET, 0),
            new Rotation3f(0f, h.yaw(), 0f),
            new Rotation3f(h.pitch(), h.yaw(), h.roll()));
        commands.addComponent(rider, Teleport.getComponentType(), lift);
        PogoRide marker = new PogoRide();
        marker.other = rider;
        marker.riderId = player.getUuid();
        marker.bounce = new PogoBounce();
        state.inputSession = trace.activate(player.getUuid(), state.controllerSlot);
        PogoPacketHook.install(player, trace);
        marker.inputSession = state.inputSession;
        state.restAnim = 0;
        state.restAnimDueAt = System.nanoTime();
        state.mountedAt = System.nanoTime();
        ControllerSweep.RECENT_MOUNTS.put(player.getUuid(), state.mountedAt);
        state.lastShift = false;
        commands.addComponent(rider, type, state);
        commands.addComponent(pogo, type, marker);
        commands.putComponent(rider, ModelComponent.getComponentType(), new ModelComponent(state.mountedRideModel));
        applyPropSkin(pogo, look, commands);   // 0.3.47
        hideProp(marker, pogo, commands);
        lock(movement.getSettings());
        movement.update(player.getPacketHandler());
        message(player, "On the pogo! Space to bounce (again just as you land to go higher), WASD to lean, hold WASD high up to flip, hold Shift to sprint, Ctrl to slow down and stop (or Stomp mode in the air), Q for the light, Middle Click (or hold Q) for skins and scores, F or right click to get off.");
        return true;
    }


    /** Hides a pogo prop from every viewer (creative included) while someone is riding it.
     * Update 8 (0.8.1): uses the new EntityVisibilityFilter hook instead of the removed
     * FIND_VISIBLE_ENTITIES_GROUP. The real prop stays available to the ride logic. */
    public static final class HideOccupiedPropSystem extends EntityVisibilityFilter {
        private final ComponentType<EntityStore, PogoRide> type;
        public HideOccupiedPropSystem(ComponentType<EntityStore, PogoRide> type) { this.type = type; }
        @Nonnull @Override public Query<EntityStore> getQuery() { return type; }
        @Override public boolean appliesTo(@Nonnull ArchetypeChunk<EntityStore> viewerChunk, int viewerIndex,
            @Nonnull CommandBuffer<EntityStore> commands) {
            return true;
        }
        @Override public boolean isHidden(@Nonnull ArchetypeChunk<EntityStore> viewerChunk, int viewerIndex,
            @Nonnull Ref<EntityStore> ref, @Nonnull CommandBuffer<EntityStore> commands) {
            PogoRide marker = commands.getComponent(ref, type);
            if (marker == null || marker.playerSide) return false;
            Ref<EntityStore> rider = marker.other;
            if (rider == null || !rider.isValid() || rider.getStore() != ref.getStore()) return false;
            PogoRide state = commands.getComponent(rider, type);
            return state != null && state.playerSide && ref.equals(state.other);
        }
    }

    public static final class FollowSystem extends EntityTickingSystem<EntityStore> {
        private final ComponentType<EntityStore, PogoRide> type;
        private final InputTrace trace;
        public FollowSystem(ComponentType<EntityStore, PogoRide> type, InputTrace trace) {
            this.type = type;
            this.trace = trace;
            RIDE_TYPE = type;   // 0.3.49: for forceOff (ice arena)
            RIDE_TRACE = trace;
        }
        @Nonnull @Override public Query<EntityStore> getQuery() {
            return Query.and(type, TransformComponent.getComponentType());
        }
        @Nonnull @Override public Set<Dependency<EntityStore>> getDependencies() {
            return Set.of(new SystemDependency<>(Order.AFTER, PlayerSystems.ProcessPlayerInput.class));
        }

        @Override public void tick(float dt, int index, @Nonnull ArchetypeChunk<EntityStore> chunk,
            @Nonnull Store<EntityStore> store, @Nonnull CommandBuffer<EntityStore> commands) {
            PogoRide state = chunk.getComponent(index, type);
            if (state == null) return;
            Ref<EntityStore> self = chunk.getReferenceTo(index);
            Ref<EntityStore> other = state.other;
            PogoRide reciprocal = other != null && other.isValid() && other.getStore() == store
                ? commands.getComponent(other, type) : null;
            boolean linked = reciprocal != null && self.equals(reciprocal.other)
                && reciprocal.playerSide != state.playerSide;
            if (!linked) {
                if (state.playerSide) {
                    debugTransfer("FollowSystem.brokenLink", self, state, commands);
                    if (state.leaveReturnQueued) {
                        // RiderLeave already queued the return. Never call giveBack for this ride.
                        // ControllerSweep delivers the queued item once this component is removed.
                        if (recoverTransferredRide(state, self, store, commands)) {
                            debugTransfer("FollowSystem.transferReturnAlreadyQueued", self, state, commands);
                            commands.removeComponent(self, type);
                        }
                        return;
                    }
                    detach(self, state, type, trace, commands);
                    // 0.3.16: the pogo entity itself is gone (removed by the game): give the item back.
                    if (other == null || !other.isValid()) {
                        PlayerRef owner = chunk.getComponent(index, PlayerRef.getComponentType());
                        if (owner != null) {
                            debugTransfer("FollowSystem.beforeGiveBack", self, state, commands);
                            giveBack(self, commands, owner);
                            debugTransfer("FollowSystem.afterGiveBack", self, state, commands);
                        }
                    }
                }
                else {
                    revealProp(state, self, commands);
                    trace.deactivate(state.riderId, state.inputSession);
                }
                commands.removeComponent(self, type);
                return;
            }
            if (!state.playerSide) return;
            PlayerRef player = chunk.getComponent(index, PlayerRef.getComponentType());
            MovementManager movement = chunk.getComponent(index, MovementManager.getComponentType());
            TransformComponent body = chunk.getComponent(index, TransformComponent.getComponentType());
            TransformComponent pogo = commands.getComponent(other, TransformComponent.getComponentType());
            if (player == null || movement == null || movement.getSettings() == null || body == null || pogo == null) {
                detach(self, state, type, trace, commands);
                commands.removeComponent(self, type);
                commands.removeComponent(other, type);
                return;
            }
            BoundingBox bounding = chunk.getComponent(index, BoundingBox.getComponentType());
            if (bounding == null) {
                detach(self, state, type, trace, commands);
                commands.removeComponent(self, type);
                commands.removeComponent(other, type);
                return;
            }
            var hotbar = chunk.getComponent(index, InventoryComponent.Hotbar.getComponentType());
            if (hotbar == null || state.controllerSlot < 0
                || state.controllerSlot >= hotbar.getInventory().getCapacity()
                || !isController(hotbar.getInventory().getItemStack(state.controllerSlot))) {
                detach(self, state, type, trace, commands);
                commands.removeComponent(self, type);
                commands.removeComponent(other, type);
                return;
            }
            boolean resync = trace.consumeSlotResync(state.riderId);
            if (resync || hotbar.getActiveSlot() != state.controllerSlot
                || !isController(InventoryComponent.getItemInHand(commands, self))) {
                selectController(self, commands, player, state.controllerSlot);
            }
            extendBox(bounding, state.originalBox);
            if (lock(movement.getSettings())) movement.update(player.getPacketHandler());
            updateTrailPause(state, reciprocal.bounce);   // 0.4.33: no trail while standing still
            refreshTrail(state, self, commands);   // 0.3.42
            sendClientHitbox(state, self, commands, player);

            // The input queue is ordered by packet arrival, including ground transitions.
            // The bounce state lives on the pogo marker, not on the player.
            PogoBounce bounce = reciprocal.bounce;
            InputTrace.Frame frame = trace.drainEvents(state.riderId, state.inputSession);
            if (frame != null) {
                // 0.2.9: Shift = sprint mode (lower, longer, faster hops). The game reports Shift as
                // "walking" while still and "sprinting" while moving; both are read as Shift.
                boolean shift = frame.shift();
                // 0.3.4: the game stops reporting sprint by itself (stamina runs out, landing frames).
                // Keep stamina full while riding and only leave sprint mode after Shift has read
                // "off" for SPRINT_OFF_NANOS in a row.
                long nowShift = System.nanoTime();
                if (shift) state.sprintOffSince = 0;
                else if (state.lastShift) {
                    if (state.sprintOffSince == 0) state.sprintOffSince = nowShift;
                    if (nowShift - state.sprintOffSince < SPRINT_OFF_NANOS) shift = true;
                }
                if (shift) {
                    var stats = commands.getComponent(self,
                        com.hypixel.hytale.server.core.modules.entitystats.EntityStatMap.getComponentType());
                    if (stats != null) stats.maximizeStatValue(
                        com.hypixel.hytale.server.core.modules.entitystats.asset.DefaultEntityStatTypes.getStamina());
                }
                if (shift != state.lastShift) {
                    PogoLog.log("[PogoJump] " + state.riderId + " sprint mode " + (shift ? "on" : "off"));
                    state.lastShift = shift;
                }
                // 0.3.45: E switches the headlight on and off.
                if (frame.lightPressed()) PogoLight.toggle(state.riderId, self, commands);
                playPendingCoin(state.riderId);   // 0.3.68
                statsTick(state, self, body, player, commands);   // 0.3.73
                // 0.3.47: menu press (Tab is now opened straight from the packet, 0.3.53).
                if (frame.dismountPressed() && !frame.usePressed()
                    && System.nanoTime() - state.mountedAt > DISMOUNT_GRACE_NANOS) {
                    PogoLeaderboardPage.open(player, self, store, type, state);
                }
                // F or right click gets off (like Hytale horses).
                if (frame.usePressed()
                    && System.nanoTime() - state.mountedAt > DISMOUNT_GRACE_NANOS) {
                    PogoLog.log("[PogoJump] " + state.riderId + " dismount (F / right click)");
                    finishScore(self, state, commands, "dismount");
                    RECENT_DISMOUNTS.put(state.riderId, System.nanoTime());
                    boolean farAbove = state.propFrozen;   // 0.3.20
                    Ref<EntityStore> prop = state.other;
                    World dismountWorld = store.getExternalData().getWorld();
                    HeadRotation dismountHead = chunk.getComponent(index, HeadRotation.getComponentType());
                    float faceYaw = dismountHead != null ? dismountHead.getRotation().yaw() : body.getRotation().yaw();
                    // 0.3.32: in the air the pogo drops to the ground (a block behind you, so you don't
                    // land on it); on the ground you step a block away so you don't climb up it.
                    boolean inAir = frame.groundKnown() ? !frame.grounded() : bounce != null && bounce.bouncing();
                    Vector3d stepTo = inAir || farAbove ? null
                        : stepOffSpot(dismountWorld, body.getPosition(), state.originalBox, faceYaw);
                    Vector3d dropFrom = null;
                    Double dropGround = null;
                    if (inAir && !farAbove) {
                        dropFrom = dropStart(dismountWorld, new Vector3d(body.getPosition()).add(0, -FOOT_OFFSET, 0), faceYaw);
                        dropGround = groundBelow(dismountWorld, dropFrom);
                    }
                    detach(self, state, type, trace, commands, null, stepTo);
                    commands.removeComponent(self, type);
                    commands.removeComponent(other, type);
                    // 0.3.20: too far above the world to drop it under you: it goes in your inventory.
                    if (farAbove && prop != null && prop.isValid()) {
                        pickUp(prop, self, commands, player);
                        message(player, "Too high to drop the pogo - it's in your inventory.");
                    } else if (inAir && prop != null && prop.isValid()) {
                        if (dropGround == null) {
                            pickUp(prop, self, commands, player);
                            message(player, "No ground below - the pogo is in your inventory.");
                        } else {
                            PropFall.start(prop, dropFrom, dropGround, commands);
                        }
                    }
                    if (stepTo != null) PogoLog.log("[PogoJump] " + state.riderId + " stepped off to " + stepTo);
                    return;
                }
            }
            // 0.3.0: falling into deep water throws you off the pogo (it can't bounce off the bottom).
            MovementStatesComponent riderMs = commands.getComponent(self, MovementStatesComponent.getComponentType());
            MovementStates riderStates = riderMs == null ? null : riderMs.getMovementStates();
            if (riderStates != null && riderStates.swimming
                && System.nanoTime() - state.mountedAt > DISMOUNT_GRACE_NANOS) {
                PogoLog.log("[PogoJump] " + state.riderId + " dismount (water)");
                message(player, "Splash! You fell off the pogo.");
                RECENT_DISMOUNTS.put(state.riderId, System.nanoTime());
                detach(self, state, type, trace, commands);
                commands.removeComponent(self, type);
                commands.removeComponent(other, type);
                return;
            }
            // 0.3.0: starting to fly (creative) puts the pogo away: off, prop removed, item back.
            if (riderStates != null && riderStates.flying) {
                PogoLog.log("[PogoJump] " + state.riderId + " dismount (flying), pogo returned to inventory");
                RECENT_DISMOUNTS.put(state.riderId, System.nanoTime());
                Ref<EntityStore> prop = state.other;
                detach(self, state, type, trace, commands);
                commands.removeComponent(self, type);
                commands.removeComponent(other, type);
                if (prop != null && prop.isValid()) pickUp(prop, self, commands, player);
                return;
            }
            // 0.3.0: landing too far tilted (a failed flip) is a wipeout.
            if (bounce != null && frame != null && bounce.bouncing() && state.desiredBodyRotation != null) {
                for (InputTrace.Event input : frame.events()) {
                    if (input.type() != null || !input.onGround()) continue;
                    double tilt = tiltMagnitude(state.desiredBodyRotation);
                    if (tilt <= CRASH_TILT) break;
                    PogoLog.log("[PogoJump] " + state.riderId + " wipeout (landed at "
                        + Math.round(Math.toDegrees(tilt)) + " degrees)");
                    crash(self, state, type, trace, commands, player);
                    commands.removeComponent(self, type);
                    commands.removeComponent(other, type);
                    return;
                }
            }
            boolean launchedThisTick = false;
            if (bounce != null && frame == null) {
                diag(state, "no input frame (input session not active for this rider)");
            }
            if (bounce != null && frame != null) {
                boolean controllerHeld = isController(InventoryComponent.getItemInHand(commands, self));
                Velocity velocity = chunk.getComponent(index, Velocity.getComponentType());
                boolean canLaunch = controllerHeld && velocity != null;
                // The client only sends movement states when they change, so a rider who mounted
                // while standing still may never report "on ground". Fall back to the server record.
                boolean grounded = frame.grounded();
                boolean crouching = frame.crouching();
                if (!frame.groundKnown()) {
                    MovementStatesComponent ms = commands.getComponent(self, MovementStatesComponent.getComponentType());
                    MovementStates states = ms == null ? null : ms.getMovementStates();
                    if (states != null) {
                        grounded = states.onGround;
                        crouching = crouching || states.crouching;
                        if (!bounce.groundKnown()) {
                            bounce.seedGround(grounded);
                            PogoLog.log("[PogoJump] " + state.riderId + " ground seeded from server: " + grounded);
                        }
                    }
                }
                if (grounded && !state.soundGrounded && bounce.groundKnown()) PogoSounds.land(state.riderId, self, commands);   // 0.4.42
                state.soundGrounded = grounded;
                if (!controllerHeld && !frame.events().isEmpty()) {
                    diag(state, "input ignored: pogo controller is not the item in hand");
                }
                if (velocity == null) diag(state, "rider has no Velocity component, cannot launch");
                java.util.List<PogoBounce.Result> results = new java.util.ArrayList<>();
                bounce.hopHeight(state.stunts.dropHeight(body.getPosition().y));   // 0.3.37 boost window
                boolean glideNow = false;   // 0.4.52
                for (InputTrace.Event input : frame.events()) {
                    if (input.type() != null && !controllerHeld) continue;
                    if (input.type() != null) {
                        PogoLog.log("[PogoJump] " + state.riderId + " press " + input.type()
                            + " grounded=" + grounded + " bouncing=" + bounce.bouncing());
                    }
                    // 0.3.27 wall kick: a click in the air right beside a wall pushes off it.
                    // (Space can't do this: the client never reports Space in the air.)
                    if (input.type() != null && !input.onGround() && !grounded && canLaunch
                        && !launchedThisTick && bounce.groundKnown() && bounce.bouncing()) {
                        PogoStunts.Kick kick = state.stunts.wallKick(store.getExternalData().getWorld(),
                            body.getPosition(), bounding.getBoundingBox(),
                            state.desiredBodyRotation != null ? state.desiredBodyRotation : body.getRotation(),
                            String.valueOf(state.riderId));
                        if (kick != null) {
                            launchedThisTick = true;
                            state.lastLaunchX = kick.velocity().x;
                            state.lastLaunchZ = kick.velocity().z;
                            sendLaunch(state, velocity, kick.velocity(), kick.config());
                            state.fallFixAt = 0;
                            PogoSounds.bounce(state.riderId, self, false, false, commands);   // 0.3.32
                            PogoFx.wallPuff(store.getExternalData().getWorld(), body.getPosition(),
                                kick.velocity().x, kick.velocity().z, commands);   // 0.3.42
                            playRide(self, "PogoLaunch", commands);
                            state.restAnim = 0;
                            state.restAnimDueAt = Long.MAX_VALUE;
                            continue;
                        }
                    }
                    // 0.4.52 Pogo > Glider: Space in the air (high enough, glider carried) is a glider
                    // tap, never a bounce press. The second tap of a double tap jumps onto the glider.
                    if (input.type() != null && !input.onGround() && !grounded && state.gliderArmed) {
                        if (PogoGlider.tap(state.riderId, input.time())) { glideNow = true; break; }
                        continue;
                    }
                    results.add(input.type() == null
                        ? bounce.groundChanged(input.onGround(), input.time(), canLaunch && input.onGround(), crouching)
                        : bounce.press(input.time(), canLaunch && grounded, crouching));
                }
                if (glideNow) {
                    glideOff(self, state, type, trace, player, other, store, commands);
                    return;
                }
                results.add(bounce.tick(frame.capturedAt(), canLaunch && grounded, crouching));
                for (PogoBounce.Result result : results) {
                    switch (result.kind()) {
                        case LAND -> {
                            state.scoreTracker.land();   // 0.3.47
                            // 0.4.36: landing on red (or stomping cracked ice) breaks it: no bounce saves you.
                            if (PogoIce.breaksUnder(store.getExternalData().getWorld(), body.getPosition(),
                                    state.stompMode ? 3 : 1, state.stompMode))
                                state.noBounceUntil = System.nanoTime() + NO_BOUNCE_NANOS;
                            // 0.3.49 ice: a landing cracks 1 stage, a stomp 3 (and punches through cracked ice).
                            PogoIce.impact(store.getExternalData().getWorld(), body.getPosition(),
                                state.stompMode ? 3 : 1, state.stompMode, state.riderId);
                            playRide(self, "PogoLand", commands);
                            puff(state, store.getExternalData().getWorld(), body.getPosition(), commands);   // 0.3.44
                        }
                        case STOP -> {
                            // Holding crouch: DEL's down -> crouch-idle clip (20 frames), else the normal stop.
                            playRide(self, crouching ? "PogoStopCrouch" : "PogoStop", commands);
                            state.restAnim = 0;
                            state.restAnimDueAt = System.nanoTime()
                                + (crouching ? REST_CROUCH_ANIM_DELAY_NANOS : REST_ANIM_DELAY_NANOS);
                            PogoLog.log("[PogoJump] " + state.riderId + " came to rest");
                            finishScore(self, state, commands, "rest");   // 0.3.47
                        }
                        default -> { }
                    }
                    if (!result.launch() || launchedThisTick) continue;
                    if (System.nanoTime() < state.noBounceUntil) {   // 0.4.36: the ice under you just broke
                        bounce.rejectLaunch();
                        PogoLog.log("[PogoJump] " + state.riderId + " landed on breaking ice: no bounce");
                        continue;
                    }
                    // Use the visible pogo axis at takeoff; never add a second vertical force.
                    Rotation3f launchRotation = state.desiredBodyRotation != null
                        ? state.desiredBodyRotation : body.getRotation();
                    Vector3d launchVelocity = jumpVelocity(result.force(), launchRotation, state.lastShift && state.platformArea == null);
                    if (!state.lastShift && result.kind() != PogoBounce.Kind.BRAKE
                        && result.kind() != PogoBounce.Kind.START) {
                        // 0.3.4: keep part of the last hop's sideways speed (momentum).
                        double hx = launchVelocity.x + state.lastLaunchX * MOMENTUM_CARRY;
                        double hz = launchVelocity.z + state.lastLaunchZ * MOMENTUM_CARRY;
                        double h = Math.hypot(hx, hz);
                        if (h > MAX_LEAN_SPEED) { hx *= MAX_LEAN_SPEED / h; hz *= MAX_LEAN_SPEED / h; }
                        launchVelocity = new Vector3d(hx, launchVelocity.y, hz);
                    }
                    if (result.kind() == PogoBounce.Kind.BRAKE) {
                        // 0.3.0 Ctrl brake: small hops that also bleed off the forward speed.
                        launchVelocity = new Vector3d(launchVelocity.x * BRAKE_PUSH, launchVelocity.y,
                            launchVelocity.z * BRAKE_PUSH);
                    }
                    Vector3d launchFrom = body.getPosition();
                    if (launchBlocked(store.getExternalData().getWorld(), bounding.getBoundingBox(),
                        body.getPosition(), launchVelocity, commands)) {
                        // 0.3.4: a low step (1 block) in the way: hop up onto it and keep going.
                        World world = store.getExternalData().getWorld();
                        Vector3d raised = new Vector3d(body.getPosition()).add(0, STEP_UP, 0);
                        if (CollisionModule.get().validatePosition(world, bounding.getBoundingBox(), raised,
                                new CollisionResult()) != CollisionModule.VALIDATE_INVALID
                            && !launchBlocked(world, bounding.getBoundingBox(), raised, launchVelocity, commands)) {
                            HeadRotation stepHead = chunk.getComponent(index, HeadRotation.getComponentType());
                            Rotation3f h = stepHead != null ? stepHead.getRotation() : launchRotation;
                            // 0.3.23: in animation-lean mode the body must stay upright (the pose does
                            // the lean). 0.3.22 sent the full tilt here, so the body stayed tilted while
                            // the pose leaned on top of it (DEL: "stuck at 40, then 80 when I press W").
                            Rotation3f stepRot = LEAN_MODE == 0
                                ? new Rotation3f(0f, launchRotation.yaw(), 0f) : launchRotation;
                            Teleport step = Teleport.createExact(raised, stepRot,
                                new Rotation3f(h.pitch(), h.yaw(), h.roll()));
                            state.lastSentTilt = stepRot;
                            step.withoutVelocityReset();
                            commands.putComponent(self, Teleport.getComponentType(), step);
                            state.skipTiltUntil = System.nanoTime() + 150_000_000L;
                            launchFrom = raised;   // 0.3.5: check the rest of the takeoff from up there
                            PogoLog.log("[PogoJump] " + state.riderId + " step-up onto low block");
                        } else {
                            // 0.2.8: leaning into a wall: bounce straight up instead of stopping.
                            Vector3d straight = new Vector3d(0, result.force(), 0);
                            if (!launchBlocked(world, bounding.getBoundingBox(),
                                body.getPosition(), straight, commands)) {
                                launchVelocity = straight;
                                PogoLog.log("[PogoJump] " + state.riderId + " takeoff blocked sideways: straight up");
                            }
                        }
                    }
                    if (launchBlocked(store.getExternalData().getWorld(), bounding.getBoundingBox(),
                        launchFrom, launchVelocity, commands)) {
                        bounce.rejectLaunch();
                        playRide(self, "PogoStop", commands);
                        state.restAnim = 0;
                        state.restAnimDueAt = System.nanoTime() + REST_ANIM_DELAY_NANOS;
                        PogoLog.log("[PogoJump] " + state.riderId + " blocked takeoff");
                        continue;
                    }
                    launchedThisTick = true;
                    state.lastLaunchX = launchVelocity.x;
                    state.lastLaunchZ = launchVelocity.z;
                    sendLaunch(state, velocity, launchVelocity);   // 0.3.21/0.3.22
                    state.fallFixAt = 0;
                    // 0.3.32: boing (+ skin add-on, + shine and woosh on a boost); snowman leaves snow.
                    PogoSounds.bounce(state.riderId, self,
                        result.kind() == PogoBounce.Kind.BOOST, state.lastShift, commands);
                    if (result.kind() == PogoBounce.Kind.BOOST) PogoFx.perfectStars(body.getPosition(), commands);   // 0.3.72
                    if (result.kind() == PogoBounce.Kind.BOOST) {   // 0.3.73: perfect bounce streak
                        state.perfectStreak++;
                        PlayerRef sp = commands.getComponent(self, PlayerRef.getComponentType());
                        PogoStats.best(state.riderId, sp == null ? null : sp.getUsername(), PogoStats.Stat.STREAK, state.perfectStreak, false);
                    } else {
                        state.perfectStreak = 0;
                    }
                    // 0.3.49 ice: a boost cracks 1 more stage (2 with the landing).
                    if (result.kind() == PogoBounce.Kind.BOOST)
                        PogoIce.impact(store.getExternalData().getWorld(), body.getPosition(), 1, false, state.riderId);
                    // 0.4.39: the drop picked on the Customize tab (festive skins switch to theirs when equipped).
                    switch (PogoDrops.kindFor(state.riderId)) {
                        case SNOW -> PogoSnow.bounce(store.getExternalData().getWorld(), body.getPosition());
                        case PRESENTS -> PogoPresents.bounce(store.getExternalData().getWorld(), body.getPosition(), PogoPresents.Drops.PRESENTS, PogoSounds.dropSoundAt(state.riderId));
                        case HOLIDAY -> PogoPresents.bounce(store.getExternalData().getWorld(), body.getPosition(), PogoPresents.Drops.HOLIDAY, PogoSounds.dropSoundAt(state.riderId));
                        case BAUBLES -> PogoPresents.bounce(store.getExternalData().getWorld(), body.getPosition(), PogoPresents.Drops.BAUBLES, PogoSounds.dropSoundAt(state.riderId));
                        case TREE -> PogoPresents.bounce(store.getExternalData().getWorld(), body.getPosition(), PogoPresents.Drops.TREE, PogoSounds.dropSoundAt(state.riderId));
                        default -> { }
                    }
                    puff(state, store.getExternalData().getWorld(), body.getPosition(), commands);   // 0.3.42
                    playRide(self, "PogoLaunch", commands);
                    state.restAnim = 0;
                    state.restAnimDueAt = Long.MAX_VALUE;
                    PogoLog.log("[PogoJump] " + state.riderId + " " + result.kind()
                        + " force=" + String.format(java.util.Locale.ROOT, "%.1f", result.force())
                        + " combo=" + result.combo() + " velocity=" + launchVelocity
                        + " contact=" + bounce.contactMillis() + "ms buffer=" + bounce.bufferMillis() + "ms"
                        + String.format(java.util.Locale.ROOT, " window=%d%% (drop %.1f)",
                            Math.round(bounce.windowScale() * 100), bounce.landHeight()));
                }
            }
            PogoSoundCarrier.keepPool(self, body.getPosition(), commands);   // 0.3.36
            {   // 0.3.45: headlight beam in front of where you're looking
                HeadRotation lightHead = chunk.getComponent(index, HeadRotation.getComponentType());
                float lightYaw = lightHead != null ? lightHead.getRotation().yaw() : body.getRotation().yaw();
                ModelComponent lightModel = chunk.getComponent(index, ModelComponent.getComponentType());
                // 0.4.15: third person, locked, the whole ride (sent once; handed back on getting off).
                PogoCam.update(chunk.getComponent(index, PlayerRef.getComponentType()));
                PogoLight.update(state.riderId, self, body.getPosition(), lightYaw,
                    PogoLight.pogoTexture(lightModel), store.getExternalData().getWorld(), commands);
            }
            // 0.3.33: mid-air Space only next to walls. Elsewhere the game's own air jump stopped your
            // fall and ate your momentum, so the charm (which makes Space work in the air) is only in
            // while a wall is close, and for CHARM_LINGER after.
            if (bounce != null && frame != null && frame.groundKnown()) {
                long nowCharm = System.nanoTime();
                boolean airborne = !frame.grounded() && bounce.bouncing();
                // 0.3.34: only while a kick would actually work (any wall height, not the wall you just
                // kicked, not in the kick cooldown), so Space by a wall never stalls you either.
                if (airborne && state.stunts.kickReady(store.getExternalData().getWorld(), body.getPosition(),
                        bounding.getBoundingBox(),
                        state.desiredBodyRotation != null ? state.desiredBodyRotation : body.getRotation(),
                        CHARM_EXTRA_REACH)) state.charmWallAt = nowCharm;
                // 0.4.52: also while a Pogo > Glider double tap is possible.
                state.gliderArmed = PogoGlider.armed(state.riderId, self, commands, store.getExternalData().getWorld(),
                    body.getPosition(), airborne);
                boolean want = airborne && (nowCharm - state.charmWallAt < CHARM_LINGER_NANOS || state.gliderArmed);
                if (want != state.charmOn && PogoJumpCharm.set(self, commands, want)) {
                    state.charmOn = want;
                    PogoLog.log("[PogoJump] " + state.riderId + " jump charm " + (want ? "in (wall close)" : "out"));
                }
            }
            // 0.3.30 stomp mode: crouch held in the air (while bouncing).
            boolean wasStomp = state.stompMode;
            state.stompMode = bounce != null && frame != null && frame.groundKnown() && !frame.grounded()
                && frame.crouching() && bounce.bouncing();
            if (state.stompMode && !wasStomp) state.stompStartAt = System.nanoTime();
            if (state.stompMode != wasStomp) {
                PogoLog.log("[PogoJump] " + state.riderId + " stomp mode " + (state.stompMode ? "ON" : "off"));
            }
            if (!state.stompMode) state.stompPushAt = 0;
            if (state.stompMode && !launchedThisTick) {
                stompModePush(state, frame, chunk.getComponent(index, Velocity.getComponentType()),
                    chunk.getComponent(index, HeadRotation.getComponentType()));
            } else if (state.platformArea != null && !launchedThisTick && bounce != null && bounce.bouncing()
                && frame != null && frame.groundKnown() && !frame.grounded()) {
                platformPush(state, frame, chunk.getComponent(index, Velocity.getComponentType()),
                    chunk.getComponent(index, HeadRotation.getComponentType()));
            } else {
                state.platformPushAt = 0;
            }
            // 0.3.27 stomp: coming down on a player launches them, on a mob hurts it (by fall height).
            if (bounce != null && frame != null && frame.groundKnown()) {
                if (frame.grounded()) state.stunts.landed();
                // Landing ends stomp mode, but the landing tick still counts as a stomp-mode landing.
                boolean stompLanding = state.stompMode || (wasStomp && frame.grounded());
                double rebound = state.stunts.stompTick(self, state.other, body.getPosition(), frame.grounded(),
                    launchedThisTick, stompLanding, commands, String.valueOf(state.riderId));
                int stompCoins = state.stunts.takeCoinHits();   // 0.3.54: landing on mobs / players
                if (stompCoins > 0) award(self, commands, stompCoins, "stomp", 650);   // 0.3.69: after the slam thud dies down
                Velocity v = chunk.getComponent(index, Velocity.getComponentType());
                if (rebound > 0 && v != null) {
                    Rotation3f rot = state.desiredBodyRotation != null ? state.desiredBodyRotation : body.getRotation();
                    Vector3d up = jumpVelocity(rebound, rot, state.lastShift && state.platformArea == null);
                    launchedThisTick = true;
                    state.lastLaunchX = up.x;
                    state.lastLaunchZ = up.z;
                    sendLaunch(state, v, up);
                    state.fallFixAt = 0;
                    PogoSounds.bounceOnly(state.riderId, self, commands);   // 0.3.32; 0.4.41 your Bounce sound
                    playRide(self, "PogoLaunch", commands);
                    state.restAnim = 0;
                    state.restAnimDueAt = Long.MAX_VALUE;
                }
            }
            // 0.3.22: knockback -> normal velocity handoff, then the falling speed limit.
            if (!launchedThisTick) handoff(state, frame, chunk.getComponent(index, Velocity.getComponentType()));
            // 0.3.19: falling speed limit (going up is never limited).
            limitFall(state, body, frame, launchedThisTick,
                chunk.getComponent(index, Velocity.getComponentType()));
            if (bounce != null && frame != null && !bounce.bouncing()
                && System.nanoTime() >= state.restAnimDueAt) {
                // At rest: hold the one-foot-down pose. Crouching at rest uses its own clip.
                boolean restCrouch = frame.crouching();
                int want = restCrouch ? 2 : 1;
                if (want != state.restAnim) {
                    playRide(self, restCrouch ? "PogoRestCrouch" : "PogoRest", commands);
                    state.restAnim = want;
                }
            }
            boolean atRest = bounce != null && !bounce.bouncing();
            boolean flipAllowed = frame != null && frame.groundKnown() && !frame.grounded()
                && highAboveGround(store.getExternalData().getWorld(), body.getPosition());
            // 0.3.47 (Mox's scoring): every launch starts/continues a series; airborne height
            // above the ground and full flips count while it's in the air.
            if (bounce != null) {
                Rotation3f scoreRot = state.desiredBodyRotation != null ? state.desiredBodyRotation : body.getRotation();
                if (launchedThisTick) {
                    state.flipPaid = false;   // 0.3.57: a new bounce can pay for a flip again
                    state.scoreTracker.launch(scoreRot);
                    state.scoreTracker.takeoff(scoreRot);
                } else if (state.scoreTracker.isActive()) {
                    state.scoreTracker.sampleHeight(store.getExternalData().getWorld(), body.getPosition());
                    int flipsDone = state.scoreTracker.sampleRotation(scoreRot);
                    // 0.3.57: one coin per bounce that has a flip in it (not one per spin).
                    if (flipsDone > 0 && !state.flipPaid) {
                        state.flipPaid = true;
                        award(self, commands, COINS_FLIP, "flip");
                    }
                    heightCoins(self, state, commands);
                }
            }
            updateWasdTilt(state, frame, dt, self, body,
                chunk.getComponent(index, HeadRotation.getComponentType()), commands, launchedThisTick,
                flipAllowed, atRest);
            Rotation3f current = body.getRotation();
            Rotation3f desired = state.desiredBodyRotation;
            // While WASD owns rotation, follow its target. Otherwise follow the native
            // body, including camera-driven yaw, without sending rotation teleports.
            Rotation3f r = desired != null
                ? desired : new Rotation3f(current.pitch(), current.yaw(), current.roll());
            // The rendered pogo is now an attachment on the character. Keep only the
            // invisible logical anchor near its rider so detach restores it at that location.
            // 0.3.16: the hidden pogo must stay inside the world. Above the top (y 320) the server
            // deletes it ("chunk that can't be loaded"), which knocked DEL off at ~y 330.
            Vector3d anchor = new Vector3d(body.getPosition()).add(0, -FOOT_OFFSET, 0);
            if (anchor.y > PROP_MAX_Y) anchor.y = PROP_MAX_Y;
            // 0.3.20: far above the top it stops following and waits in its (held-awake) section,
            // so it never moves into a sleeping section, which would unload it too.
            boolean frozen = body.getPosition().y > PROP_FREEZE_Y;
            if (frozen != state.propFrozen) {
                state.propFrozen = frozen;
                PogoLog.log("[PogoJump] " + state.riderId + (frozen
                    ? " above y " + (int) PROP_FREEZE_Y + ": hidden pogo waits at " + pogo.getPosition()
                    : " back below y " + (int) PROP_FREEZE_Y + ": hidden pogo follows again"));
            }
            if (!frozen) {
                pogo.setPosition(anchor);
                pogo.setRotation(new Rotation3f(0f, r.yaw(), 0f));
            }
            keepPropAwake(state, pogo, store);
        }
    }

    /** 0.3.5 test: which component hides the "Press F" prompt? Each use moves the nearest
     * placed pogo (within 6 blocks) to the next setup: 1 no collision, 2 no collision + prop,
     * 3 collision + prop, 4 back to normal (collision, no prop). */
    private static double angleGap(float a, float b) {
        return Math.abs(Math.atan2(Math.sin(a - b), Math.cos(a - b)));
    }

    /** 0.3.20: above this the hidden pogo stops following (it can't go above y 318 anyway). */
    static final double PROP_FREEZE_Y = com.hypixel.hytale.math.util.ChunkUtil.HEIGHT + 32;

    /** 0.3.20: the server only keeps world sections within 8 sections (256 blocks) of a player
     * ticking. Riding above ~y 576 left the hidden pogo (held at y 318) in a sleeping section,
     * and the server unloads every entity in a sleeping section: that's what knocked DEL off at
     * ~600. While riding, its section is pinned loaded and its sleep timer is reset every tick. */
    private static void keepPropAwake(PogoRide state, TransformComponent pogo, Store<EntityStore> store) {
        try {
            var ref = pogo.getSectionRef();
            if (ref == null || !ref.isValid()) return;
            var chunks = store.getExternalData().getWorld().getChunkStore().getStore();
            var section = chunks.getComponent(ref,
                com.hypixel.hytale.server.core.universe.world.chunk.section.ChunkSection.getComponentType());
            if (section == null) return;
            if (section != state.pinnedSection) {
                releasePin(state);
                section.addKeepLoaded();
                state.pinnedSection = section;
            }
            section.resetActiveTimer();
            section.resetKeepAlive();
        } catch (RuntimeException ex) {
            diag(state, "keepPropAwake failed: " + ex);
        }
    }

    private static void releasePin(PogoRide state) {
        if (state.pinnedSection != null) {
            state.pinnedSection.removeKeepLoaded();
            state.pinnedSection = null;
        }
    }

    /** 0.3.19: fastest you can fall while riding, in blocks/s. Going up is never limited. */
    static final double MAX_FALL_SPEED = 60.0;

    /** 0.3.21: how launches are sent to the game.
     *  0 NORMAL: like vanilla launch pads (no VelocityConfig). The bounce goes into your ordinary
     *    velocity, which has gravity and the game's own falling-speed limit, so up and down mirror
     *    each other.
     *  1 HYBRID: up/down as NORMAL, sideways push as a separate "knockback" velocity (old feel).
     *  2 OLD: everything as knockback velocity (0.3.20 and earlier). Knockback velocity is added on
     *    top of your normal velocity and barely fades in the air, while your normal velocity can only
     *    fall at ~130 blocks/s. A 127 bounce therefore left you falling at ~130 - 105 = 25 blocks/s
     *    (the "snail"), and anything that reset the knockback part near the ground made you slam. */
    static final int LAUNCH_MODE = 0;
    static final String[] LAUNCH_NAMES = { "HANDOFF (knockback, then normal once airborne)",
        "NORMAL (like launch pads)", "HYBRID (sideways as knockback)", "OLD (0.3.20, all knockback)" };
    /** 0.3.22: knockback launch, then this long later (once in the air) the up/down part moves over. */
    static final long HANDOFF_DELAY_NANOS = 120_000_000L;

    /** 0.3.30 stomp mode, every 0.1 s: dive faster, and WASD (camera-relative) pushes you sideways. */
    /** 0.4.20: platform mode air steering. WASD (relative to where you look) pushes you sideways
     *  through the air, up to PLATFORM_AIR_SPEED, so you can line up over the next platform. */
    static final double PLATFORM_AIR_ACCEL = 24.0;   // blocks/s per second, same feel as stomp mode
    static final double PLATFORM_AIR_SPEED = 7.0;    // no more pushing past this speed in the held direction

    private static void platformPush(PogoRide state, InputTrace.Frame frame, Velocity velocity, HeadRotation head) {
        if (velocity == null || head == null) return;
        long now = System.nanoTime();
        if (state.platformPushAt != 0 && now - state.platformPushAt < 100_000_000L) return;
        double dt = state.platformPushAt == 0 ? 0.1 : Math.min(0.2, (now - state.platformPushAt) / 1e9);
        state.platformPushAt = now;
        double lx = frame.localX(), lz = frame.localZ();
        double len = Math.hypot(lx, lz);
        if (len <= 1e-5) return;
        Vector3d wish = new Vector3d(lx / len, 0, lz / len).rotateY(head.getRotation().yaw());
        double[] v = horizontalSpeed(state);
        double along = v == null ? 0 : v[0] * wish.x + v[1] * wish.z;
        double room = PLATFORM_AIR_SPEED - along;
        if (room <= 0) return;
        double push = Math.min(room, PLATFORM_AIR_ACCEL * dt);
        velocity.addInstruction(new Vector3d(wish.x * push, 0, wish.z * push), new VelocityConfig(), ChangeVelocityType.Add);
    }

    private static void stompModePush(PogoRide state, InputTrace.Frame frame, Velocity velocity,
                                      HeadRotation head) {
        if (velocity == null) return;
        long now = System.nanoTime();
        if (state.stompPushAt != 0 && now - state.stompPushAt < 100_000_000L) return;
        double dt = state.stompPushAt == 0 ? 0.1 : Math.min(0.2, (now - state.stompPushAt) / 1e9);
        state.stompPushAt = now;
        // Dive: add downward speed (normal velocity) unless already near the 60 limit.
        // 0.3.31: nothing for STOMP_DIVE_DELAY after pressing crouch (time to line up with WASD),
        // then it builds up gradually (ease-in) to full strength over STOMP_DIVE_RAMP.
        double since = (now - state.stompStartAt) / 1e9 - PogoStunts.STOMP_DIVE_DELAY;
        double strength = since <= 0 ? 0 : Math.min(1.0, since / PogoStunts.STOMP_DIVE_RAMP);
        strength *= strength;
        if (strength > 0 && state.stunts.fallSpeed() < MAX_FALL_SPEED - 5) {
            velocity.addInstruction(new Vector3d(0, -PogoStunts.STOMP_DIVE_ACCEL * strength * dt, 0), null,
                ChangeVelocityType.Add);
        }
        // Steer: WASD relative to where you're looking.
        double lx = frame.localX(), lz = frame.localZ();
        double len = Math.hypot(lx, lz);
        if (len > 1e-5 && head != null) {
            Vector3d wish = new Vector3d(lx / len, 0, lz / len).rotateY(head.getRotation().yaw());
            double push = PogoStunts.STOMP_AIR_ACCEL * dt;
            velocity.addInstruction(new Vector3d(wish.x * push, 0, wish.z * push), new VelocityConfig(), ChangeVelocityType.Add);
        }
    }

    private static void sendLaunch(PogoRide state, Velocity velocity, Vector3d v) {
        sendLaunch(state, velocity, v, new VelocityConfig());
    }

    /** 0.3.29: same, with the knockback settings to use (chimney kicks: almost no air drag). */
    private static void sendLaunch(PogoRide state, Velocity velocity, Vector3d v, VelocityConfig config) {
        state.handoffAt = 0;
        state.launchConfig = config;
        switch (LAUNCH_MODE) {
            case 1 -> velocity.addInstruction(v, null, ChangeVelocityType.Set);
            case 2 -> {
                velocity.addInstruction(new Vector3d(v.x, 0, v.z), new VelocityConfig(), ChangeVelocityType.Set);
                velocity.addInstruction(new Vector3d(0, v.y, 0), null, ChangeVelocityType.Set);
            }
            case 3 -> velocity.addInstruction(v, new VelocityConfig(), ChangeVelocityType.Set);
            default -> {
                // 0.3.22 HANDOFF: launched exactly like OLD (the game's own Space jump on landing
                // can't cancel knockback), then moved over in handoff() once you're in the air.
                velocity.addInstruction(v, config, ChangeVelocityType.Set);
                state.handoffY = v.y;
                state.handoffAt = System.nanoTime() + HANDOFF_DELAY_NANOS;
            }
        }
    }

    /** 0.3.22: take the bounce's up speed out of the knockback velocity and add the same amount to
     *  your normal velocity. The total doesn't change at that moment, but from then on the game's
     *  falling-speed limit and our 60 limit apply to the whole speed (no more snail falls). */
    private static void handoff(PogoRide state, InputTrace.Frame frame, Velocity velocity) {
        if (state.handoffAt == 0 || System.nanoTime() < state.handoffAt) return;
        if (frame != null && frame.grounded()) { state.handoffAt = 0; return; }   // already back down
        if (velocity == null) return;
        state.handoffAt = 0;
        velocity.addInstruction(new Vector3d(0, -state.handoffY, 0),
            state.launchConfig != null ? state.launchConfig : new VelocityConfig(), ChangeVelocityType.Add);
        velocity.addInstruction(new Vector3d(0, state.handoffY, 0), null, ChangeVelocityType.Add);
        diag(state, "bounce speed handed over to normal velocity");
    }

    /** 0.3.19/0.3.21: when you're falling faster than MAX_FALL_SPEED, bring your downward speed back
     *  to it. Speed is measured over at least 0.1 s so packet bunching can't fake a fast fall.
     *  NORMAL: "Set" (sideways speed kept). HYBRID: "Add" only the difference, at most every 0.15 s.
     *  OLD: off (it can't work there; in 0.3.19/0.3.20 it caused the slam). */
    private static void limitFall(PogoRide state, TransformComponent body, InputTrace.Frame frame,
                                  boolean launchedThisTick, Velocity velocity) {
        if (body == null) return;
        Vector3d pos = body.getPosition();
        long now = System.nanoTime();
        if (launchedThisTick || (frame != null && frame.grounded()) || Double.isNaN(state.fallPrevY)) {
            state.fallPrevY = pos.y; state.fallPrevX = pos.x; state.fallPrevZ = pos.z; state.fallPrevAt = now;
            return;
        }
        double dt = (now - state.fallPrevAt) / 1e9;
        if (dt < 0.1) return;   // wait for a long enough window
        double vy = (pos.y - state.fallPrevY) / dt;
        double vx = (pos.x - state.fallPrevX) / dt;
        double vz = (pos.z - state.fallPrevZ) / dt;
        state.fallPrevY = pos.y; state.fallPrevX = pos.x; state.fallPrevZ = pos.z; state.fallPrevAt = now;
        if (dt > 0.3 || velocity == null || LAUNCH_MODE == 3) return;
        if (LAUNCH_MODE == 0 && state.handoffAt != 0) return;   // not handed over yet
        if (vy >= -MAX_FALL_SPEED - 2.0) return;
        if (LAUNCH_MODE == 0 || LAUNCH_MODE == 2) {
            if (now - state.fallFixAt < 150_000_000L) return;
            state.fallFixAt = now;
            velocity.addInstruction(new Vector3d(0, -MAX_FALL_SPEED - vy, 0), null, ChangeVelocityType.Add);
        } else {
            if (Math.hypot(vx, vz) > 80) { vx = 0; vz = 0; }
            velocity.addInstruction(new Vector3d(vx, -MAX_FALL_SPEED, vz), null, ChangeVelocityType.Set);
        }
        diag(state, "falling too fast: limited to " + (int) MAX_FALL_SPEED + " blocks/s");
    }


    /** 0.3.10: sideways speed over the recent flight (oldest history entry within 0.15 s), or null. */
    private static double[] horizontalSpeed(PogoRide state) {
        if (state.histCount < 2) return null;
        int n = state.histAt.length;
        int head = state.histHead;
        int oldest = head;
        for (int i = 1; i < state.histCount; i++) {
            int idx = ((head - i) % n + n) % n;
            if (state.histAt[head] - state.histAt[idx] > 150_000_000L) break;
            oldest = idx;
        }
        if (oldest == head) return null;
        double dt = (state.histAt[head] - state.histAt[oldest]) / 1e9;
        if (dt < 0.02) return null;
        double vx = (state.histX[head] - state.histX[oldest]) / dt;
        double vz = (state.histZ[head] - state.histZ[oldest]) / dt;
        if (Math.hypot(vx, vz) > 80) return null;
        return new double[] { vx, vz };
    }


    /** 0.3.22: 0 = lean by animation (ServerAction), 1 = lean by teleports (0.3.21 and earlier). */
    static final int LEAN_MODE = 0;
    static final String LEAN_NONE = "PogoLean_None";
    /** 0.3.23: 10 degree steps (the 0.12 s blend between neighbours keeps it smooth), leaning up to
     *  90 degrees in every direction, and forward/back the whole way round for flips (with up to
     *  40 degrees of side lean while flipping). 0.3.25: side flips too (roll the whole way round,
     *  up to 40 degrees forward/back lean). How far you can actually lean is still decided by
     *  the controls (PogoTiltControl.MAX_TILT), so there is room to raise it later. */
    static final int LEAN_STEP = 10, LEAN_MAX = 90, FLIP_SIDE_MAX = 40;
    static final double LEAN_RADIUS = LEAN_MAX + LEAN_STEP / 2.0;

    /** Clip name for forward f / left l degrees (tools/make_lean_grid.py writes the same names). */
    static String leanName(int f, int l) {
        return "PogoLean_F" + (f < 0 ? "n" + (-f) : f) + "_L" + (l < 0 ? "n" + (-l) : l);
    }

    static boolean inGrid(int f, int l) {
        if (f == 0 && l == 0) return false;   // that's PogoLean_None
        if (Math.abs(f) <= LEAN_MAX && Math.abs(l) <= LEAN_MAX) return Math.hypot(f, l) <= LEAN_RADIUS;
        if (Math.abs(f) > LEAN_MAX) return f > -180 && f <= 180 && Math.abs(l) <= FLIP_SIDE_MAX;
        // 0.3.25: side flips - roll the whole way round, up to 40 degrees forward/back lean
        return l > -180 && l <= 180 && Math.abs(f) <= FLIP_SIDE_MAX;
    }

    static java.util.List<String> leanGrid() {
        var names = new java.util.ArrayList<String>();
        for (int f = -170; f <= 180; f += LEAN_STEP)
            for (int l = -170; l <= 180; l += LEAN_STEP)
                if (inGrid(f, l)) names.add(leanName(f, l));
        return names;
    }

    /** Pose for a body tilt (negative pitch = forward, positive roll = left). Always returns a pose:
     *  flips are poses too now, so there is no switching to teleports mid-flip any more. */
    static String leanClip(Rotation3f tilt) {
        int[] a = leanAngles(tilt);
        return a[0] == 0 && a[1] == 0 ? LEAN_NONE : leanName(a[0], a[1]);
    }

    /** 0.4.2: the pose shown for a lean, in degrees: {forward, left} (the clip's F and L). */
    static int[] leanAngles(Rotation3f tilt) {
        double f = -Math.toDegrees(Math.atan2(Math.sin(tilt.pitch()), Math.cos(tilt.pitch())));
        double l = Math.toDegrees(Math.atan2(Math.sin(tilt.roll()), Math.cos(tilt.roll())));
        int qf, ql;
        double half = LEAN_MAX + LEAN_STEP / 2.0;
        if (Math.abs(f) <= half && Math.abs(l) <= half) {
            double len = Math.hypot(f, l);
            if (len > LEAN_MAX) { f *= LEAN_MAX / len; l *= LEAN_MAX / len; }
            qf = (int) Math.round(f / LEAN_STEP) * LEAN_STEP;
            ql = (int) Math.round(l / LEAN_STEP) * LEAN_STEP;
            while (Math.hypot(qf, ql) > LEAN_RADIUS) {
                if (Math.abs(qf) >= Math.abs(ql)) qf -= Integer.signum(qf) * LEAN_STEP;
                else ql -= Integer.signum(ql) * LEAN_STEP;
            }
        } else if (Math.abs(f) >= Math.abs(l)) {   // front/back flip
            l = Math.max(-FLIP_SIDE_MAX, Math.min(FLIP_SIDE_MAX, l));
            qf = (int) Math.round(f / LEAN_STEP) * LEAN_STEP;
            if (qf <= -180) qf = 180;
            ql = (int) Math.round(l / LEAN_STEP) * LEAN_STEP;
        } else {                                     // 0.3.25 side flip
            f = Math.max(-FLIP_SIDE_MAX, Math.min(FLIP_SIDE_MAX, f));
            ql = (int) Math.round(l / LEAN_STEP) * LEAN_STEP;
            if (ql <= -180) ql = 180;
            qf = (int) Math.round(f / LEAN_STEP) * LEAN_STEP;
        }
        return new int[] { qf, ql };
    }

    /** 0.3.23: once a second (and whenever they disagree) log the physics lean, the pose shown and
     *  the body's own tilt. In animation mode the body should always read 0/0. */
    private static void leanDebug(PogoRide state, Rotation3f tilt, TransformComponent body, boolean mismatch) {
        long now = System.nanoTime();
        if (!mismatch && now - state.leanLogAt < 1_000_000_000L) return;
        if (mismatch && now - state.leanLogAt < 250_000_000L) return;
        state.leanLogAt = now;
        Rotation3f b = body.getRotation();
        PogoLog.log(String.format(java.util.Locale.ROOT,
            "[PogoLean] %s physics F%.0f L%.0f | pose %s | body pitch %.1f roll %.1f%s",
            state.riderId, -Math.toDegrees(tilt.pitch()), Math.toDegrees(tilt.roll()), state.leanClip,
            Math.toDegrees(b.pitch()), Math.toDegrees(b.roll()), mismatch ? "  OUT OF SYNC -> body set upright" : ""));
    }

    /** The upright pose (the lean grid covers every other angle). */
    static final String[] LEAN_POSES = { LEAN_NONE };

    /** Per-rider input bridge: packet thread records events, world thread owns jump state. */
    public static final class InputTrace implements PlayerPacketFilter {
        private final ConcurrentHashMap<UUID, Sample> states = new ConcurrentHashMap<>();

        private static final class Sample {
            String description = "";
            final byte lockedSlot;
            boolean slotResync;
            Sample(byte lockedSlot) { this.lockedSlot = lockedSlot; }
            boolean groundKnown;
            boolean onGround;
            boolean crouching;
            boolean shift;         // 0.2.7: Shift (sprint/walk state) = dismount
            String lastStates = "";
            boolean usePressed;    // 0.2.7: F while riding
            boolean dismountPressed; // 0.3.47: right click or Tab while riding = open the pogo menu
            boolean lightPressed;    // 0.3.46: Q (Ability 1) toggles the headlight
            long qHoldStart, qLastSeen;   // 0.3.62: Q hold tracking (tap = light, hold = menu)
            boolean qMenuDone;
            int qRepeatLogged;
            final java.util.Map<String, Integer> packetCounts = new java.util.TreeMap<>();
            long packetReportAt;
            double localX;
            double localZ;
            long directionAt;
            boolean directionKnown;
            long directionStartedAt;
            // Smoothed time between Held direction samples. Decides how long a sample counts
            // as "still held" so a released key stops tilting quickly.
            double gapEma = 350_000_000.0;
            boolean wishing;
            boolean jumping;
            byte extraJumpsUsed;   // 0.3.28 test
            boolean directionConsumed;
            boolean directionGrounded;
            final ArrayList<TiltPulse> pulses = new ArrayList<>();
            long diagnosticStart;
            long diagnosticSamples;
            long diagnosticGapSum;
            long diagnosticMaxGap;
            long diagnosticTaps;
            String lastDirectionReport = "";
            final ArrayList<Event> events = new ArrayList<>();
            int pendingPresses;
        }

        // Null type denotes a ground-state transition; otherwise this is a fresh press.
        record Event(InteractionType type, boolean onGround, long time) {}
        record TiltPulse(double x, double z, boolean grounded, float seconds) {}
        record Frame(List<Event> events, boolean groundKnown, boolean grounded,
                     long capturedAt, double localX, double localZ, List<TiltPulse> pulses,
                     boolean crouching, boolean shift, boolean usePressed, boolean dismountPressed,
                     boolean lightPressed) {}

        Sample activate(UUID id, byte slot) {
            Sample sample = new Sample(slot);
            states.put(id, sample);
            PogoLog.log("[PogoTilt] Input session activated for " + id);
            return sample;
        }

        boolean consumeSlotResync(UUID id) {
            Sample sample = states.get(id);
            if (sample == null) return false;
            synchronized (sample) {
                boolean result = sample.slotResync;
                sample.slotResync = false;
                return result;
            }
        }
        void deactivate(UUID id, Sample expected) {
            if (id != null && expected != null) states.remove(id, expected);
        }
        public void clear() { states.clear(); }

        Frame drainEvents(UUID id, Sample expected) {
            if (id == null || expected == null || states.get(id) != expected) return null;
            synchronized (expected) {
                long now = System.nanoTime();
                // 0.3.63: Q flips the light on the press; held 1 s it flips back and opens the menu.
                if (expected.qHoldStart != 0) {
                    if (now - expected.qLastSeen > Q_RELEASE_NANOS) {
                        expected.qHoldStart = 0;         // released
                    } else if (!expected.qMenuDone && now - expected.qHoldStart >= Q_HOLD_MENU_NANOS) {
                        expected.qMenuDone = true;       // held long enough (repeats can be slow)
                        expected.lightPressed = !expected.lightPressed;   // undo the press's light flip
                        expected.dismountPressed = true; // = open the menu this tick
                    }
                }
                // Held has no deliberate runtime delay. Stop rotating if updates cease.
                long window = (long) Math.max(70_000_000.0, Math.min(400_000_000.0, expected.gapEma * 1.6));
                boolean freshDirection = expected.directionKnown
                    && now - expected.directionAt <= window;
                Frame frame = new Frame(List.copyOf(expected.events), expected.groundKnown,
                    expected.groundKnown && expected.onGround, now,
                    freshDirection ? expected.localX : 0.0, freshDirection ? expected.localZ : 0.0,
                    List.copyOf(expected.pulses), expected.crouching, expected.shift, expected.usePressed,
                    expected.dismountPressed, expected.lightPressed);
                expected.usePressed = false;
                expected.dismountPressed = false;
                expected.lightPressed = false;
                if (expected.groundKnown) {
                    if (freshDirection && PogoTiltControl.hasInput(expected.localX, expected.localZ))
                        expected.directionConsumed = true;
                    expected.pulses.clear();
                }
                if (expected.diagnosticStart != 0 && now - expected.diagnosticStart >= 2_000_000_000L) {
                    long count = expected.diagnosticSamples;
                    double avgMs = count == 0 ? 0 : expected.diagnosticGapSum / (double) count / 1e6;
                    if (PogoLog.verbose) System.out.printf(java.util.Locale.ROOT,
                        "[PogoTilt] %s input samples=%d avgGap=%.1fms maxGap=%.1fms savedTaps=%d holdWindow=%dms%n",
                        id, count, avgMs, expected.diagnosticMaxGap / 1e6, expected.diagnosticTaps, window / 1_000_000L);
                    expected.diagnosticStart = now;
                    expected.diagnosticSamples = 0;
                    expected.diagnosticGapSum = 0;
                    expected.diagnosticMaxGap = 0;
                    expected.diagnosticTaps = 0;
                }
                expected.events.clear();
                expected.pendingPresses = 0;
                return frame;
            }
        }

        // The same packet object can reach us twice: once through PacketAdapters (netty transport)
        // and once through PogoPacketHook (every transport). Process it only once.
        private volatile Packet lastFiltered;

        /** PacketAdapters path. Only called on the older netty transport. */
        @Override public boolean test(@Nonnull PlayerRef player, @Nonnull Packet packet) {
            lastFiltered = packet;
            return process(player, packet, "filter");
        }

        /** PogoPacketHook path. Returns true to drop the packet. */
        boolean observe(@Nonnull PlayerRef player, @Nonnull Packet packet) {
            if (packet == lastFiltered) return false;
            return process(player, packet, "hook");
        }

        boolean hasSession(UUID id) { return id != null && states.containsKey(id); }

        private boolean process(@Nonnull PlayerRef player, @Nonnull Packet packet, String via) {
            Sample sample = states.get(player.getUuid());
            if (sample == null) return false;
            synchronized (sample) {
                // Diagnostics: which packet types reach the filter while riding (summary every 2 s).
                sample.packetCounts.merge(packet.getClass().getSimpleName(), 1, Integer::sum);
                long nowReport = System.nanoTime();
                if (sample.packetReportAt == 0) sample.packetReportAt = nowReport;
                if (nowReport - sample.packetReportAt >= 2_000_000_000L) {
                    PogoLog.log("[PogoJump] " + player.getUuid() + " packets(2s, via " + via + "): "
                        + sample.packetCounts);
                    sample.packetCounts.clear();
                    sample.packetReportAt = nowReport;
                }
                // Refuse slot changes server-side and correct the client's predicted selection
                // on the next world tick. Also protect the temporary item from inventory moves.
                if (packet instanceof SetActiveSlot slot) {
                    if (slot.inventorySectionId != InventoryComponent.HOTBAR_SECTION_ID
                        || slot.activeSlot != sample.lockedSlot) {
                        sample.slotResync = true;
                        return true;
                    }
                    return false;
                }
                // 0.3.47: Tab (inventory) while riding opens the pogo menu instead (like right click).
                // 0.3.60: Tab is the normal inventory again; the pogo menu is on middle click.
                if (packet.getClass().getPackageName().equals("com.hypixel.hytale.protocol.packets.inventory")) {
                    sample.slotResync = true;
                    return true;
                }
                if (packet instanceof ClientMovement movement) {
                    // Diagnostics for a possible faster WASD source: does the client report
                    // its wish movement while riding (movement speed is locked to zero)?
                    if (movement.wishMovement != null) {
                        boolean wishing = Math.hypot(movement.wishMovement.x, movement.wishMovement.z) > 1e-4;
                        if (wishing != sample.wishing) {
                            sample.wishing = wishing;
                            if (PogoLog.verbose) System.out.printf(java.util.Locale.ROOT, "[PogoTilt] %s wishMovement=(%.3f, %.3f, %.3f)%n",
                                player.getUuid(), movement.wishMovement.x, movement.wishMovement.y, movement.wishMovement.z);
                        }
                    }
                    MovementStates s = movement.movementStates;
                    if (s != null) {
                        String value = "ground=" + s.onGround + " jumping=" + s.jumping
                            + " falling=" + s.falling;
                        if (!sample.description.equals(value)) {
                            PogoLog.log("[PogoAttach] ClientMovement " + value);
                            sample.description = value;
                        }
                        if (!sample.groundKnown || sample.onGround != s.onGround) {
                            sample.events.add(new Event(null, s.onGround, System.nanoTime()));
                        }
                        sample.groundKnown = true;
                        sample.onGround = s.onGround;
                        sample.crouching = s.crouching || s.forcedCrouching;
                        String keys = "sprinting=" + s.sprinting + " walking=" + s.walking + " running=" + s.running
                            + " crouching=" + s.crouching + " idle=" + s.idle + " horizontalIdle=" + s.horizontalIdle
                            + " sliding=" + s.sliding + " rolling=" + s.rolling + " gliding=" + s.gliding;
                        if (!keys.equals(sample.lastStates)) {
                            PogoLog.log("[PogoJump] " + player.getUuid() + " states " + keys);
                            sample.lastStates = keys;
                        }
                        boolean shift = s.sprinting || s.walking;
                        if (shift != sample.shift) {
                            PogoLog.log("[PogoJump] " + player.getUuid() + " shift=" + shift
                                + " (sprinting=" + s.sprinting + " walking=" + s.walking + ")");
                        }
                        sample.shift = shift;
                        // Space: the client reports a jump when it actually jumps (on the ground, or
                        // from the jump buffer at touchdown). Treat each new jump as a bounce press.
                        // 0.2.9: only jumps that start on the ground are Space presses. "jumping" while
                        // already airborne is the game's rising state after a launch, not a key press.
                        if (s.jumping && !sample.jumping && s.onGround && sample.pendingPresses < 32) {
                            PogoLog.log("[PogoJump] " + player.getUuid() + " space (jump) ground=" + s.onGround);
                            sample.events.add(new Event(InteractionType.Primary, s.onGround, System.nanoTime()));
                            sample.pendingPresses++;
                        }
                        sample.jumping = s.jumping;
                        // 0.3.28 test: a mid-air jump from the hidden jump charm = Space in the air.
                        if (s.extraJumpsUsed != sample.extraJumpsUsed) {
                            if (!s.onGround && s.extraJumpsUsed != 0 && sample.pendingPresses < 32) {
                                PogoLog.log("[PogoJump] " + player.getUuid() + " MID-AIR SPACE (extra jump "
                                    + s.extraJumpsUsed + ")");
                                sample.events.add(new Event(InteractionType.Primary, false, System.nanoTime()));
                                sample.pendingPresses++;
                            }
                            sample.extraJumpsUsed = s.extraJumpsUsed;
                        }
                    }
                } else if (packet instanceof SyncInteractionChains chains && chains.updates != null) {
                    for (var update : chains.updates) {
                        if (update == null) continue;
                        if (update.interactionType == InteractionType.Held) {
                            if (update.itemInHandId != null && !INPUT_ITEM.equals(update.itemInHandId)) continue;
                            if (update.interactionData != null) {
                                for (var data : update.interactionData) {
                                    // Only the MovementCondition operation carries valid direction.
                                    // Later Simple/branch operations default to None.
                                    if (data == null || data.operationCounter != 0
                                        || data.movementDirection == null) continue;
                                    var direction = data.movementDirection;
                                    double x = switch (direction) {
                                        case Left, ForwardLeft, BackLeft -> -1.0;
                                        case Right, ForwardRight, BackRight -> 1.0;
                                        default -> 0.0;
                                    };
                                    double z = switch (direction) {
                                        case Forward, ForwardLeft, ForwardRight -> -1.0;
                                        case Back, BackLeft, BackRight -> 1.0;
                                        default -> 0.0;
                                    };
                                    long now = System.nanoTime();
                                    if (sample.diagnosticStart == 0) sample.diagnosticStart = now;
                                    if (sample.directionKnown) {
                                        long gap = Math.max(0, now - sample.directionAt);
                                        sample.diagnosticSamples++;
                                        sample.diagnosticGapSum += gap;
                                        sample.diagnosticMaxGap = Math.max(sample.diagnosticMaxGap, gap);
                                        sample.gapEma = sample.gapEma * 0.8 + Math.min(gap, 1_000_000_000L) * 0.2;
                                    }
                                    if (!sample.directionKnown || x != sample.localX || z != sample.localZ) {
                                        if (sample.directionKnown && !sample.directionConsumed
                                            && PogoTiltControl.hasInput(sample.localX, sample.localZ)
                                            && sample.pulses.size() < 32) {
                                            // Preserve a quick tap even when network batching gives
                                            // press and release effectively identical timestamps.
                                            float duration = (float) Math.max(1.0 / 60.0,
                                                Math.min(0.1, (now - sample.directionStartedAt) / 1e9));
                                            sample.pulses.add(new TiltPulse(sample.localX, sample.localZ,
                                                sample.directionGrounded, duration));
                                            sample.diagnosticTaps++;
                                            if (PogoLog.verbose) System.out.printf(java.util.Locale.ROOT,
                                                "[PogoTilt] %s preserved short input %s (%.1fms)%n",
                                                player.getUuid(), sample.lastDirectionReport, duration * 1000);
                                        }
                                        sample.directionStartedAt = now;
                                        sample.directionConsumed = false;
                                        sample.directionGrounded = sample.onGround;
                                        sample.localX = x;
                                        sample.localZ = z;
                                    }
                                    sample.directionAt = now;
                                    sample.directionKnown = true;
                                    String report = direction.name();
                                    if (!report.equals(sample.lastDirectionReport)) {
                                        sample.lastDirectionReport = report;
                                        PogoLog.log("[PogoTilt] " + player.getUuid()
                                            + " direction=" + report);
                                    }
                                }
                            }
                            continue;
                        }
                        if (!update.initial) continue;
                        PogoLog.log("[PogoAttach] Interaction " + update.interactionType);
                        if (update.interactionType == InteractionType.Use) sample.usePressed = true;
                        // 0.3.53: right click gets off again (like F); Tab opens the menu.
                        if (update.interactionType == InteractionType.Secondary) sample.usePressed = true;
                        // 0.3.60: middle click (Pick) opens the pogo menu. It opens nothing on the client,
                        // so there's no inventory flash like Tab had.
                        if (update.interactionType == InteractionType.Pick) {
                            PogoLog.log("[PogoJump] " + player.getUuid() + " " + update.interactionType + " while riding: pogo menu");
                            openMenuFromTab(player);
                        }
                        // 0.3.46: Q (Ability 1) toggles the headlight (E never reaches the server while riding).
                        if (update.interactionType == InteractionType.Ability1
                            || update.interactionType == InteractionType.Ability2) {
                            // 0.3.62: holding Q makes the client resend it every ~0.1 s. A press that
                            // keeps coming back is one hold: tap = light (on release), hold 2 s = menu.
                            long nowQ = System.nanoTime();
                            if (sample.qHoldStart == 0 || nowQ - sample.qLastSeen > Q_RELEASE_NANOS) {
                                sample.qHoldStart = nowQ;
                                sample.qMenuDone = false;
                                sample.lightPressed = !sample.lightPressed;   // 0.3.63: the light flips on the press itself
                            } else if (sample.qRepeatLogged < 3) {
                                sample.qRepeatLogged++;
                                PogoLog.log("[PogoJump] " + player.getUuid() + " Q repeat after "
                                    + (nowQ - sample.qLastSeen) / 1_000_000 + " ms");
                            }
                            sample.qLastSeen = nowQ;
                            if (!sample.qMenuDone && nowQ - sample.qHoldStart >= Q_HOLD_MENU_NANOS) {
                                sample.qMenuDone = true;
                                sample.lightPressed = !sample.lightPressed;   // undo the press's light flip
                                PogoLog.log("[PogoJump] " + player.getUuid() + " held Q: pogo menu");
                                openMenuFromTab(player);
                            }
                        }
                        if (update.interactionType == InteractionType.Primary
                            && sample.pendingPresses < 32) {
                            sample.events.add(new Event(update.interactionType,
                                sample.onGround, System.nanoTime()));
                            sample.pendingPresses++;
                        }
                    }
                }
            }
            return false;
        }
    }
}
