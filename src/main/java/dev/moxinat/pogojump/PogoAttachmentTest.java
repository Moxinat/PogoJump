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
import com.hypixel.hytale.protocol.ItemArmorSlot;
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
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.command.system.CommandContext;
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractPlayerCommand;
import com.hypixel.hytale.server.core.entity.entities.player.movement.MovementManager;
import com.hypixel.hytale.server.core.event.events.ecs.UseEntityEvent;
import com.hypixel.hytale.server.core.io.adapter.PlayerPacketFilter;
import com.hypixel.hytale.server.core.modules.entity.component.ModelComponent;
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

/** PoC: the player remains unmounted; a separate pogo NPC follows the player's body. */
public final class PogoAttachmentTest implements Component<EntityStore> {
    private static final double FOOT_OFFSET = 0.9;
    private Ref<EntityStore> other;
    private UUID riderId;
    private boolean playerSide;
    private MovementSettings saved;
    private Box originalBox;
    private ModelComponent lastClientModel;
    private com.hypixel.hytale.protocol.Model originalClientModel;
    private boolean modelSent;

    /** Send a per-player model packet, never mutate the shared server model or its cached packet.
     * The server collision box is extended separately. This isolates local client collision. */
    private static boolean sendClientHitbox(PogoAttachmentTest state, Ref<EntityStore> ref,
                                             ComponentAccessor<EntityStore> access, PlayerRef player) {
        ModelComponent model = access.getComponent(ref, ModelComponent.getComponentType());
        NetworkId id = access.getComponent(ref, NetworkId.getComponentType());
        if (model == null || model.getModel() == null || id == null) return false;
        if (state.modelSent && state.lastClientModel == model) return true;
        com.hypixel.hytale.protocol.Model original = model.getModel().toPacket().clone();
        if (original.hitbox == null) return false;
        com.hypixel.hytale.protocol.Model extended = original.clone();
        // Copy the hitbox explicitly in case the protocol clone is shallow.
        extended.hitbox = new com.hypixel.hytale.protocol.Hitbox(original.hitbox);
        extended.hitbox.minY -= (float) FOOT_OFFSET;
        state.originalClientModel = original;
        state.lastClientModel = model;
        sendModel(player, id.getId(), extended);
        state.modelSent = true;
        System.out.println("[PogoAttach] Owner ModelUpdate: hitbox.minY "
            + original.hitbox.minY + " -> " + extended.hitbox.minY);
        return true;
    }

