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
    private long lastConsumedJumpEdges;
    private boolean jumpPressPending;
    private boolean groundedAtPress;
    private boolean onGround;

    public float getForward() { return forward; }
    public float getSideways() { return sideways; }
    public boolean isJumpPressed() { return jumpPressed; }
    public boolean isOnGround() { return onGround; }
    public boolean wasGroundedAtPress() { return groundedAtPress; }

    /** Consume at most one press per input snapshot; never replay an airborne press. */
    public boolean consumeJumpPress() {
        boolean pending = jumpPressPending;
        jumpPressPending = false;
        return pending;
    }

    void updateJumpPress(long presses, boolean onGround, boolean groundedAtPress) {
        this.onGround = onGround;
        if (presses != lastConsumedJumpEdges) {
            lastConsumedJumpEdges = presses;
            jumpPressPending = true;
            this.groundedAtPress = groundedAtPress;
        }
    }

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
        lastConsumedJumpEdges = 0;
        jumpPressPending = false;
        groundedAtPress = false;
        onGround = false;
    }

    @Nonnull
    @Override
    public PogoInputComponent clone() {
        // Do not share a live network session with a cloned entity.
        return new PogoInputComponent();
    }
}
