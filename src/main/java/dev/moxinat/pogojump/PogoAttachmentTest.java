package dev.moxinat.pogojump;

import com.hypixel.hytale.component.*;
import com.hypixel.hytale.component.dependency.Dependency;
import com.hypixel.hytale.component.dependency.Order;
import com.hypixel.hytale.component.dependency.SystemDependency;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.EntityEventSystem;
import com.hypixel.hytale.component.system.tick.EntityTickingSystem;
import com.hypixel.hytale.math.vector.Rotation3f;
import com.hypixel.hytale.math.shape.Box;
import com.hypixel.hytale.protocol.PlayerSkinUpdate;
import com.hypixel.hytale.protocol.PlayerSkin;
import com.hypixel.hytale.server.core.modules.entity.player.PlayerSkinComponent;
import com.hypixel.hytale.server.core.inventory.InventoryComponent;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.modules.entity.component.BoundingBox;
import com.hypixel.hytale.server.core.modules.entity.component.HeadRotation;
import com.hypixel.hytale.server.core.modules.entity.teleport.Teleport;
import com.hypixel.hytale.protocol.ChangeVelocityType;
import com.hypixel.hytale.protocol.ComponentUpdate;
import com.hypixel.hytale.protocol.ComponentUpdateType;
import com.hypixel.hytale.protocol.EntityUpdate;
import com.hypixel.hytale.protocol.ModelUpdate;
import com.hypixel.hytale.protocol.packets.entities.EntityUpdates;
import com.hypixel.hytale.server.core.modules.entity.tracker.NetworkId;
import com.hypixel.hytale.protocol.InteractionType;
import com.hypixel.hytale.protocol.MovementSettings;
import com.hypixel.hytale.protocol.MovementStates;
import com.hypixel.hytale.protocol.Packet;
import com.hypixel.hytale.protocol.packets.interaction.SyncInteractionChains;
import com.hypixel.hytale.protocol.packets.player.ClientMovement;
import com.hypixel.hytale.protocol.packets.inventory.SetActiveSlot;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.command.system.CommandContext;
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractPlayerCommand;
import com.hypixel.hytale.server.core.entity.entities.player.movement.MovementManager;
import com.hypixel.hytale.server.core.event.events.ecs.UseEntityEvent;
import com.hypixel.hytale.server.core.io.adapter.PlayerPacketFilter;
import com.hypixel.hytale.server.core.modules.entity.component.ModelComponent;
import com.hypixel.hytale.server.core.modules.entity.damage.Damage;
import com.hypixel.hytale.server.core.modules.entity.damage.DamageCause;
import com.hypixel.hytale.server.core.modules.entity.damage.DamageEventSystem;
import com.hypixel.hytale.server.core.modules.entity.damage.DamageModule;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.modules.entity.player.PlayerSystems;
import com.hypixel.hytale.server.core.modules.physics.component.Velocity;
import com.hypixel.hytale.server.core.modules.splitvelocity.VelocityConfig;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.joml.Vector3d;
import javax.annotation.Nonnull;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.ArrayList;
import java.util.List;

/** PoC: the player remains unmounted; a separate pogo prop follows the player's body. */
public final class PogoAttachmentTest implements Component<EntityStore> {
    private static final double FOOT_OFFSET = 0.9;
    private Ref<EntityStore> other;
    private UUID riderId;
    private boolean playerSide;
    // Only the pogo-side marker owns the active jump series.
    private PogoJumpTiming jumpTiming;
    private InputTrace.Sample inputSession;
    private MovementSettings saved;
    private Box originalBox;
    private ModelComponent lastClientModel;
    private com.hypixel.hytale.protocol.Model originalClientModel;
    private boolean modelSent;
    // Authoritative requested body tilt, independent of client movement feedback.
    private Rotation3f desiredBodyRotation;
    private boolean wasdTiltActive;
    private long lastTiltTeleportNanos;
    private static final long TILT_TELEPORT_INTERVAL_NANOS = 50_000_000L;

    static void setDesiredBodyRotation(ComponentAccessor<EntityStore> access,
                                       Ref<EntityStore> rider,
                                       ComponentType<EntityStore, PogoAttachmentTest> type,
                                       Rotation3f body) {
        PogoAttachmentTest state = access.getComponent(rider, type);
        if (state == null || !state.playerSide) return;
        // A neutral tilt releases yaw back to the normal player controller.
        state.desiredBodyRotation = body.pitch() == 0f && body.roll() == 0f
            ? null : new Rotation3f(body.pitch(), body.yaw(), body.roll());
    }