    private static void sendModel(PlayerRef player, int networkId, com.hypixel.hytale.protocol.Model model) {
        // This PoC assumes normal player entity scale (1). The model's intrinsic scale is unchanged.
        EntityUpdate update = new EntityUpdate(networkId, new ComponentUpdateType[0],
            new ComponentUpdate[] { new ModelUpdate(model, 1f) });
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
            sendModel(player, id.getId(), original);
            System.out.println("[PogoAttach] Owner ModelUpdate: original hitbox restored.");
        }
        state.modelSent = false;
    }
    private ItemStack originalLegs;
    private short reservedSlot = -1;
    private static final String JUMP_ARMOR = "PogoJump_InputArmor";
    private static final short LEGS = (short) ItemArmorSlot.Legs.getValue();

    private static boolean isInputArmor(ItemStack stack) {
        return !ItemStack.isEmpty(stack) && JUMP_ARMOR.equals(stack.getItemId());
    }

    private static boolean equip(PogoAttachmentTest state, Ref<EntityStore> rider,
                                 ComponentAccessor<EntityStore> access, PlayerRef player) {
        var armor = access.getComponent(rider, InventoryComponent.Armor.getComponentType());
        var storage = access.getComponent(rider, InventoryComponent.Storage.getComponentType());
        if (armor == null || storage == null) {
            message(player, "Missing armor or storage inventory.");
            return false;
        }
        var a = armor.getInventory();
        var s = storage.getInventory();
        ItemStack original = a.getItemStack(LEGS);
        if (isInputArmor(original)) {
            message(player, "Temporary armor already equipped. Remove it before attaching again.");
            return false;
        }
        state.originalLegs = ItemStack.isEmpty(original) ? ItemStack.EMPTY : original;
        // Keep real equipment in the persistent inventory, not only in transient ECS state.
        if (!ItemStack.isEmpty(original)) {
            for (short i = 0; i < s.getCapacity(); i++) {
                if (ItemStack.isEmpty(s.getItemStack(i))) {
                    state.reservedSlot = i;
                    break;
                }
            }
            if (state.reservedSlot < 0) {
                message(player, "Need one free inventory slot to keep your original leg armor safe.");
                return false;
            }
            // Remove first; restore immediately if storing fails.
            if (!a.setItemStackForSlot(LEGS, ItemStack.EMPTY, false).succeeded()) return false;
            if (!s.setItemStackForSlot(state.reservedSlot, original, false).succeeded()) {
                a.setItemStackForSlot(LEGS, original, false);
                return false;
            }
        }
        if (!a.setItemStackForSlot(LEGS, new ItemStack(JUMP_ARMOR, 1), false).succeeded()) {
            restoreArmor(state, rider, access, player);
            return false;
        }
        return true;
    }

    private static void restoreArmor(PogoAttachmentTest state, Ref<EntityStore> rider,
                                     ComponentAccessor<EntityStore> access, PlayerRef player) {
        var armor = access.getComponent(rider, InventoryComponent.Armor.getComponentType());
        var storage = access.getComponent(rider, InventoryComponent.Storage.getComponentType());
        if (armor == null) return;
        var a = armor.getInventory();
        ItemStack current = a.getItemStack(LEGS);
        if (isInputArmor(current)) {
            if (!a.setItemStackForSlot(LEGS, ItemStack.EMPTY, false).succeeded()) return;
        } else if (!ItemStack.isEmpty(current)) {
            message(player, "Leg slot changed; original armor remains in inventory.");
            return;
        }
        if (state.reservedSlot < 0 || storage == null) return;
        var s = storage.getInventory();
        ItemStack saved = s.getItemStack(state.reservedSlot);
        if (ItemStack.isEmpty(saved) || !saved.equals(state.originalLegs)) {
            message(player, "Stored armor moved; not overwriting any inventory slots.");
            return;
        }
        if (!s.setItemStackForSlot(state.reservedSlot, ItemStack.EMPTY, false).succeeded()) return;
        if (!a.setItemStackForSlot(LEGS, saved, false).succeeded()) {
            s.setItemStackForSlot(state.reservedSlot, saved, false);
        }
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

    private static void message(PlayerRef player, String text) {
        player.sendMessage(Message.raw("[PogoAttach] " + text));
    }

    private static void detach(Ref<EntityStore> rider, PogoAttachmentTest state,
                               ComponentType<EntityStore, PogoAttachmentTest> type,
                               InputTrace trace, ComponentAccessor<EntityStore> access) {
        if (state == null || !state.playerSide) return;
        PlayerRef player = access.getComponent(rider, PlayerRef.getComponentType());
        if (player != null) {
            restoreArmor(state, rider, access, player);
            restoreBox(state, rider, access);
            restoreClientHitbox(state, rider, access, player);
            restore(state, access.getComponent(rider, MovementManager.getComponentType()), player);
            message(player, "Detached; armor, hitbox and movement restoration requested.");
        }
        trace.deactivate(state.riderId);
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
            if (!equip(state, rider, commands, player)) {
                message(player, "Could not equip temporary jump armor.");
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
            commands.addComponent(rider, type, state);
            commands.addComponent(pogo, type, marker);
            lock(movement.getSettings());
            movement.update(player.getPacketHandler());
            trace.activate(player.getUuid());
            message(player, "Attached. Testing local model hitbox and extra-jump cancellation. /pogolaunch to test; /pogodetach to leave.");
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
            return Set.of(new SystemDependency<>(Order.AFTER, PlayerSystems.ProcessPlayerInput.class));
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
                else trace.deactivate(state.riderId);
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
            var armor = chunk.getComponent(index, InventoryComponent.Armor.getComponentType());
            BoundingBox bounding = chunk.getComponent(index, BoundingBox.getComponentType());
            if (armor == null || !isInputArmor(armor.getInventory().getItemStack(LEGS)) || bounding == null) {
                detach(self, state, type, trace, commands);
                commands.removeComponent(self, type);
                commands.removeComponent(other, type);
                return;
            }
            extendBox(bounding, state.originalBox);
            if (lock(movement.getSettings())) movement.update(player.getPacketHandler());
            sendClientHitbox(state, self, commands, player);

            InputTrace.Correction correction = trace.consumeCorrection(state.riderId);
            if (correction != null) {
                Velocity velocity = chunk.getComponent(index, Velocity.getComponentType());
                if (velocity != null) {
                    velocity.addInstruction(new Vector3d(correction.before()), new VelocityConfig(), ChangeVelocityType.Set);
                    System.out.println("[PogoAttach] ExtraJump " + correction.jumpCount()
                        + ": restore velocity " + correction.before() + " (reported at jump: "
                        + correction.atJump() + ")");
                }
            }
            Rotation3f r = body.getRotation();
            // The NPC pivot is at its base. Position it under the player's feet.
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
            message(player, "Requested upward player velocity 20. Press Space in the air.");
        }
    }

    /** Observes packets on the network thread; all velocity instructions execute on the world thread. */
    public static final class InputTrace implements PlayerPacketFilter {
        private static final long MAX_SAMPLE_AGE = 250_000_000L;
        private final ConcurrentHashMap<UUID, Sample> states = new ConcurrentHashMap<>();

        private static final class Sample {
            String description = "";
            boolean groundKnown;
            boolean onGround;
            int extraJumps;
            Vector3d lastVelocity;
            long lastVelocityTime;
            Correction pending;
        }

        record Correction(int jumpCount, Vector3d before, Vector3d atJump, long time) {}

        void activate(UUID id) { states.put(id, new Sample()); }
        void deactivate(UUID id) { if (id != null) states.remove(id); }
        public void clear() { states.clear(); }

        Correction consumeCorrection(UUID id) {
            Sample sample = states.get(id);
            if (sample == null) return null;
            synchronized (sample) {
                Correction correction = sample.pending;
                sample.pending = null;
                if (correction == null || sample.onGround
                    || System.nanoTime() - correction.time() > MAX_SAMPLE_AGE) return null;
                return correction;
            }
        }

        @Override public boolean test(@Nonnull PlayerRef player, @Nonnull Packet packet) {
            UUID id = player.getUuid();
            Sample sample = states.get(id);
            if (sample == null) return false;
            // Keep the temporary equipment in its slot during this isolated test.
            if (packet.getClass().getPackageName().equals("com.hypixel.hytale.protocol.packets.inventory")
                && !packet.getClass().getSimpleName().equals("SetActiveSlot")) return true;
            if (packet instanceof ClientMovement movement) {
                long now = System.nanoTime();
                Vector3d current = movement.velocity == null ? null
                    : new Vector3d(movement.velocity.x, movement.velocity.y, movement.velocity.z);
                if (current != null && !current.isFinite()) current = null;
                synchronized (sample) {
                    MovementStates s = movement.movementStates;
                    if (s != null) {
                        String value = "ground=" + s.onGround + " jumping=" + s.jumping
                            + " falling=" + s.falling + " extraJumpsUsed=" + s.extraJumpsUsed;
                        if (!sample.description.equals(value)) {
                            System.out.println("[PogoAttach] ClientMovement " + value);
                            sample.description = value;
                        }
                        int count = s.extraJumpsUsed;
                        if (sample.groundKnown && !sample.onGround && !s.onGround
                            && count > sample.extraJumps) {
                            if (sample.lastVelocity != null && now - sample.lastVelocityTime <= MAX_SAMPLE_AGE) {
                                // Capture the previous packet's velocity before storing the current one.
                                sample.pending = new Correction(count, new Vector3d(sample.lastVelocity), current, now);
                            } else {
                                System.out.println("[PogoAttach] ExtraJump " + count + ": no recent pre-jump velocity sample.");
                            }
                        }
                        if (s.onGround) {
                            sample.pending = null;
                            sample.lastVelocity = null;
                        }
                        sample.groundKnown = true;
                        sample.onGround = s.onGround;
                        sample.extraJumps = count;
                    }
                    if (current != null && sample.groundKnown && !sample.onGround) {
                        sample.lastVelocity = current;
                        sample.lastVelocityTime = now;
                    }
                }
            } else if (packet instanceof SyncInteractionChains chains && chains.updates != null) {
                for (var update : chains.updates) {
                    if (update != null && update.initial)
                        System.out.println("[PogoAttach] Interaction " + update.interactionType);
                }
            }
            return false;
        }
    }
}
