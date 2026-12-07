package dev.moxinatdel.pogojump;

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
        // 0.3.47: placed pogos wear the player's equipped skin / custom colours.
        ModelAsset asset = ModelAsset.getAssetMap().getAsset(PogoRide.lookOf(user, commands).propModelId());
        if (asset == null) asset = ModelAsset.getAssetMap().getAsset("PogoStick");
        if (player == null || transform == null || asset == null) {
            fail(context, player, "Missing player transform or PogoStick model.");
            return;
        }

        // 0.3.4: only solid blocks count as targets (the ray passes through grass and flowers),
        // only their top face, and only within reach. Nothing is used up when placing fails.
        java.util.function.IntPredicate solid = SpawnPogoInteraction::isSolid;
        Vector3i block = TargetUtil.getTargetBlock(user, solid, REACH, commands);
        if (block == null) {
            fail(context, null, null);   // out of reach / nothing solid: silent, like vanilla
            return;
        }
        Vector3d hit = TargetUtil.getTargetLocation(user, solid, REACH, commands);
        boolean topFace;
        if (hit != null) {
            topFace = Math.abs(hit.y - (block.y + 1.0)) < 0.05;
        } else {
            var look = TargetUtil.getLook(user, commands);
            topFace = look != null && look.getPosition().y > block.y + 1.0;
        }
        if (!topFace) {
            PogoLog.log("[PogoJump] placement rejected: not the top face (block " + block + ", hit " + hit + ")");
            fail(context, null, null);   // 0.3.5: silent, like vanilla
            return;
        }
        SectionReader blocks = new SectionReader(commands.getExternalData().getWorld().getChunkStore());
        int spawnY = block.y + 1;
        if (!blocks.hasStorageInMemory(block.x, spawnY, block.z)) {
            fail(context, player, "The pogo placement area is not loaded.");
            return;
        }
        if (isSolid(blocks.getBlock(block.x, spawnY, block.z)) || isSolid(blocks.getBlock(block.x, spawnY + 1, block.z))) {
            fail(context, null, null);   // 0.3.5: silent, like vanilla
            return;
        }

        Vector3d position = new Vector3d(block.x + 0.5, block.y + 1.0, block.z + 0.5);
        // 0.3.42/0.3.44: lined up with the player, light pointing away from them, ready to hop on.
        float lookYaw = transform.getRotation().yaw();
        com.hypixel.hytale.server.core.modules.entity.component.HeadRotation headRot =
            commands.getComponent(user, com.hypixel.hytale.server.core.modules.entity.component.HeadRotation.getComponentType());
        if (headRot != null) lookYaw = headRot.getRotation().yaw();
        float placeYaw = lookYaw;   // 0.3.44: the model's front already faces the way you look (light away from you)
        spawnAt(commands, user, position, placeYaw);
        PogoLog.log("[PogoJump] Spawned pogo at " + position);
        consumeHeldPogo(user, commands);
    }

    /** 0.4.38: spawn a placed pogo here, in the user's look (also used by the ice arena's auto-mount).
     *  The returned ref is valid once the command buffer runs (next tick). */
    static Ref<EntityStore> spawnAt(CommandBuffer<EntityStore> commands, Ref<EntityStore> user, Vector3d position, float placeYaw) {
        ModelAsset asset = ModelAsset.getAssetMap().getAsset(PogoRide.lookOf(user, commands).propModelId());
        if (asset == null) asset = ModelAsset.getAssetMap().getAsset("PogoStick");
        if (asset == null) return null;
        Rotation3f rotation = new Rotation3f(0f, placeYaw, 0f);
        Model model = Model.createScaledModel(asset, 1f);
        Holder<EntityStore> holder = EntityStore.REGISTRY.newHolder();
        holder.ensureComponent(UUIDComponent.getComponentType());
        // 0.3.3: spawned like a vanilla minecart (no PropComponent), hittable and solid.
        holder.ensureComponent(com.hypixel.hytale.server.core.modules.entity.component.RespondToHit.getComponentType());
        // 0.3.6: a prop again (DEL's working setup 2 was prop + collision added later).
        holder.ensureComponent(com.hypixel.hytale.server.core.modules.entity.component.PropComponent.getComponentType());
        // 0.3.6: no hitbox collision yet. A pogo that reaches the client already solid shows no
        // "Press F" prompt; PogoBreakSystems.Solidify adds the collision half a second later.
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

        return commands.addEntity(holder, AddReason.SPAWN);
    }

    /** 0.4.38: take one pogo item out of the player's hotbar or storage (creative keeps it).
     *  False if they have none. */
    static boolean takePogoItem(Ref<EntityStore> user, CommandBuffer<EntityStore> commands) {
        var p = commands.getComponent(user, com.hypixel.hytale.server.core.entity.entities.Player.getComponentType());
        var hotbar = commands.getComponent(user, com.hypixel.hytale.server.core.inventory.InventoryComponent.Hotbar.getComponentType());
        var storage = commands.getComponent(user, com.hypixel.hytale.server.core.inventory.InventoryComponent.Storage.getComponentType());
        for (var inv : new com.hypixel.hytale.server.core.inventory.container.ItemContainer[] {
                hotbar == null ? null : hotbar.getInventory(), storage == null ? null : storage.getInventory() }) {
            if (inv == null) continue;
            for (short slot = 0; slot < inv.getCapacity(); slot++) {
                var stack = inv.getItemStack(slot);
                if (com.hypixel.hytale.server.core.inventory.ItemStack.isEmpty(stack) || !PogoSkinRegistry.isPogoItem(stack.getItemId())) continue;
                if (p != null && p.getGameMode() == com.hypixel.hytale.protocol.GameMode.Creative) return true;
                var next = stack.getQuantity() <= 1 ? com.hypixel.hytale.server.core.inventory.ItemStack.EMPTY
                    : stack.withQuantity(stack.getQuantity() - 1);
                inv.setItemStackForSlot(slot, next, false);
                return true;
            }
        }
        return false;
    }

    /** 0.3.4: reach for placing (blocks), same as before. */
    static final double REACH = 5.0;

    static boolean isSolid(int blockId) {
        if (blockId == BlockType.EMPTY_ID) return false;
        BlockType type = BlockType.getAssetMap().getAsset(blockId);
        return type != null && type.getMaterial() == com.hypixel.hytale.protocol.BlockMaterial.Solid;
    }

    /** 0.3.4: the item is used up here, only after the pogo was really placed (was a separate
     * ModifyInventory step that also ran when placing failed). Creative keeps the item. */
    private static void consumeHeldPogo(Ref<EntityStore> user, CommandBuffer<EntityStore> commands) {
        var p = commands.getComponent(user, com.hypixel.hytale.server.core.entity.entities.Player.getComponentType());
        if (p != null && p.getGameMode() == com.hypixel.hytale.protocol.GameMode.Creative) return;
        var hotbar = commands.getComponent(user,
            com.hypixel.hytale.server.core.inventory.InventoryComponent.Hotbar.getComponentType());
        if (hotbar == null) return;
        var inv = hotbar.getInventory();
        byte slot = hotbar.getActiveSlot();
        if (slot < 0 || slot >= inv.getCapacity()) return;
        var stack = inv.getItemStack(slot);
        if (com.hypixel.hytale.server.core.inventory.ItemStack.isEmpty(stack) || !PogoSkinRegistry.isPogoItem(stack.getItemId())) return;
        var next = stack.getQuantity() <= 1 ? com.hypixel.hytale.server.core.inventory.ItemStack.EMPTY
            : stack.withQuantity(stack.getQuantity() - 1);
        inv.setItemStackForSlot(slot, next, false);
    }

    private static void fail(InteractionContext context, PlayerRef player, String message) {
        context.getState().state = InteractionState.Failed;
        if (player != null && message != null) player.sendMessage(Message.raw("[PogoJump] " + message));
    }
}