    /** Integrate movement intent, not the player's actual displacement. */
    private static void updateWasdTilt(PogoAttachmentTest state, InputTrace.Frame frame, float dt,
                                       Ref<EntityStore> rider, TransformComponent body, HeadRotation head,
                                       CommandBuffer<EntityStore> commands, boolean launchedThisTick) {
        if (frame == null || head == null || !frame.groundKnown()) return;

        boolean hasInput = PogoTiltControl.hasInput(frame.wishX(), frame.wishZ());
        if (!state.wasdTiltActive && !hasInput) return;
        state.wasdTiltActive = true;
        Rotation3f previous = state.desiredBodyRotation;
        Rotation3f actual = body.getRotation();
        float lookYaw = head.getRotation().yaw();
        float yaw = hasInput ? lookYaw : previous == null ? actual.yaw() : previous.yaw();
        PogoTiltControl.Angles angles = PogoTiltControl.step(
            previous == null ? 0f : previous.pitch(),
            previous == null ? 0f : previous.roll(),
            frame.wishX(), frame.wishZ(), lookYaw, frame.grounded(), dt);
        Rotation3f target = new Rotation3f(angles.pitch(), yaw, angles.roll());
        state.desiredBodyRotation = target;

        // Use the same native owner-visible path as the existing tilt experiments.
        // Never replace a pending teleport or request one on the launch tick.
        if (launchedThisTick || commands.getComponent(rider, Teleport.getComponentType()) != null) return;
        long now = System.nanoTime();
        if (state.lastTiltTeleportNanos != 0
            && now - state.lastTiltTeleportNanos < TILT_TELEPORT_INTERVAL_NANOS) return;
        if (!PogoTiltControl.differs(actual.pitch(), actual.yaw(), actual.roll(),
                                      target.pitch(), target.yaw(), target.roll())) return;

        Rotation3f h = head.getRotation();
        Teleport tilt = Teleport.createExact(new Vector3d(body.getPosition()), target,
            new Rotation3f(h.pitch(), h.yaw(), h.roll()));
        tilt.withoutVelocityReset();
        commands.addComponent(rider, Teleport.getComponentType(), tilt);
        state.lastTiltTeleportNanos = now;
    }

    /** Send a per-player model packet, never mutate the shared server model or its cached packet.
     * The server collision box is extended separately. This isolates local client collision. */
    private static boolean sendClientHitbox(PogoAttachmentTest state, Ref<EntityStore> ref,
                                             ComponentAccessor<EntityStore> access, PlayerRef player) {
        ModelComponent model = access.getComponent(ref, ModelComponent.getComponentType());
        NetworkId id = access.getComponent(ref, NetworkId.getComponentType());
        PlayerSkinComponent skin = access.getComponent(ref, PlayerSkinComponent.getComponentType());
        if (model == null || model.getModel() == null || id == null || skin == null || skin.getPlayerSkin() == null) return false;
        if (state.modelSent && state.lastClientModel == model) return true;
        com.hypixel.hytale.protocol.Model original = model.getModel().toPacket().clone();
        if (original.hitbox == null) return false;
        com.hypixel.hytale.protocol.Model extended = original.clone();
        // Copy the hitbox explicitly in case the protocol clone is shallow.
        extended.hitbox = new com.hypixel.hytale.protocol.Hitbox(original.hitbox);
        extended.hitbox.minY -= (float) FOOT_OFFSET;
        state.originalClientModel = original;
        state.lastClientModel = model;
        sendModel(player, id.getId(), extended, skin.getPlayerSkin());
        state.modelSent = true;
        System.out.println("[PogoAttach] Owner ModelUpdate: hitbox.minY "
            + original.hitbox.minY + " -> " + extended.hitbox.minY);
        return true;
    }

    private static void sendModel(PlayerRef player, int networkId, com.hypixel.hytale.protocol.Model model, PlayerSkin skin) {
        // Preserve the model hitbox while also restoring the separate cosmetic skin.
        ComponentUpdate[] components = skin == null
            ? new ComponentUpdate[] { new ModelUpdate(model, 1f) }
            : new ComponentUpdate[] { new ModelUpdate(model, 1f), new PlayerSkinUpdate(skin) };
        EntityUpdate update = new EntityUpdate(networkId, new ComponentUpdateType[0], components);
        player.getPacketHandler().writeNoCache(new EntityUpdates(new int[0], new EntityUpdate[] { update }));
    }

    private static void restoreClientHitbox(PogoAttachmentTest state, Ref<EntityStore> ref,
                                                ComponentAccessor<EntityStore> access, PlayerRef player) {
        if (!state.modelSent || state.originalClientModel == null) return;
        NetworkId id = access.getComponent(ref, NetworkId.getComponentType());
        ModelComponent current = access.getComponent(ref, ModelComponent.getComponentType());
        if (id != null) {
            com.hypixel.hytale.protocol.Model original = current != null && current.getModel() != null
                ? current.getModel().toPacket().clone() : state.originalClientModel;
            PlayerSkinComponent skin = access.getComponent(ref, PlayerSkinComponent.getComponentType());
            sendModel(player, id.getId(), original, skin == null ? null : skin.getPlayerSkin());
            System.out.println("[PogoAttach] Owner ModelUpdate: original hitbox restored.");
        }
        state.modelSent = false;
    }
    private static final String INPUT_ITEM = "PogoJump_InputController";
    private byte previousSlot = -1;
    private byte controllerSlot = -1;
    private short backupSlot = -1;
    private ItemStack backedUpItem = ItemStack.EMPTY;

