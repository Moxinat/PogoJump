package dev.moxinat.pogojump.input;

import com.hypixel.hytale.builtin.mounts.NPCMountComponent;
import com.hypixel.hytale.builtin.mounts.MountSystems;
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
import com.hypixel.hytale.protocol.MovementStates;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.modules.entity.component.ModelComponent;
import com.hypixel.hytale.server.core.modules.entity.player.PlayerInput;
import com.hypixel.hytale.server.core.modules.entity.player.PlayerSystems;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

import javax.annotation.Nonnull;
import java.util.Iterator;
import java.util.Locale;
import java.util.Set;

/** Captures interpreted client input before native movement consumes the queue. */
public final class PogoInputSystem extends EntityTickingSystem<EntityStore> {
    private static final String POGO_MODEL = "PogoStick";
    private final ComponentType<EntityStore, PogoInputComponent> inputType;

    public PogoInputSystem(ComponentType<EntityStore, PogoInputComponent> inputType) {
        this.inputType = inputType;
    }

    @Nonnull
    @Override
    public Query<EntityStore> getQuery() {
        // Also visit formerly mounted pogos so their transient input can be removed.
        return Query.or(NPCMountComponent.getComponentType(), inputType);
    }

    @Nonnull
    @Override
    public Set<Dependency<EntityStore>> getDependencies() {
        return Set.of(
            new SystemDependency<>(Order.BEFORE, MountSystems.HandleMountInput.class),
            new SystemDependency<>(Order.BEFORE, PlayerSystems.ProcessPlayerInput.class)
        );
    }

    @Override
    public void tick(float dt, int index, @Nonnull ArchetypeChunk<EntityStore> chunk,
                     @Nonnull Store<EntityStore> store, @Nonnull CommandBuffer<EntityStore> commands) {
        Ref<EntityStore> pogo = chunk.getReferenceTo(index);
        PogoInputComponent input = chunk.getComponent(index, inputType);
        NPCMountComponent mount = chunk.getComponent(index, NPCMountComponent.getComponentType());
        ModelComponent model = chunk.getComponent(index, ModelComponent.getComponentType());
        PlayerRef rider = mount == null ? null : mount.getOwnerPlayerRef();

        if (rider == null || model == null || model.getModel() == null
                || !POGO_MODEL.equals(model.getModel().getModelAssetId())) {
            if (input != null) {
                commands.removeComponent(pogo, inputType);
            }
            return;
        }

        Ref<EntityStore> riderEntity = rider.getReference();
        if (riderEntity == null || !riderEntity.isValid() || riderEntity.getStore() != store) {
            if (input != null) {
                commands.removeComponent(pogo, inputType);
            }
            return;
        }
        PlayerInput nativeInput = store.getComponent(riderEntity, PlayerInput.getComponentType());
        if (nativeInput == null) return;

        if (input == null) {
            input = new PogoInputComponent();
            input.reset(rider.getUuid());
            commands.addComponent(pogo, inputType, input);
            chat(rider, "Mounted; listening for WishMovement, movement states and SetBody.");
        } else if (!rider.getUuid().equals(input.riderId)) {
            input.reset(rider.getUuid());
            chat(rider, "Mounted; input reset.");
        }

        float oldForward = input.forward;
        float oldSideways = input.sideways;
        boolean oldJump = input.jumpPressed;
        boolean firstWish = false;
        boolean firstJumpState = false;
        boolean firstBody = false;
        MovementStates movement = null;
        MovementStates riderMovement = null;

        Iterator<PlayerInput.InputUpdate> iterator = nativeInput.getMovementUpdateQueue().iterator();
        while (iterator.hasNext()) {
            PlayerInput.InputUpdate update = iterator.next();
            if (update instanceof PlayerInput.WishMovement wish) {
                firstWish |= !input.wishSeen;
                input.wishSeen = true;
                // Provisional axis mapping for the first in-game test.
                // Keep the original wish update for native processing.
                input.sideways = axis(wish.getX());
                input.forward = axis(-wish.getZ());
            } else if (update instanceof PlayerInput.SetRiderMovementStates states) {
                riderMovement = states.movementStates();
            } else if (update instanceof PlayerInput.SetMovementStates states) {
                movement = states.movementStates();
            } else if (update instanceof PlayerInput.SetBody) {
                // Do not remove SetHead, movement states, teleport or dismount input.
                firstBody |= !input.bodyFiltered;
                input.bodyFiltered = true;
                iterator.remove();
            }
        }

        MovementStates jumpState = riderMovement != null ? riderMovement : movement;
        if (jumpState != null) {
            firstJumpState = !input.jumpStateSeen;
            input.jumpStateSeen = true;
            input.jumpPressed = jumpState.jumping;
        }

        if (firstWish) chat(rider, "WishMovement received (provisional X/-Z axes).");
        if (firstJumpState) chat(rider, "Movement states received; testing jumping flag.");
        if (firstBody) chat(rider, "Native SetBody rotation filtered.");

        if (firstWish || firstJumpState || oldForward != input.forward
                || oldSideways != input.sideways || oldJump != input.jumpPressed) {
            chat(rider, String.format(Locale.ROOT,
                "forward=%+.2f sideways=%+.2f jump=%s",
                input.forward, input.sideways, input.jumpPressed));
        }
    }

    private static float axis(double value) {
        if (!Double.isFinite(value) || Math.abs(value) < 0.05) return 0;
        // Quantize diagnostic input to avoid chat spam from floating-point jitter.
        return Math.round(Math.max(-1, Math.min(1, value)) * 10) / 10f;
    }

    private static void chat(PlayerRef player, String message) {
        player.sendMessage(Message.raw("[PogoInput] " + message));
    }
}
