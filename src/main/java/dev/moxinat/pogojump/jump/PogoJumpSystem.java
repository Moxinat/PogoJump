package dev.moxinat.pogojump.jump;

import com.hypixel.hytale.builtin.mounts.NPCMountComponent;
import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.dependency.Dependency;
import com.hypixel.hytale.component.dependency.Order;
import com.hypixel.hytale.component.dependency.SystemDependency;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.tick.EntityTickingSystem;
import com.hypixel.hytale.protocol.ChangeVelocityType;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.modules.physics.component.Velocity;
import com.hypixel.hytale.server.core.modules.splitvelocity.VelocityConfig;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import dev.moxinat.pogojump.input.PogoInputComponent;
import dev.moxinat.pogojump.input.PogoInputSystem;
import org.joml.Vector3d;

import javax.annotation.Nonnull;
import java.util.Set;

/** First jump PoC: one constant vertical impulse per grounded release. */
public final class PogoJumpSystem extends EntityTickingSystem<EntityStore> {
    private static final double JUMP_SPEED = 8.0;
    private final ComponentType<EntityStore, PogoInputComponent> inputType;

    public PogoJumpSystem(ComponentType<EntityStore, PogoInputComponent> inputType) {
        this.inputType = inputType;
    }

    @Nonnull
    @Override
    public Query<EntityStore> getQuery() {
        return Query.and(inputType, NPCMountComponent.getComponentType());
    }

    @Nonnull
    @Override
    public Set<Dependency<EntityStore>> getDependencies() {
        return Set.of(new SystemDependency<>(Order.AFTER, PogoInputSystem.class));
    }

    @Override
    public void tick(float dt, int index, @Nonnull ArchetypeChunk<EntityStore> chunk,
                     @Nonnull Store<EntityStore> store, @Nonnull CommandBuffer<EntityStore> commands) {
        PogoInputComponent input = chunk.getComponent(index, inputType);
        NPCMountComponent mount = chunk.getComponent(index, NPCMountComponent.getComponentType());
        if (input == null || mount == null || !input.consumeJumpRelease()) return;

        PlayerRef rider = mount.getOwnerPlayerRef();
        if (rider == null) return;
        Ref<EntityStore> riderEntity = rider.getReference();
        if (riderEntity == null || !riderEntity.isValid() || riderEntity.getStore() != store) return;

        if (!input.wasGroundedAtRelease() || !input.isOnGround()) {
            chat(rider, "Release ignored: not grounded.");
            return;
        }

        // Test the player-side velocity instruction first: legacy NPC mounts are client-driven.
        Velocity velocity = store.getComponent(riderEntity, Velocity.getComponentType());
        if (velocity == null) {
            chat(rider, "Release detected, but rider has no Velocity component.");
            return;
        }

        velocity.addInstruction(new Vector3d(0, JUMP_SPEED, 0), new VelocityConfig(), ChangeVelocityType.Set);
        chat(rider, "Release detected; rider vertical velocity instruction = " + JUMP_SPEED);
    }

    private static void chat(PlayerRef player, String message) {
        player.sendMessage(Message.raw("[PogoJump] " + message));
    }
}