    private static boolean isController(ItemStack item) {
        return !ItemStack.isEmpty(item) && INPUT_ITEM.equals(item.getItemId());
    }

    private static void selectController(Ref<EntityStore> rider, ComponentAccessor<EntityStore> access,
                                         PlayerRef player, byte slot) {
        var hotbar = access.getComponent(rider, InventoryComponent.Hotbar.getComponentType());
        if (hotbar == null || slot < 0 || slot >= hotbar.getInventory().getCapacity()) return;
        hotbar.setActiveSlot(slot, rider, access);
        player.getPacketHandler().writeNoCache(new SetActiveSlot(InventoryComponent.HOTBAR_SECTION_ID, slot));
    }

    private static boolean equipController(PogoAttachmentTest state, Ref<EntityStore> rider,
                                           ComponentAccessor<EntityStore> access, PlayerRef player) {
        var hotbar = access.getComponent(rider, InventoryComponent.Hotbar.getComponentType());
        if (hotbar == null) return false;
        var h = hotbar.getInventory();
        state.previousSlot = hotbar.getActiveSlot();
        if (state.previousSlot < 0 || state.previousSlot >= h.getCapacity()) {
            message(player, "Select a hotbar slot first.");
            return false;
        }
        byte slot = state.previousSlot;
        ItemStack original = h.getItemStack(slot);
        // Reuse a controller already in hand; otherwise prefer an empty slot.
        if (!isController(original) && !ItemStack.isEmpty(original)) {
            for (short i = 0; i < h.getCapacity(); i++) {
                if (ItemStack.isEmpty(h.getItemStack(i))) {
                    slot = (byte) i;
                    break;
                }
            }
        }
        state.controllerSlot = slot;
        original = h.getItemStack(slot);
        if (!ItemStack.isEmpty(original) && !isController(original)) {
            var storage = access.getComponent(rider, InventoryComponent.Storage.getComponentType());
            if (storage == null) return false;
            var s = storage.getInventory();
            for (short i = 0; i < s.getCapacity(); i++) {
                if (ItemStack.isEmpty(s.getItemStack(i))) {
                    state.backupSlot = i;
                    break;
                }
            }
            if (state.backupSlot < 0) {
                message(player, "Need one free hotbar or storage slot to equip the pogo controller.");
                return false;
            }
            // Keep the player's real item in persistent inventory during the ride.
            state.backedUpItem = original;
            if (!h.setItemStackForSlot(slot, ItemStack.EMPTY, false).succeeded()) return false;
            if (!s.setItemStackForSlot(state.backupSlot, original, false).succeeded()) {
                h.setItemStackForSlot(slot, original, false);
                return false;
            }
        }
        if (!isController(original)
            && !h.setItemStackForSlot(slot, new ItemStack(INPUT_ITEM, 1), false).succeeded()) {
            restoreController(state, rider, access, player);
            return false;
        }
        selectController(rider, access, player, slot);
        return true;
    }

    private static void restoreController(PogoAttachmentTest state, Ref<EntityStore> rider,
                                             ComponentAccessor<EntityStore> access, PlayerRef player) {
        var hotbar = access.getComponent(rider, InventoryComponent.Hotbar.getComponentType());
        if (hotbar == null || state.controllerSlot < 0) return;
        var h = hotbar.getInventory();
        if (state.controllerSlot >= h.getCapacity()) return;
        ItemStack current = h.getItemStack(state.controllerSlot);
        if (isController(current)) {
            if (!h.setItemStackForSlot(state.controllerSlot, ItemStack.EMPTY, false).succeeded()) {
                message(player, "Could not remove pogo controller.");
                return;
            }
        }
        // Never overwrite an unexpected item or recreate a missing backup.
        if (state.backupSlot >= 0) {
            var storage = access.getComponent(rider, InventoryComponent.Storage.getComponentType());
            if (storage != null) {
                var s = storage.getInventory();
                if (state.backupSlot < s.getCapacity()) {
                    ItemStack backup = s.getItemStack(state.backupSlot);
                    if (ItemStack.isEmpty(h.getItemStack(state.controllerSlot))
                        && !ItemStack.isEmpty(backup) && backup.equals(state.backedUpItem)) {
                        if (s.setItemStackForSlot(state.backupSlot, ItemStack.EMPTY, false).succeeded()
                            && !h.setItemStackForSlot(state.controllerSlot, backup, false).succeeded()) {
                            s.setItemStackForSlot(state.backupSlot, backup, false);
                        }
                    } else {
                        message(player, "Inventory changed; your original item remains in storage if still present.");
                    }
                }
            }
        }
        selectController(rider, access, player, state.previousSlot);
    }

    private static void extendBox(BoundingBox bounding, Box original) {
        Box current = bounding.getBoundingBox();
        double minY = original.getMin().y - FOOT_OFFSET;
        if (Math.abs(current.getMin().y - minY) < 0.0001) return;
        Box extended = original.clone();
        extended.getMin().y = minY;
        bounding.setBoundingBox(extended);
    }

