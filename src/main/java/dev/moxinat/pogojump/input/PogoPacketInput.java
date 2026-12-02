package dev.moxinat.pogojump.input;

import com.hypixel.hytale.protocol.Direction;
import com.hypixel.hytale.protocol.MovementStates;
import com.hypixel.hytale.protocol.Packet;
import com.hypixel.hytale.protocol.Position;
import com.hypixel.hytale.protocol.packets.entities.MountMovement;
import com.hypixel.hytale.protocol.packets.player.ClientMovement;
import com.hypixel.hytale.server.core.io.adapter.PlayerPacketFilter;
import com.hypixel.hytale.server.core.universe.PlayerRef;

import javax.annotation.Nonnull;
import java.util.UUID;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/** Read-only network-thread bridge. Never modifies or cancels native movement packets. */
public final class PogoPacketInput implements PlayerPacketFilter {
    private static final long SESSION_TIMEOUT = TimeUnit.MILLISECONDS.toNanos(500);
    private final ConcurrentHashMap<UUID, Session> sessions = new ConcurrentHashMap<>();

    Session activate(UUID rider) {
        long now = System.nanoTime();
        sessions.entrySet().removeIf(entry -> now - entry.getValue().heartbeat > SESSION_TIMEOUT);
        Session session = new Session();
        sessions.put(rider, session);
        return session;
    }

    boolean refresh(UUID rider, Session session) {
        if (sessions.get(rider) != session) return false;
        session.heartbeat = System.nanoTime();
        return true;
    }

    void deactivate(UUID rider, Session session) {
        if (rider != null && session != null) sessions.remove(rider, session);
    }

    public void clear() {
        sessions.clear();
    }

    @Override
    public boolean test(@Nonnull PlayerRef player, @Nonnull Packet packet) {
        if (!(packet instanceof MountMovement) && !(packet instanceof ClientMovement)) return false;
        UUID rider = player.getUuid();
        Session session = sessions.get(rider);
        if (session == null) return false;
        if (System.nanoTime() - session.heartbeat > SESSION_TIMEOUT) {
            sessions.remove(rider, session);
            return false;
        }
        synchronized (session) {
            if (packet instanceof MountMovement mount) {
                Direction rotation = mount.bodyOrientation;
                if (mount.movementStates != null) {
                    boolean jumping = mount.movementStates.jumping;
                    boolean ground = mount.movementStates.onGround;
                    boolean press = session.mountGroundKnown && jumping && !session.mountJumping;
                    boolean groundedAtPress = ground || (session.mountGroundKnown && session.mountOnGround);
                    if (press) session.mountJumpEdges++;
                    if (!session.mountGroundKnown || ground != session.mountOnGround || press) {
                        session.jumpEvents.add(new JumpEvent(System.nanoTime(), ground, press, groundedAtPress));
                    }
                    session.mountGroundKnown = true;
                    session.mountJumping = jumping;
                    session.mountOnGround = ground;
                }
                // Observe native orientation without changing it.
                session.mount = new MountSample(
                    rotation == null ? null : new Angles(rotation.yaw, rotation.pitch, rotation.roll),
                    flags(mount.movementStates),
                    mount.movementStates == null ? null : mount.movementStates.jumping);
            } else if (packet instanceof ClientMovement client) {
                Position wish = client.wishMovement;
                MovementStates states = client.riderMovementStates != null
                    ? client.riderMovementStates : client.movementStates;
                if (states != null) {
                    if (states.jumping && !session.clientJumping) session.clientJumpEdges++;
                    session.clientJumping = states.jumping;
                }
                session.client = new ClientSample(
                    wish == null ? null : new Wish(wish.x, wish.y, wish.z),
                    flags(states), states == null ? null : states.jumping);
            }
        }
        return false;
    }

    private static String flags(MovementStates states) {
        if (states == null) return "none";
        return "idle=" + states.idle + " walking=" + states.walking
            + " running=" + states.running + " jumping=" + states.jumping
            + " ground=" + states.onGround + " falling=" + states.falling;
    }

    static final class Session {
        volatile long heartbeat = System.nanoTime();
        private MountSample mount;
        private ClientSample client;
        private boolean mountJumping, clientJumping;
        private long mountJumpEdges, clientJumpEdges;
        private boolean mountOnGround, mountGroundKnown;
        private final ArrayList<JumpEvent> jumpEvents = new ArrayList<>();

        synchronized List<JumpEvent> drainJumpEvents() {
            List<JumpEvent> result = List.copyOf(jumpEvents);
            jumpEvents.clear();
            return result;
        }

        synchronized Snapshot snapshot() {
            return new Snapshot(mount, client, mountJumpEdges, clientJumpEdges,
                mountOnGround);
        }
    }

    public record JumpEvent(long timeNanos, boolean onGround, boolean pressed, boolean groundedAtPress) {}
    record Angles(float yaw, float pitch, float roll) {}
    record Wish(double x, double y, double z) {}
    record MountSample(Angles angles, String states, Boolean jumping) {}
    record ClientSample(Wish wish, String states, Boolean jumping) {}
    record Snapshot(MountSample mount, ClientSample client,
                    long mountJumpEdges, long clientJumpEdges,
                    boolean mountOnGround) {}
}
