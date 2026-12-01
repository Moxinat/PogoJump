package dev.moxinat.pogojump.input;

import com.hypixel.hytale.builtin.mounts.NPCMountComponent;
import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.tick.EntityTickingSystem;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.modules.entity.component.ModelComponent;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

import javax.annotation.Nonnull;
import java.util.Locale;

/** Identifies pogo riders and reads packet snapshots on the ECS/world thread. */
public final class PogoInputSystem extends EntityTickingSystem<EntityStore> {
    private static final String POGO_MODEL = "PogoStick";
    private final ComponentType<EntityStore, PogoInputComponent> inputType;
    private final PogoPacketInput packets;

    public PogoInputSystem(ComponentType<EntityStore, PogoInputComponent> inputType,
                           PogoPacketInput packets) {
        this.inputType = inputType;
        this.packets = packets;
    }

    @Nonnull
    @Override
    public Query<EntityStore> getQuery() {
        return Query.or(NPCMountComponent.getComponentType(), inputType);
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
            cleanup(input, pogo, commands);
            return;
        }

        Ref<EntityStore> riderEntity = rider.getReference();
        if (riderEntity == null || !riderEntity.isValid() || riderEntity.getStore() != store) {
            cleanup(input, pogo, commands);
            return;
        }

        if (input == null) {
            input = new PogoInputComponent();
            input.reset(rider.getUuid(), packets.activate(rider.getUuid()));
            commands.addComponent(pogo, inputType, input);
            chat(rider, "Mounted; listening for MountMovement and ClientMovement packets.");
        } else if (!rider.getUuid().equals(input.riderId)) {
            packets.deactivate(input.riderId, input.session);
            input.reset(rider.getUuid(), packets.activate(rider.getUuid()));
            chat(rider, "Mounted; packet session reset.");
        } else if (!packets.refresh(input.riderId, input.session)) {
            input.reset(rider.getUuid(), packets.activate(rider.getUuid()));
        }

        PogoPacketInput.Snapshot snapshot = input.session.snapshot();
        PogoPacketInput.ClientSample client = snapshot.client();
        PogoPacketInput.MountSample mountSample = snapshot.mount();
        // Keep the mapping provisional until actual wish input is observed.
        if (client != null && client.wish() != null) {
            input.sideways = axis(client.wish().x());
            input.forward = axis(-client.wish().z());
        }
        if (mountSample != null && mountSample.jumping() != null) {
            input.jumpPressed = mountSample.jumping();
        } else if (client != null && client.jumping() != null) {
            input.jumpPressed = client.jumping();
        }
        if (snapshot.mountJumpEdges() != input.lastMountJumpEdges
                || snapshot.clientJumpEdges() != input.lastClientJumpEdges) {
            input.lastMountJumpEdges = snapshot.mountJumpEdges();
            input.lastClientJumpEdges = snapshot.clientJumpEdges();
            chat(rider, "Jump rising edges: mount=" + input.lastMountJumpEdges
                + " client=" + input.lastClientJumpEdges);
        }

        input.logElapsed += dt;
        if (input.logElapsed < 0.25f) return;
        input.logElapsed = 0;
        if (mountSample != null) {
            TransformComponent transform = chunk.getComponent(index, TransformComponent.getComponentType());
            String serverYaw = transform == null ? "none" : String.format(Locale.ROOT,
                "%+.2f", transform.getRotation().getYaw());
            String message = "MountMovement raw=" + angles(mountSample.angles())
                + " locked=" + angles(snapshot.locked()) + " serverYaw=" + serverYaw
                + " | " + mountSample.states();
            if (!message.equals(input.lastMountLog)) {
                input.lastMountLog = message;
                chat(rider, message);
            }
        }
        if (client != null) {
            PogoPacketInput.Wish wish = client.wish();
            String wishText = wish == null ? "none" : String.format(Locale.ROOT,
                "(%+.2f,%+.2f,%+.2f)", wish.x(), wish.y(), wish.z());
            String message = "ClientMovement wish=" + wishText + " | " + client.states();
            if (!message.equals(input.lastClientLog)) {
                input.lastClientLog = message;
                chat(rider, message);
            }
        }
    }

    private void cleanup(PogoInputComponent input, Ref<EntityStore> pogo, CommandBuffer<EntityStore> commands) {
        if (input != null) {
            packets.deactivate(input.riderId, input.session);
            commands.removeComponent(pogo, inputType);
        }
    }

    private static float axis(double value) {
        if (!Double.isFinite(value) || Math.abs(value) < 0.05) return 0;
        return Math.round(Math.max(-1, Math.min(1, value)) * 10) / 10f;
    }

    private static String angles(PogoPacketInput.Angles value) {
        return value == null ? "none" : String.format(Locale.ROOT,
            "(yaw=%+.2f pitch=%+.2f roll=%+.2f)", value.yaw(), value.pitch(), value.roll());
    }

    private static void chat(PlayerRef player, String message) {
        player.sendMessage(Message.raw("[PogoInput] " + message));
    }
}
