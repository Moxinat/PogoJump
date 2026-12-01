package dev.moxinat.pogojump.input;

import com.hypixel.hytale.component.Component;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import javax.annotation.Nonnull;
import java.util.UUID;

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

    public float getForward() { return forward; }
    public float getSideways() { return sideways; }
    public boolean isJumpPressed() { return jumpPressed; }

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
    }

    @Nonnull
    @Override
    public PogoInputComponent clone() {
        // Do not share a live network session with a cloned entity.
        return new PogoInputComponent();
    }
}