    private static void restoreBox(PogoAttachmentTest state, Ref<EntityStore> rider,
                                   ComponentAccessor<EntityStore> access) {
        BoundingBox bounding = access.getComponent(rider, BoundingBox.getComponentType());
        if (bounding != null && state.originalBox != null) {
            bounding.setBoundingBox(state.originalBox.clone());
        }
    }

    @Nonnull @Override public PogoAttachmentTest clone() { return new PogoAttachmentTest(); }

    private static boolean lock(MovementSettings s) {
        boolean changed = s.baseSpeed != 0 || s.jumpForce != 0
            || s.airControlMinMultiplier != 0 || s.airControlMaxMultiplier != 0;
        s.baseSpeed = 0;
        s.jumpForce = 0;
        s.airControlMinMultiplier = 0;
        s.airControlMaxMultiplier = 0;
        return changed;
    }

    private static void restore(PogoAttachmentTest state, MovementManager movement, PlayerRef rider) {
        if (state.saved == null || movement == null || movement.getSettings() == null) return;
        MovementSettings s = movement.getSettings();
        s.baseSpeed = state.saved.baseSpeed;
        s.jumpForce = state.saved.jumpForce;
        s.airControlMinMultiplier = state.saved.airControlMinMultiplier;
        s.airControlMaxMultiplier = state.saved.airControlMaxMultiplier;
        movement.update(rider.getPacketHandler());
    }

    private static void logReset(PogoAttachmentTest state, String reason) {
        System.out.println("[PogoJump] " + state.riderId + " reset: " + reason
            + "; next=" + PogoJumpTiming.BASE_FORCE);
    }

    private static void message(PlayerRef player, String text) {
        player.sendMessage(Message.raw("[PogoAttach] " + text));
    }

    private static void detach(Ref<EntityStore> rider, PogoAttachmentTest state,
                               ComponentType<EntityStore, PogoAttachmentTest> type,
                               InputTrace trace, ComponentAccessor<EntityStore> access) {
        if (state == null || !state.playerSide) return;
        PlayerRef player = access.getComponent(rider, PlayerRef.getComponentType());
        if (player != null) {
            restoreController(state, rider, access, player);
            restoreBox(state, rider, access);
            restoreClientHitbox(state, rider, access, player);
            restore(state, access.getComponent(rider, MovementManager.getComponentType()), player);
            // Restore an upright body without changing the camera or velocity.
            if (state.wasdTiltActive && access.getComponent(rider, Teleport.getComponentType()) == null) {
                TransformComponent body = access.getComponent(rider, TransformComponent.getComponentType());
                HeadRotation head = access.getComponent(rider, HeadRotation.getComponentType());
                if (body != null && head != null) {
                    Rotation3f h = head.getRotation();
                    Teleport upright = Teleport.createExact(new Vector3d(body.getPosition()),
                        new Rotation3f(0f, body.getRotation().yaw(), 0f),
                        new Rotation3f(h.pitch(), h.yaw(), h.roll()));
                    upright.withoutVelocityReset();
                    access.addComponent(rider, Teleport.getComponentType(), upright);
                }
            }
            message(player, "Detached; controller removed, inventory and movement restoration requested.");
        }
        trace.deactivate(state.riderId, state.inputSession);
    }

    /** Cancel only fall damage, and only while a valid reciprocal pogo attachment exists. */
    public static final class FallDamageFilter extends DamageEventSystem {
        private final ComponentType<EntityStore, PogoAttachmentTest> type;

        public FallDamageFilter(ComponentType<EntityStore, PogoAttachmentTest> type) {
            this.type = type;
        }

        @Nonnull @Override public SystemGroup<EntityStore> getGroup() {
            return DamageModule.get().getFilterDamageGroup();
        }

        @Nonnull @Override public Query<EntityStore> getQuery() {
            return Query.and(type, PlayerRef.getComponentType());
        }

        @Override public void handle(int index, @Nonnull ArchetypeChunk<EntityStore> chunk,
            @Nonnull Store<EntityStore> store, @Nonnull CommandBuffer<EntityStore> commands,
            @Nonnull Damage damage) {
            DamageCause cause = DamageCause.getAssetMap().getAsset(damage.getDamageCauseIndex());
            if (cause == null || !"Fall".equalsIgnoreCase(cause.getId())) return;

            Ref<EntityStore> rider = chunk.getReferenceTo(index);
            PogoAttachmentTest state = commands.getComponent(rider, type);
            if (state == null || !state.playerSide || state.other == null
                || !state.other.isValid() || state.other.getStore() != store) return;

            PogoAttachmentTest marker = commands.getComponent(state.other, type);
            if (marker == null || marker.playerSide || !rider.equals(marker.other)
                || state.inputSession == null || marker.inputSession != state.inputSession) return;

            damage.setCancelled(true);
        }
    }

