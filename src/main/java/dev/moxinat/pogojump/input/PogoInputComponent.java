package dev.moxinat.pogojump.input;

import com.hypixel.hytale.component.Component;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import javax.annotation.Nonnull;
import java.util.UUID;

/** Transient input state on the pogo entity; never serialized. */
public final class PogoInputComponent implements Component<EntityStore> {
    UUID riderId;
    float forward;
    float sideways;
    boolean jumpPressed;
    boolean wishSeen;
    boolean jumpStateSeen;
    boolean bodyFiltered;

    public float getForward() { return forward; }
    public float getSideways() { return sideways; }
    public boolean isJumpPressed() { return jumpPressed; }

    void reset(UUID riderId) {
        this.riderId = riderId;
        forward = 0;
        sideways = 0;
        jumpPressed = false;
        wishSeen = false;
        jumpStateSeen = false;
        bodyFiltered = false;
    }

    @Nonnull
    @Override
    public PogoInputComponent clone() {
        PogoInputComponent copy = new PogoInputComponent();
        copy.riderId = riderId;
        copy.forward = forward;
        copy.sideways = sideways;
        copy.jumpPressed = jumpPressed;
        copy.wishSeen = wishSeen;
        copy.jumpStateSeen = jumpStateSeen;
        copy.bodyFiltered = bodyFiltered;
        return copy;
    }
}
