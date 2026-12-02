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
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.entity.entities.player.movement.MovementManager;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import dev.moxinat.pogojump.input.PogoInputComponent;
import dev.moxinat.pogojump.input.PogoInputSystem;
import javax.annotation.Nonnull;
import java.util.Locale;
import java.util.Set;

/** Updates only the rider's native movement settings; never applies custom physics. */
public final class PogoJumpSystem extends EntityTickingSystem<EntityStore> {
    private final ComponentType<EntityStore, PogoInputComponent> inputType;

    public PogoJumpSystem(ComponentType<EntityStore, PogoInputComponent> inputType) {
        this.inputType = inputType;
    }

    @Nonnull @Override public Query<EntityStore> getQuery() {
        return Query.and(inputType, NPCMountComponent.getComponentType());
    }

    @Nonnull @Override public Set<Dependency<EntityStore>> getDependencies() {
        return Set.of(new SystemDependency<>(Order.AFTER, PogoInputSystem.class));
    }

    @Override public void tick(float dt, int index, @Nonnull ArchetypeChunk<EntityStore> chunk,
            @Nonnull Store<EntityStore> store, @Nonnull CommandBuffer<EntityStore> commands) {
        PogoInputComponent input = chunk.getComponent(index, inputType);
        NPCMountComponent mount = chunk.getComponent(index, NPCMountComponent.getComponentType());
        if (input == null || mount == null) return;
        PlayerRef rider = mount.getOwnerPlayerRef();
        if (rider == null) return;
        Ref<EntityStore> riderEntity = rider.getReference();
        if (riderEntity == null || !riderEntity.isValid() || riderEntity.getStore() != store) return;

        MovementManager movement = store.getComponent(riderEntity, MovementManager.getComponentType());
        if (movement == null || movement.getSettings() == null) return;

        PogoJumpProgression progression = input.getProgression();
        // Capture the clock before draining so a concurrently received packet cannot
        // cause us to expire a window ahead of an earlier queued press.
        long now = System.nanoTime();
        String reason = null;
        for (var event : input.drainJumpEvents()) {
            String result = progression.accept(event);
            if (result != null) reason = result;
        }
        String expired = progression.expire(now);
        if (expired != null) reason = expired;

        float nextForce = progression.getJumpForce();
        boolean changed = Float.compare(movement.getSettings().jumpForce, nextForce) != 0;
        if (changed) {
            movement.getSettings().jumpForce = nextForce;
            movement.update(rider.getPacketHandler());
        }
        if (reason != null || changed) {
            rider.sendMessage(Message.raw(String.format(Locale.ROOT,
                "[PogoJump] %s | next JumpForce=%.1f | landing window=%.0fms",
                reason == null ? "Settings initialized" : reason, nextForce,
                progression.getWindowSeconds() * 1000)));
        }
    }
}
