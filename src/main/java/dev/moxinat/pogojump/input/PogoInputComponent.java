package dev.moxinat.pogojump.input;

import com.hypixel.hytale.component.Component;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import javax.annotation.Nonnull;
import java.util.UUID;
import java.util.List;
import dev.moxinat.pogojump.jump.PogoJumpProgression;

/** Transient input state on the pogo entity; never serialized. */
public final class PogoInputComponent implements Component<EntityStore> {
    UUID riderId;
    PogoPacketInput.Session session;
    float forward;
    float sideways;
    boolean jumpPressed;
    String lastMountLog;
    String lastClientLog;
    float logElapsed;
    long lastMountJumpEdges, lastClientJumpEdges;
    private boolean onGround;
    private PogoJumpProgression progression = new PogoJumpProgression();

    public float getForward() { return forward; }
    public float getSideways() { return sideways; }
    public boolean isJumpPressed() { return jumpPressed; }
    public boolean isOnGround() { return onGround; }

    public PogoJumpProgression getProgression() { return progression; }

    public List<PogoPacketInput.JumpEvent> drainJumpEvents() {
        return session == null ? List.of() : session.drainJumpEvents();
    }

    void updateGround(boolean onGround) { this.onGround = onGround; }

    void reset(UUID riderId, PogoPacketInput.Session session) {
        this.riderId = riderId;
        this.session = session;
        forward = 0;
        sideways = 0;
        jumpPressed = false;
        lastMountLog = null;
        lastClientLog = null;
        logElapsed = 0.25f;
        lastMountJumpEdges = lastClientJumpEdges = 0;
        progression = new PogoJumpProgression();
        onGround = false;
    }

    @Nonnull
    @Override
    public PogoInputComponent clone() {
        // Do not share a live network session with a cloned entity.
        return new PogoInputComponent();
    }
}