    public static final class UseSystem extends EntityEventSystem<EntityStore, UseEntityEvent.Pre> {
        private final ComponentType<EntityStore, PogoAttachmentTest> type;
        private final InputTrace trace;
        public UseSystem(ComponentType<EntityStore, PogoAttachmentTest> type, InputTrace trace) {
            super(UseEntityEvent.Pre.class);
            this.type = type;
            this.trace = trace;
        }
        @Nonnull @Override public Query<EntityStore> getQuery() { return Query.any(); }

        @Override public void handle(int index, @Nonnull ArchetypeChunk<EntityStore> chunk,
            @Nonnull Store<EntityStore> store, @Nonnull CommandBuffer<EntityStore> commands,
            @Nonnull UseEntityEvent.Pre event) {
            if (event.getInteractionType() != InteractionType.Use) return;
            Ref<EntityStore> pogo = event.getTargetEntity();
            Ref<EntityStore> rider = event.getContext().getEntity();
            if (pogo == null || !pogo.isValid() || rider == null || !rider.isValid()
                || pogo.getStore() != store || rider.getStore() != store) return;
            if (commands.getComponent(pogo, com.hypixel.hytale.server.core.modules.entity.component.PropComponent.getComponentType()) == null) return;
            ModelComponent model = commands.getComponent(pogo, ModelComponent.getComponentType());
            if (model == null || model.getModel() == null
                || !"PogoStick".equals(model.getModel().getModelAssetId())) return;
            PlayerRef player = commands.getComponent(rider, PlayerRef.getComponentType());
            MovementManager movement = commands.getComponent(rider, MovementManager.getComponentType());
            if (player == null || movement == null || movement.getSettings() == null) return;
            event.setCancelled(true);

            PogoAttachmentTest existing = commands.getComponent(rider, type);
            if (existing != null && existing.playerSide) {
                if (!pogo.equals(existing.other)) {
                    message(player, "Detach your current pogo first.");
                    return;
                }
                detach(rider, existing, type, trace, commands);
                commands.removeComponent(rider, type);
                PogoAttachmentTest marker = commands.getComponent(pogo, type);
                if (marker != null && rider.equals(marker.other)) commands.removeComponent(pogo, type);
                return;
            }
            if (commands.getComponent(pogo, type) != null) {
                message(player, "This pogo already has a rider.");
                return;
            }

            PogoAttachmentTest state = new PogoAttachmentTest();
            state.other = pogo;
            state.playerSide = true;
            state.riderId = player.getUuid();
            state.saved = movement.getSettings().clone();
            BoundingBox bounding = commands.getComponent(rider, BoundingBox.getComponentType());
            TransformComponent body = commands.getComponent(rider, TransformComponent.getComponentType());
            HeadRotation head = commands.getComponent(rider, HeadRotation.getComponentType());
            if (bounding == null || bounding.getBoundingBox() == null || body == null || head == null
                || commands.getComponent(rider, Teleport.getComponentType()) != null) {
                message(player, "Missing player hitbox/transform or pending teleport.");
                return;
            }
            state.originalBox = bounding.getBoundingBox().clone();
            if (!equipController(state, rider, commands, player)) {
                message(player, "Could not equip pogo controller.");
                return;
            }
            extendBox(bounding, state.originalBox);
            Rotation3f b = body.getRotation();
            Rotation3f h = head.getRotation();
            Teleport lift = Teleport.createExact(new Vector3d(body.getPosition()).add(0, FOOT_OFFSET, 0),
                new Rotation3f(b.pitch(), b.yaw(), b.roll()),
                new Rotation3f(h.pitch(), h.yaw(), h.roll()));
            lift.withoutVelocityReset();
            commands.addComponent(rider, Teleport.getComponentType(), lift);
            PogoAttachmentTest marker = new PogoAttachmentTest();
            marker.other = rider;
            marker.riderId = player.getUuid();
            marker.jumpTiming = new PogoJumpTiming();
            state.inputSession = trace.activate(player.getUuid(), state.controllerSlot);
            marker.inputSession = state.inputSession;
            commands.addComponent(rider, type, state);
            commands.addComponent(pogo, type, marker);
            lock(movement.getSettings());
            movement.update(player.getPacketHandler());
            message(player, "Attached. Left click or Ability1 to jump; /pogodetach to leave.");
        }
    }

    public static final class FollowSystem extends EntityTickingSystem<EntityStore> {
        private final ComponentType<EntityStore, PogoAttachmentTest> type;
        private final InputTrace trace;
        public FollowSystem(ComponentType<EntityStore, PogoAttachmentTest> type, InputTrace trace) {
            this.type = type;
            this.trace = trace;
        }
        @Nonnull @Override public Query<EntityStore> getQuery() {
            return Query.and(type, TransformComponent.getComponentType());
        }
        @Nonnull @Override public Set<Dependency<EntityStore>> getDependencies() {
            return Set.of(new SystemDependency<>(Order.AFTER, PlayerSystems.ProcessPlayerInput.class),
                new SystemDependency<>(Order.AFTER, PogoTiltTest.TickSystem.class));
        }

