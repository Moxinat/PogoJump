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
    long lastMountJumpReleases;
    private boolean jumpReleasePending;
    private boolean groundedAtRelease;
    private boolean onGround;

    public float getForward() { return forward; }
    public float getSideways() { return sideways; }
    public boolean isJumpPressed() { return jumpPressed; }
    public boolean isOnGround() { return onGround; }
    public boolean wasGroundedAtRelease() { return groundedAtRelease; }

    /** Consume at most one release per input snapshot; never replay an airborne release. */
    public boolean consumeJumpRelease() {
        boolean pending = jumpReleasePending;
        jumpReleasePending = false;
        return pending;
    }

    void updateJumpRelease(long releases, boolean onGround, boolean groundedAtRelease) {
        this.onGround = onGround;
        if (releases != lastMountJumpReleases) {
            lastMountJumpReleases = releases;
            jumpReleasePending = true;
            this.groundedAtRelease = groundedAtRelease;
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
        lastMountJumpReleases = 0;
        jumpReleasePending = false;
        groundedAtRelease = false;
        onGround = false;
    }

    @Nonnull
    @Override
    public PogoInputComponent clone() {
        // Do not share a live network session with a cloned entity.
        return new PogoInputComponent();
    }
}
