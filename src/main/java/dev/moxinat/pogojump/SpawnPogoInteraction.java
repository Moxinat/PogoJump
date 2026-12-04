package dev.moxinat.pogojump;

import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.component.AddReason;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Holder;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.math.vector.Rotation3f;
import com.hypixel.hytale.protocol.InteractionType;
import com.hypixel.hytale.protocol.InteractionState;
import com.hypixel.hytale.protocol.WaitForDataFrom;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.asset.type.model.config.Model;
import com.hypixel.hytale.server.core.asset.type.model.config.ModelAsset;
import com.hypixel.hytale.server.core.entity.InteractionContext;
import com.hypixel.hytale.server.core.entity.UUIDComponent;
import com.hypixel.hytale.server.core.modules.entity.component.BoundingBox;
import com.hypixel.hytale.server.core.modules.entity.component.Interactable;
import com.hypixel.hytale.server.core.modules.entity.component.ModelComponent;
import com.hypixel.hytale.server.core.modules.entity.component.PersistentModel;
import com.hypixel.hytale.server.core.modules.entity.component.PropComponent;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.modules.entity.tracker.NetworkId;
import com.hypixel.hytale.server.core.modules.interaction.Interactions;
import com.hypixel.hytale.server.core.modules.interaction.interaction.CooldownHandler;
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.SimpleInstantInteraction;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.accessor.SectionReader;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.core.util.TargetUtil;
import org.joml.Vector3d;
import org.joml.Vector3i;

import javax.annotation.Nonnull;

/** Places a model-backed prop. No NPC role, AI, movement controller or mount component. */
public final class SpawnPogoInteraction extends SimpleInstantInteraction {
    public static final BuilderCodec<SpawnPogoInteraction> CODEC = BuilderCodec.builder(
        SpawnPogoInteraction.class, SpawnPogoInteraction::new, SimpleInstantInteraction.CODEC).build();

    @Nonnull
    @Override public WaitForDataFrom getWaitForDataFrom() {
        return WaitForDataFrom.Server;
    }

    @Override
    protected void firstRun(@Nonnull InteractionType type, @Nonnull InteractionContext context,
                            @Nonnull CooldownHandler cooldownHandler) {
        CommandBuffer<EntityStore> commands = context.getCommandBuffer();
        Ref<EntityStore> user = context.getEntity();
        if (commands == null || user == null || !user.isValid()) {
            context.getState().state = InteractionState.Failed;
            return;
        }
        PlayerRef player = commands.getComponent(user, PlayerRef.getComponentType());
        TransformComponent transform = commands.getComponent(user, TransformComponent.getComponentType());
        var skin = PogoPlayerData.appearanceOrDefault(commands.getComponent(user, PogoPlayerData.getComponentType()));
        ModelAsset asset = ModelAsset.getAssetMap().getAsset(skin.propModelId());
        if (player == null || transform == null || asset == null) {
            fail(context, player, "Missing player transform or PogoStick model.");
            return;
        }

        // Raycast from the player on the server. Place only on a targeted block's top.
        Vector3i block = TargetUtil.getTargetBlock(user, 5.0, commands);
        if (block == null) {
            fail(context, player, "Aim at a block to place the pogo.");
            return;
        }
        SectionReader blocks = new SectionReader(commands.getExternalData().getWorld().getChunkStore());
        int spawnY = block.y + 1;
        if (!blocks.hasStorageInMemory(block.x, spawnY, block.z)) {
            fail(context, player, "The pogo placement area is not loaded.");
            return;
        }
        if (blocks.getBlock(block.x, spawnY, block.z) != BlockType.EMPTY_ID) {
            fail(context, player, "The pogo needs a free block above the target.");
            return;
        }

        Vector3d position = new Vector3d(block.x + 0.5, block.y + 1.0, block.z + 0.5);
        Rotation3f rotation = new Rotation3f(0f, transform.getRotation().yaw(), 0f);
        Model model = Model.createScaledModel(asset, 1f);
        Holder<EntityStore> holder = EntityStore.REGISTRY.newHolder();
        holder.ensureComponent(UUIDComponent.getComponentType());
        holder.ensureComponent(PropComponent.getComponentType());
        holder.ensureComponent(Interactable.getComponentType());
        holder.addComponent(TransformComponent.getComponentType(), new TransformComponent(position, rotation));
        holder.addComponent(ModelComponent.getComponentType(), new ModelComponent(model));
        holder.addComponent(PersistentModel.getComponentType(), new PersistentModel(model.toReference()));
        holder.addComponent(BoundingBox.getComponentType(), new BoundingBox(model.getBoundingBox().clone()));
        holder.addComponent(NetworkId.getComponentType(), new NetworkId(commands.getExternalData().takeNextNetworkId()));

        Interactions interactions = new Interactions();
        interactions.setInteractionHint("server.interactionHints.mount");
        interactions.setInteractionId(InteractionType.Use, "PogoJump_UseEntity");
        holder.addComponent(Interactions.getComponentType(), interactions);

        commands.addEntity(holder, AddReason.SPAWN);
        System.out.println("[PogoJump] Spawned pogo prop at " + position);
        // Existing ModifyInventory interaction consumes the item only after this step succeeds.
    }

    private static void fail(InteractionContext context, PlayerRef player, String message) {
        context.getState().state = InteractionState.Failed;
        if (player != null) player.sendMessage(Message.raw("[PogoJump] " + message));
    }
}