        @Override public void tick(float dt, int index, @Nonnull ArchetypeChunk<EntityStore> chunk,
            @Nonnull Store<EntityStore> store, @Nonnull CommandBuffer<EntityStore> commands) {
            PogoAttachmentTest state = chunk.getComponent(index, type);
            if (state == null) return;
            Ref<EntityStore> self = chunk.getReferenceTo(index);
            Ref<EntityStore> other = state.other;
            PogoAttachmentTest reciprocal = other != null && other.isValid() && other.getStore() == store
                ? commands.getComponent(other, type) : null;
            boolean linked = reciprocal != null && self.equals(reciprocal.other)
                && reciprocal.playerSide != state.playerSide;
            if (!linked) {
                if (state.playerSide) detach(self, state, type, trace, commands);
                else trace.deactivate(state.riderId, state.inputSession);
                commands.removeComponent(self, type);
                return;
            }
            if (!state.playerSide) return;
            PlayerRef player = chunk.getComponent(index, PlayerRef.getComponentType());
            MovementManager movement = chunk.getComponent(index, MovementManager.getComponentType());
            TransformComponent body = chunk.getComponent(index, TransformComponent.getComponentType());
            TransformComponent pogo = commands.getComponent(other, TransformComponent.getComponentType());
            if (player == null || movement == null || movement.getSettings() == null || body == null || pogo == null) {
                detach(self, state, type, trace, commands);
                commands.removeComponent(self, type);
                commands.removeComponent(other, type);
                return;
            }
            BoundingBox bounding = chunk.getComponent(index, BoundingBox.getComponentType());
            if (bounding == null) {
                detach(self, state, type, trace, commands);
                commands.removeComponent(self, type);
                commands.removeComponent(other, type);
                return;
            }
            var hotbar = chunk.getComponent(index, InventoryComponent.Hotbar.getComponentType());
            if (hotbar == null || state.controllerSlot < 0
                || state.controllerSlot >= hotbar.getInventory().getCapacity()
                || !isController(hotbar.getInventory().getItemStack(state.controllerSlot))) {
                detach(self, state, type, trace, commands);
                commands.removeComponent(self, type);
                commands.removeComponent(other, type);
                return;
            }
            boolean resync = trace.consumeSlotResync(state.riderId);
            if (resync || hotbar.getActiveSlot() != state.controllerSlot
                || !isController(InventoryComponent.getItemInHand(commands, self))) {
                selectController(self, commands, player, state.controllerSlot);
            }
            extendBox(bounding, state.originalBox);
            if (lock(movement.getSettings())) movement.update(player.getPacketHandler());
            sendClientHitbox(state, self, commands, player);

            // The input queue is ordered by packet arrival, including ground transitions.
            // Use the pogo marker, not a global/player-wide jump force.
            PogoJumpTiming timing = reciprocal.jumpTiming;
            InputTrace.Frame frame = trace.drainEvents(state.riderId, state.inputSession);
            boolean launchedThisTick = false;
            if (timing != null && frame != null) {
                ItemStack held = InventoryComponent.getItemInHand(commands, self);
                boolean controllerHeld = isController(held);
                Velocity velocity = chunk.getComponent(index, Velocity.getComponentType());
                boolean canLaunch = controllerHeld && frame.grounded() && velocity != null;
                for (InputTrace.Event input : frame.events()) {
                    if (timing.expire(input.time())) logReset(state, "timing or takeoff timeout");
                    if (input.type() != null && !controllerHeld) continue;
                    double before = timing.nextForce();
                    double launch = input.type() == null
                        ? timing.groundChanged(input.onGround(), input.time(), canLaunch)
                        : timing.press(input.time(), canLaunch);
                    if (launch > 0) {
                        launchedThisTick = true;
                        velocity.addInstruction(new Vector3d(0, launch, 0), new VelocityConfig(), ChangeVelocityType.Set);
                        System.out.println("[PogoJump] " + state.riderId + " "
                            + (input.type() == null ? "buffered landing" : input.type())
                            + " launch=" + launch + " next=" + timing.nextForce()
                            + " window=" + timing.windowMillis() + "ms"
                            + " buffer=" + timing.bufferMillis() + "ms");
                    } else if (timing.nextForce() < before) {
                        logReset(state, "early press");
                    }
                }
                if (timing.expire(frame.capturedAt())) logReset(state, "timing or takeoff timeout");
            }
            updateWasdTilt(state, frame, dt, self, body,
                chunk.getComponent(index, HeadRotation.getComponentType()), commands, launchedThisTick);
            Rotation3f current = body.getRotation();
            Rotation3f desired = state.desiredBodyRotation;
            // Do not recover pitch/roll from the native player transform: client input
            // may have overwritten it before this system runs.
            Rotation3f r = desired != null
                ? desired : new Rotation3f(0f, current.yaw(), 0f);
            // The prop pivot is at its base. Position it under the player's feet.
            // This is a transform follower, not a native attachment or collision constraint.
            Vector3d offset = new Vector3d(0, -FOOT_OFFSET, 0)
                .rotateX(r.pitch()).rotateZ(r.roll()).rotateY(r.yaw());
            pogo.setPosition(new Vector3d(body.getPosition()).add(offset));
            pogo.setRotation(new Rotation3f(r.pitch(), r.yaw(), r.roll()));
        }
    }

    public static final class DetachCommand extends AbstractPlayerCommand {
        private final ComponentType<EntityStore, PogoAttachmentTest> type;
        private final InputTrace trace;
        public DetachCommand(ComponentType<EntityStore, PogoAttachmentTest> type, InputTrace trace) {
            super("pogodetach", "Detach experimental pogo and restore movement");
            this.type = type;
            this.trace = trace;
        }
        @Override protected void execute(@Nonnull CommandContext context, @Nonnull Store<EntityStore> store,
            @Nonnull Ref<EntityStore> ref, @Nonnull PlayerRef player, @Nonnull World world) {
            PogoAttachmentTest state = store.getComponent(ref, type);
            if (state == null || !state.playerSide) { message(player, "Not attached."); return; }
            detach(ref, state, type, trace, store);
            Ref<EntityStore> pogo = state.other;
            if (pogo != null && pogo.isValid() && pogo.getStore() == store) {
                PogoAttachmentTest marker = store.getComponent(pogo, type);
                if (marker != null && ref.equals(marker.other)) store.removeComponent(pogo, type);
            }
            store.removeComponent(ref, type);
        }
    }

    public static final class LaunchCommand extends AbstractPlayerCommand {
        private final ComponentType<EntityStore, PogoAttachmentTest> type;
        public LaunchCommand(ComponentType<EntityStore, PogoAttachmentTest> type) {
            super("pogolaunch", "Test a native player velocity instruction with the pogo attached");
            this.type = type;
        }
        @Override protected void execute(@Nonnull CommandContext context, @Nonnull Store<EntityStore> store,
            @Nonnull Ref<EntityStore> ref, @Nonnull PlayerRef player, @Nonnull World world) {
            PogoAttachmentTest state = store.getComponent(ref, type);
            if (state == null || !state.playerSide) { message(player, "Attach to a pogo first."); return; }
            Velocity velocity = store.getComponent(ref, Velocity.getComponentType());
            if (velocity == null) { message(player, "Missing Velocity component."); return; }
            velocity.addInstruction(new Vector3d(0, 20, 0), new VelocityConfig(), ChangeVelocityType.Set);
            message(player, "Requested upward player velocity 20. Test Primary/Ability1 in the air.");
        }
    }

    /** Per-rider input bridge: packet thread records events, world thread owns jump state. */
    public static final class InputTrace implements PlayerPacketFilter {
        private final ConcurrentHashMap<UUID, Sample> states = new ConcurrentHashMap<>();

        private static final class Sample {
            String description = "";
            final byte lockedSlot;
            boolean slotResync;
            Sample(byte lockedSlot) { this.lockedSlot = lockedSlot; }
            boolean groundKnown;
            boolean onGround;
            double wishX;
            double wishZ;
            long wishAt;
            String wishDescription = "";
            long packets, movementPackets, missingWish, zeroWish, activeWish;
            long nextDiagnosticAt;
            int diagnosticReports;
            long heldUpdates, secondaryUpdates, directionSamples;
            String lastDirectionReport = "";
            final java.util.Set<String> packetKinds = new java.util.LinkedHashSet<>();
            final ArrayList<Event> events = new ArrayList<>();
            int pendingPresses;
        }

        // Null type denotes a ground-state transition; otherwise this is a fresh press.
        record Event(InteractionType type, boolean onGround, long time) {}
        record Frame(List<Event> events, boolean groundKnown, boolean grounded,
                     long capturedAt, double wishX, double wishZ) {}

        Sample activate(UUID id, byte slot) {
            Sample sample = new Sample(slot);
            states.put(id, sample);
            System.out.println("[PogoTilt] Input session activated for " + id);
            return sample;
        }

        boolean consumeSlotResync(UUID id) {
            Sample sample = states.get(id);
            if (sample == null) return false;
            synchronized (sample) {
                boolean result = sample.slotResync;
                sample.slotResync = false;
                return result;
            }
        }
        void deactivate(UUID id, Sample expected) {
            if (id != null && expected != null) states.remove(id, expected);
        }
        public void clear() { states.clear(); }

        Frame drainEvents(UUID id, Sample expected) {
            if (id == null || expected == null || states.get(id) != expected) return null;
            synchronized (expected) {
                long now = System.nanoTime();
                // Report even if no inbound packet has reached this session.
                // Limit periodic diagnostics to the first ~20 seconds of each ride.
                if (expected.diagnosticReports < 10
                    && (expected.diagnosticReports == 0 || now - expected.nextDiagnosticAt >= 0)) {
                    expected.diagnosticReports++;
                    expected.nextDiagnosticAt = now + 2_000_000_000L;
                    System.out.println("[PogoTilt] " + id + " packets=" + expected.packets
                        + " ClientMovement=" + expected.movementPackets
                        + " wishMissing=" + expected.missingWish
                        + " wishZero=" + expected.zeroWish + " wishActive=" + expected.activeWish
                        + " heldUpdates=" + expected.heldUpdates
                        + " secondaryUpdates=" + expected.secondaryUpdates
                        + " directionSamples=" + expected.directionSamples
                        + " kinds=" + expected.packetKinds + " ground=" + expected.description);
                }
                boolean freshWish = expected.wishAt != 0 && now - expected.wishAt <= 250_000_000L;
                Frame frame = new Frame(List.copyOf(expected.events), expected.groundKnown,
                    expected.groundKnown && expected.onGround, now,
                    freshWish ? expected.wishX : 0.0, freshWish ? expected.wishZ : 0.0);
                expected.events.clear();
                expected.pendingPresses = 0;
                return frame;
            }
        }

        @Override public boolean test(@Nonnull PlayerRef player, @Nonnull Packet packet) {
            Sample sample = states.get(player.getUuid());
            if (sample == null) return false;
            synchronized (sample) {
                sample.packets++;
                if (sample.packetKinds.size() < 20) sample.packetKinds.add(packet.getClass().getSimpleName());
                // Refuse slot changes server-side and correct the client's predicted selection
                // on the next world tick. Also protect the temporary item from inventory moves.
                if (packet instanceof SetActiveSlot slot) {
                    if (slot.inventorySectionId != InventoryComponent.HOTBAR_SECTION_ID
                        || slot.activeSlot != sample.lockedSlot) {
                        sample.slotResync = true;
                        return true;
                    }
                    return false;
                }
                if (packet.getClass().getPackageName().equals("com.hypixel.hytale.protocol.packets.inventory")) {
                    sample.slotResync = true;
                    return true;
                }
                if (packet instanceof ClientMovement movement) {
                    sample.movementPackets++;
                    // This is the client's attempted movement, not its position/velocity.
                    var wish = movement.wishMovement;
                    sample.wishX = wish != null && Double.isFinite(wish.x) ? wish.x : 0.0;
                    sample.wishZ = wish != null && Double.isFinite(wish.z) ? wish.z : 0.0;
                    sample.wishAt = System.nanoTime();
                    String wishDescription = wish == null ? "missing"
                        : !PogoTiltControl.hasInput(sample.wishX, sample.wishZ) ? "zero" : "active";
                    switch (wishDescription) {
                        case "missing" -> sample.missingWish++;
                        case "zero" -> sample.zeroWish++;
                        default -> sample.activeWish++;
                    }
                    if (!wishDescription.equals(sample.wishDescription)) {
                        sample.wishDescription = wishDescription;
                        System.out.println("[PogoTilt] " + player.getUuid() + " wishMovement="
                            + wishDescription + " x=" + sample.wishX + " z=" + sample.wishZ);
                    }
                    MovementStates s = movement.movementStates;
                    if (s != null) {
                        String value = "ground=" + s.onGround + " jumping=" + s.jumping
                            + " falling=" + s.falling;
                        if (!sample.description.equals(value)) {
                            System.out.println("[PogoAttach] ClientMovement " + value);
                            sample.description = value;
                        }
                        if (!sample.groundKnown || sample.onGround != s.onGround) {
                            sample.events.add(new Event(null, s.onGround, System.nanoTime()));
                        }
                        sample.groundKnown = true;
                        sample.onGround = s.onGround;
                    }
                } else if (packet instanceof SyncInteractionChains chains && chains.updates != null) {
                    for (var update : chains.updates) {
                        if (update == null) continue;
                        if (update.interactionType == InteractionType.Held
                            || update.interactionType == InteractionType.Secondary) {
                            if (update.interactionType == InteractionType.Held) sample.heldUpdates++;
                            else sample.secondaryUpdates++;
                            // Inspect both initial and later sync updates. MovementCondition
                            // explicitly asks the client to supply its movement direction.
                            if (update.interactionData != null) {
                                for (var data : update.interactionData) {
                                    if (data == null) continue;
                                    sample.directionSamples++;
                                    String report = update.interactionType + " op=" + data.operationCounter
                                        + " direction=" + data.movementDirection;
                                    if (!report.equals(sample.lastDirectionReport)) {
                                        sample.lastDirectionReport = report;
                                        System.out.println("[PogoTilt] MovementCondition " + report);
                                    }
                                }
                            }
                        }
                        if (!update.initial) continue;
                        System.out.println("[PogoAttach] Interaction " + update.interactionType);
                        if ((update.interactionType == InteractionType.Primary
                            || update.interactionType == InteractionType.Ability1)
                            && sample.pendingPresses < 32) {
                            sample.events.add(new Event(update.interactionType,
                                sample.onGround, System.nanoTime()));
                            sample.pendingPresses++;
                        }
                    }
                }
            }
            return false;
        }
    }
}
