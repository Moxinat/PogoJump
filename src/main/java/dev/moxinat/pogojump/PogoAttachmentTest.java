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
import com.hypixel.hytale.protocol.Direction;
import com.hypixel.hytale.protocol.ModelTransform;
import com.hypixel.hytale.protocol.TransformUpdate;
import com.hypixel.hytale.server.core.modules.entity.teleport.PendingTeleport;
import com.hypixel.hytale.server.core.modules.collision.CollisionModule;
import com.hypixel.hytale.server.core.modules.collision.CollisionResult;
import com.hypixel.hytale.server.core.modules.entity.player.PlayerSkinComponent;
import com.hypixel.hytale.server.core.inventory.InventoryComponent;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.inventory.container.ItemContainer;
import com.hypixel.hytale.server.core.entity.movement.MovementStatesComponent;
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
import com.hypixel.hytale.server.core.modules.entity.tracker.EntityTrackerSystems;
import com.hypixel.hytale.server.core.asset.type.model.config.Model;
import com.hypixel.hytale.server.core.asset.type.model.config.ModelAsset;
import com.hypixel.hytale.server.core.modules.entity.component.PersistentModel;
import com.hypixel.hytale.server.core.asset.type.model.config.ModelAttachment;
import com.hypixel.hytale.server.core.modules.entity.component.Interactable;
import com.hypixel.hytale.server.core.modules.entity.component.Intangible;
import com.hypixel.hytale.protocol.InteractionType;
import com.hypixel.hytale.protocol.AnimationSlot;
import com.hypixel.hytale.server.core.entity.AnimationUtils;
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

/** The placed prop is a hidden logical ride anchor; the ridden pogo is a native player model attachment. */
public final class PogoAttachmentTest implements Component<EntityStore> {
    private static final double FOOT_OFFSET = 0.0;
    private static final long NATIVE_JUMP_ECHO_NANOS = 100_000_000L;
    private long lastPogoLaunchAt;
    private long mountedAt;
    private static final long DISMOUNT_GRACE_NANOS = 400_000_000L;
    private static final ConcurrentHashMap<UUID, Long> RECENT_MOUNTS = new ConcurrentHashMap<>();
    private Ref<EntityStore> other;
    private UUID riderId;
    private boolean playerSide;
    // Only the pogo-side marker owns the active jump series.
    private PogoJumpTiming jumpTiming;
    // Runtime score follows the rider, never the persistent player data.
    private final PogoScoreTracker scoreTracker = new PogoScoreTracker();

    public int getCurrentScore() { return scoreTracker.currentScore(); }
    boolean isRider() { return playerSide; }
    boolean hasActiveScore() { return scoreTracker.isActive(); }
    private int finishedScore;
    private long scoreFinishedAt;
    private boolean finishedNewRecord;
    int getFinishedScore() { return finishedScore; }
    long getScoreFinishedAt() { return scoreFinishedAt; }
    boolean isFinishedNewRecord() { return finishedNewRecord; }
    private InputTrace.Sample inputSession;
    private MovementSettings saved;
    private Box originalBox;
    private ModelComponent lastClientModel;
    private Model originalRideModel;
    private Model mountedRideModel;
    private boolean removedInteractable;
    private boolean addedIntangible;
    private static final String ATTACHMENT_MODEL = "Items/PogoJump/PogoStick_Attachment.blockymodel";
    private static final String RIDE_ANIMATIONS = "PogoJump";
    private static final long REST_ANIM_DELAY_NANOS = 700_000_000L;
    private static final long REST_CROUCH_ANIM_DELAY_NANOS = 330_000_000L;
    // Player-side animation state; never influences the jump series.
    private String rideAnimation;
    private long restAnimDueAt;
    private com.hypixel.hytale.protocol.Model originalClientModel;
    private boolean modelSent;
    // Authoritative requested body tilt, independent of client movement feedback.
    private Rotation3f desiredBodyRotation;
    private boolean wasdTiltActive;
    private float rideYaw;
    private boolean rotationOnly;
    private Rotation3f lastSentTilt;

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

    /** Follow the same rotation convention as the visual pogo's foot offset.
     * Keep ground jumps upward, even if a buffered input lands during an airborne flip. */
    private static Vector3d jumpVelocity(double force, Rotation3f rotation) {
        PogoTiltControl.Angles grounded = PogoTiltControl.step(rotation.pitch(), rotation.roll(),
            0.0, 0.0, 0f, true, 0f);
        return new Vector3d(0, force, 0)
            .rotateX(grounded.pitch()).rotateZ(grounded.roll()).rotateY(rotation.yaw());
    }

    private static boolean teleportPending(Ref<EntityStore> rider, ComponentAccessor<EntityStore> access) {
        // The target server API does not expose isEmpty(). The pending component itself
        // represents an outstanding client acknowledgement.
        return access.getComponent(rider, Teleport.getComponentType()) != null
            || access.getComponent(rider, PendingTeleport.getComponentType()) != null;
    }

    /** Native collision sweep for the first 50 ms of a proposed launch. Ignore floor
     * contacts we move away from, but reject motion into a blocking surface. */
    private static boolean launchBlocked(World world, Box box, Vector3d position, Vector3d velocity,
                                         ComponentAccessor<EntityStore> access) {
        Vector3d travel = new Vector3d(velocity).mul(0.05);
        CollisionResult result = new CollisionResult(true, false);
        CollisionModule.findCollisions(box, new Vector3d(position), travel, false, result, access);
        for (int i = 0; i < result.getBlockCollisionCount(); i++) {
            var hit = result.getBlockCollision(i);
            if (hit.collisionStart > 1.0) continue;
            if (hit.collisionNormal.dot(travel) < -1e-6) return true;
            if (hit.overlapping && hit.collisionNormal.lengthSquared() < 1e-10) return true;
        }
        // Short-distance collisions can have no usable normal. Validate the endpoint too.
        return CollisionModule.get().validatePosition(world, box,
            new Vector3d(position).add(travel), new CollisionResult()) == CollisionModule.VALIDATE_INVALID;
    }

    /** Integrate camera-relative movement, keep the tilt after key release, and avoid
     * sending a new teleport until the client acknowledges the previous one. */
    private static void updateWasdTilt(PogoAttachmentTest state, InputTrace.Frame frame, float dt,
                                       Ref<EntityStore> rider, TransformComponent body, HeadRotation head,
                                       CommandBuffer<EntityStore> commands, boolean launchedThisTick, boolean resting) {
        if (frame == null || head == null || !frame.groundKnown()) return;
        Rotation3f actual = body.getRotation();
        Rotation3f previous = state.desiredBodyRotation != null
            ? state.desiredBodyRotation : new Rotation3f(0f, state.rideYaw, 0f);
        // A press and release may both arrive before the next world tick. Replay
        // those completed, previously unconsumed direction segments before the held input.
        boolean hasInput = !resting && (!frame.pulses().isEmpty()
            || PogoTiltControl.hasInput(frame.localX(), frame.localZ()));
        if (hasInput) state.wasdTiltActive = true;
        PogoTiltControl.Angles angles = new PogoTiltControl.Angles(previous.pitch(), previous.roll());
        if (resting) {
            // Idle animations expect an upright character; don't let held WASD
            // compete with recovery while the pogo is at rest.
            angles = PogoTiltControl.settleUpright(angles.pitch(), angles.roll(), dt);
        } else {
            for (InputTrace.TiltPulse pulse : frame.pulses()) {
                angles = PogoTiltControl.step(angles.pitch(), angles.roll(), pulse.x(), pulse.z(),
                    0f, pulse.grounded(), pulse.seconds());
            }
            angles = PogoTiltControl.step(angles.pitch(), angles.roll(),
                frame.localX(), frame.localZ(), 0f, frame.grounded(), dt);
        }
        // Free native camera: aim WASD tilt relative to the current view, but do not
        // force the camera or send yaw-only corrections while the keys are released.
        state.rideYaw = hasInput ? head.getRotation().yaw() : actual.yaw();
        Rotation3f target = new Rotation3f(angles.pitch(), state.rideYaw, angles.roll());
        state.desiredBodyRotation = target;

        if (launchedThisTick || teleportPending(rider, commands)) return;
        // Don't continually correct position on idle frames just because the client
        // locally changed its body orientation. Send a new rotation when the target changes.
        Rotation3f sent = state.lastSentTilt;
        // Send the final exact upright pose once, even below the usual sync threshold.
        boolean finalUpright = resting && target.pitch() == 0f && target.roll() == 0f
            && sent != null && (sent.pitch() != 0f || sent.roll() != 0f);
        if (sent != null && !finalUpright && !PogoTiltControl.differs(sent.pitch(), hasInput ? sent.yaw() : target.yaw(), sent.roll(),
            target.pitch(), target.yaw(), target.roll())) {
            if (state.rotationOnly) body.setRotation(target);
            return;
        }

        if (state.rotationOnly) {
            // Experimental owner update: no position and no teleport acknowledgement.
            // Vanilla only sends this update to other players; local acceptance needs testing.
            PlayerRef player = commands.getComponent(rider, PlayerRef.getComponentType());
            NetworkId id = commands.getComponent(rider, NetworkId.getComponentType());
            if (player == null || id == null) return;
            body.setRotation(target);
            TransformUpdate rotation = new TransformUpdate(new ModelTransform(null,
                new Direction(target.yaw(), target.pitch(), target.roll()), null));
            EntityUpdate update = new EntityUpdate(id.getId(), new ComponentUpdateType[0],
                new ComponentUpdate[] { rotation });
            player.getPacketHandler().writeNoCache(new EntityUpdates(new int[0], new EntityUpdate[] { update }));
        } else {
            Rotation3f h = head.getRotation();
            Teleport tilt = Teleport.createExact(new Vector3d(body.getPosition()), target,
                new Rotation3f(h.pitch(), h.yaw(), h.roll()));
            tilt.withoutVelocityReset();
            commands.addComponent(rider, Teleport.getComponentType(), tilt);
        }
        state.lastSentTilt = new Rotation3f(target.pitch(), target.yaw(), target.roll());
    }

    /** Preserve every original model property, add one attachment and extend the model's hitbox.
     * Never mutate the shared asset or its cached protocol packet. The native tracker replicates
     * the new ModelComponent to other viewers, including players who arrive later. */
    private static Model createRideModel(Model original, PlayerSkin skin, UUID playerId,
                                         PogoSkinRegistry.Skin cosmetic) {
        Box box = original.getBoundingBox().clone();
        box.getMin().y -= FOOT_OFFSET;
        return PogoRideSkin.build(original, skin, playerId, cosmetic.id(), box,
            new ModelAttachment(ATTACHMENT_MODEL, cosmetic.texture(), null, null, 1.0));
    }

    private static Model createPropSkin(PogoSkinRegistry.Skin skin, Model current) {
        ModelAsset asset = ModelAsset.getAssetMap().getAsset(skin.propModelId());
        return asset == null ? null : Model.createScaledModel(asset, current.getScale());
    }

    private static void applyPropSkin(Ref<EntityStore> prop, Model model, ComponentAccessor<EntityStore> access) {
        access.putComponent(prop, ModelComponent.getComponentType(), new ModelComponent(model));
        PersistentModel persistent = access.getComponent(prop, PersistentModel.getComponentType());
        if (persistent != null) persistent.setModelReference(model.toReference());
    }

    /** Called on the world thread, only from the active ride's customization page. */
    static boolean equipSkin(Ref<EntityStore> rider, Store<EntityStore> store,
                             ComponentType<EntityStore, PogoAttachmentTest> type,
                             PogoAttachmentTest expectedRide, String skinId) {
        PogoPlayerData data = store.getComponent(rider, PogoPlayerData.getComponentType());
        var skin = PogoSkinRegistry.get(skinId).orElse(null);
        if (data == null || skin == null || !skin.isUnlocked(data.getHighScore())) return false;
        if (!applyAppearance(rider, store, type, expectedRide, data.appearanceFor(skin))) return false;
        return data.equipSkin(skinId);
    }

    static boolean equipColors(Ref<EntityStore> rider, Store<EntityStore> store,
                               ComponentType<EntityStore, PogoAttachmentTest> type,
                               PogoAttachmentTest expectedRide, PogoColors colors) {
        PogoPlayerData data = store.getComponent(rider, PogoPlayerData.getComponentType());
        if (data == null || !data.canCustomize())
            return appearanceFailed(rider, store, "Standard skin must be equipped.");
        var appearance = colors == null ? PogoSkinRegistry.getDefault() : colors.appearance();
        if (!applyAppearance(rider, store, type, expectedRide, appearance)) return false;
        data.setCustomColors(colors);
        return true;
    }

    private static boolean appearanceFailed(Ref<EntityStore> rider, Store<EntityStore> store, String reason) {
        System.out.println("[PogoJump] Appearance failed: " + reason);
        PlayerRef player = store.getComponent(rider, PlayerRef.getComponentType());
        if (player != null) player.sendMessage(Message.raw("[PogoJump] " + reason));
        return false;
    }

    /** Reuse the existing model replacement path for skins and color combinations. */
    private static boolean applyAppearance(Ref<EntityStore> rider, Store<EntityStore> store,
                                            ComponentType<EntityStore, PogoAttachmentTest> type,
                                            PogoAttachmentTest expectedRide, PogoSkinRegistry.Skin skin) {
        PogoAttachmentTest state = store.getComponent(rider, type);
        if (state == null || state != expectedRide || !state.playerSide)
            return appearanceFailed(rider, store, "No matching active ride. Close the menu and mount again.");
        Ref<EntityStore> prop = state.other;
        if (prop == null || !prop.isValid() || prop.getStore() != store)
            return appearanceFailed(rider, store, "The linked pogo entity is unavailable.");
        PogoAttachmentTest marker = store.getComponent(prop, type);
        if (marker == null || marker.playerSide || !rider.equals(marker.other))
            return appearanceFailed(rider, store, "The pogo ride link is invalid.");
        PlayerRef player = store.getComponent(rider, PlayerRef.getComponentType());
        PlayerSkinComponent playerSkin = store.getComponent(rider, PlayerSkinComponent.getComponentType());
        ModelComponent current = store.getComponent(rider, ModelComponent.getComponentType());
        ModelComponent propModel = store.getComponent(prop, ModelComponent.getComponentType());
        if (player == null || playerSkin == null || playerSkin.getPlayerSkin() == null)
            return appearanceFailed(rider, store, "Player cosmetics are unavailable.");
        if (current == null || current.getModel() != state.mountedRideModel || state.originalRideModel == null)
            return appearanceFailed(rider, store, "Player ride model no longer matches the active ride.");
        if (propModel == null || propModel.getModel() == null
            || !PogoSkinRegistry.isPogoModel(propModel.getModel().getModelAssetId()))
            return appearanceFailed(rider, store, "Placed pogo model is unavailable or unrecognized.");
        if (skin.propModelId().equals(propModel.getModel().getModelAssetId())) return true;

        // Prepare both models before changing any components or the saved selection.
        Model nextRide;
        Model nextProp;
        try {
            nextRide = createRideModel(state.originalRideModel, playerSkin.getPlayerSkin(), player.getUuid(), skin);
            nextProp = createPropSkin(skin, propModel.getModel());
        } catch (IllegalArgumentException ex) {
            return appearanceFailed(rider, store, "Could not build appearance: " + ex.getMessage());
        }
        if (nextProp == null)
            return appearanceFailed(rider, store, "Missing model asset: " + skin.propModelId());
        state.mountedRideModel = nextRide;
        store.putComponent(rider, ModelComponent.getComponentType(), new ModelComponent(nextRide));
        applyPropSkin(prop, nextProp, store);
        // Owner needs the full model update; the tracker handles other viewers.
        sendClientHitbox(state, rider, store, player);
        if (state.rideAnimation != null) playRide(state, rider, state.rideAnimation, store);
        return true;
    }

    private static void restoreRideModel(PogoAttachmentTest state, Ref<EntityStore> rider,
                                         ComponentAccessor<EntityStore> access) {
        ModelComponent current = access.getComponent(rider, ModelComponent.getComponentType());
        if (state.originalRideModel != null && current != null
            && current.getModel() == state.mountedRideModel) {
            access.putComponent(rider, ModelComponent.getComponentType(), new ModelComponent(state.originalRideModel));
            markSkinDirty(rider, access);
        }
    }

    /** Vanilla model reset also marks the existing cosmetic skin dirty. Without this,
     * the tracker can send a new model with no matching skin update to existing viewers. */
    private static void markSkinDirty(Ref<EntityStore> rider, ComponentAccessor<EntityStore> access) {
        PlayerSkinComponent skin = access.getComponent(rider, PlayerSkinComponent.getComponentType());
        if (skin != null) skin.setNetworkOutdated();
    }

    private static void hideProp(PogoAttachmentTest marker, Ref<EntityStore> prop,
                                 ComponentAccessor<EntityStore> access) {
        if (access.getComponent(prop, Interactable.getComponentType()) != null) {
            marker.removedInteractable = true;
            access.removeComponent(prop, Interactable.getComponentType());
        }
        if (access.getComponent(prop, Intangible.getComponentType()) == null) {
            marker.addedIntangible = true;
            access.addComponent(prop, Intangible.getComponentType(), Intangible.INSTANCE);
        }
    }

    private static void revealProp(PogoAttachmentTest marker, Ref<EntityStore> prop,
                                   ComponentAccessor<EntityStore> access) {
        if (marker == null || marker.playerSide || prop == null || !prop.isValid()) return;
        if (marker.removedInteractable && access.getComponent(prop, Interactable.getComponentType()) == null) {
            access.addComponent(prop, Interactable.getComponentType(), Interactable.INSTANCE);
        }
        if (marker.addedIntangible) access.tryRemoveComponent(prop, Intangible.getComponentType());
        TransformComponent transform = access.getComponent(prop, TransformComponent.getComponentType());
        if (transform != null) transform.setRotation(new Rotation3f(0f, transform.getRotation().yaw(), 0f));
    }

    /** Send the owner the same model with its native attachment and extended hitbox. */
    private static boolean sendClientHitbox(PogoAttachmentTest state, Ref<EntityStore> ref,
                                             ComponentAccessor<EntityStore> access, PlayerRef player) {
        ModelComponent model = access.getComponent(ref, ModelComponent.getComponentType());
        NetworkId id = access.getComponent(ref, NetworkId.getComponentType());
        PlayerSkinComponent skin = access.getComponent(ref, PlayerSkinComponent.getComponentType());
        if (model == null || model.getModel() == null || id == null || skin == null || skin.getPlayerSkin() == null) return false;
        if (state.modelSent && state.lastClientModel == model) return true;
        if (model.getModel() != state.mountedRideModel) return false;
        com.hypixel.hytale.protocol.Model original = state.originalRideModel.toPacket().clone();
        com.hypixel.hytale.protocol.Model extended = model.getModel().toPacket().clone();
        if (original.hitbox == null || extended.hitbox == null) return false;
        state.originalClientModel = original;
        state.lastClientModel = model;
        sendModel(player, id.getId(), extended, null);
        state.modelSent = true;
        System.out.println("[PogoAttach] Owner ModelUpdate: hitbox.minY "
            + original.hitbox.minY + " -> " + extended.hitbox.minY);
        return true;
    }

    private static void sendModel(PlayerRef player, int networkId, com.hypixel.hytale.protocol.Model model, PlayerSkin skin) {
        // Apply the model first, then explicitly reapply the player's own cosmetic skin.
        // Separate updates avoid relying on component ordering inside a single update.
        EntityUpdate update = new EntityUpdate(networkId, new ComponentUpdateType[0],
            new ComponentUpdate[] { new ModelUpdate(model, 1f) });
        player.getPacketHandler().writeNoCache(new EntityUpdates(new int[0], new EntityUpdate[] { update }));
        if (skin != null) {
            EntityUpdate skinUpdate = new EntityUpdate(networkId, new ComponentUpdateType[0],
                new ComponentUpdate[] { new PlayerSkinUpdate(skin) });
            player.getPacketHandler().writeNoCache(new EntityUpdates(new int[0], new EntityUpdate[] { skinUpdate }));
        }
    }

    private static void restoreClientHitbox(PogoAttachmentTest state, Ref<EntityStore> ref,
                                                ComponentAccessor<EntityStore> access, PlayerRef player) {
        if (!state.modelSent || state.originalClientModel == null) return;
        NetworkId id = access.getComponent(ref, NetworkId.getComponentType());
        ModelComponent current = access.getComponent(ref, ModelComponent.getComponentType());
        if (id != null) {
            com.hypixel.hytale.protocol.Model original = current != null && current.getModel() != null
                && current.getModel() != state.mountedRideModel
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

    /** Remove temporary controller items only, never real inventory items. */
    static int purgeControllers(Ref<EntityStore> rider, ComponentAccessor<EntityStore> access) {
        List<ItemContainer> containers = new ArrayList<>();
        var hotbar = access.getComponent(rider, InventoryComponent.Hotbar.getComponentType());
        var storage = access.getComponent(rider, InventoryComponent.Storage.getComponentType());
        var backpack = access.getComponent(rider, InventoryComponent.Backpack.getComponentType());
        var utility = access.getComponent(rider, InventoryComponent.Utility.getComponentType());
        if (hotbar != null) containers.add(hotbar.getInventory());
        if (storage != null) containers.add(storage.getInventory());
        if (backpack != null) containers.add(backpack.getInventory());
        if (utility != null) containers.add(utility.getInventory());
        int removed = 0;
        for (ItemContainer container : containers) {
            if (container == null) continue;
            for (short i = 0; i < container.getCapacity(); i++) {
                if (isController(container.getItemStack(i))
                    && container.setItemStackForSlot(i, ItemStack.EMPTY, false).succeeded()) removed++;
            }
        }
        return removed;
    }

    /** Clean up controllers surviving a disconnect, crash or interrupted mount. */
    public static final class ControllerSweep extends EntityTickingSystem<EntityStore> {
        private final ComponentType<EntityStore, PogoAttachmentTest> type;
        private final ConcurrentHashMap<Ref<EntityStore>, Long> lastCheck = new ConcurrentHashMap<>();
        public ControllerSweep(ComponentType<EntityStore, PogoAttachmentTest> type) { this.type = type; }
        @Nonnull @Override public Query<EntityStore> getQuery() {
            return Query.and(PlayerRef.getComponentType(), InventoryComponent.Hotbar.getComponentType());
        }
        @Override public void tick(float dt, int index, @Nonnull ArchetypeChunk<EntityStore> chunk,
            @Nonnull Store<EntityStore> store, @Nonnull CommandBuffer<EntityStore> commands) {
            Ref<EntityStore> rider = chunk.getReferenceTo(index);
            long now = System.nanoTime();
            Long last = lastCheck.get(rider);
            if (last != null && now - last < 1_000_000_000L) return;
            lastCheck.keySet().removeIf(ref -> !ref.isValid());
            lastCheck.put(rider, now);
            PogoAttachmentTest state = commands.getComponent(rider, type);
            if (state != null && state.playerSide) return;
            PlayerRef player = chunk.getComponent(index, PlayerRef.getComponentType());
            if (player == null) return;
            Long mounted = RECENT_MOUNTS.get(player.getUuid());
            if (mounted != null && now - mounted < 3_000_000_000L) return;
            RECENT_MOUNTS.entrySet().removeIf(e -> now - e.getValue() >= 3_000_000_000L);
            int removed = purgeControllers(rider, commands);
            if (removed > 0) System.out.println("[PogoJump] removed " + removed + " stale controller slots");
        }
    }

    private static void pickUp(Ref<EntityStore> pogo, Ref<EntityStore> rider,
                               CommandBuffer<EntityStore> commands, PlayerRef player) {
        ItemStack item = new ItemStack("PogoStick", 1);
        var hotbar = commands.getComponent(rider, InventoryComponent.Hotbar.getComponentType());
        boolean added = hotbar != null && hotbar.getInventory().addItemStack(item).succeeded();
        if (!added) {
            var storage = commands.getComponent(rider, InventoryComponent.Storage.getComponentType());
            added = storage != null && storage.getInventory().addItemStack(item).succeeded();
        }
        if (!added) {
            message(player, "No room in your inventory to pick up the pogo.");
            return;
        }
        commands.removeEntity(pogo, RemoveReason.REMOVE);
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
        boolean changed = s.baseSpeed != 0 || s.jumpForce != 0.5f
            || s.airControlMinMultiplier != 0 || s.airControlMaxMultiplier != 0
            || s.jumpBufferDuration != 0.3f || s.jumpBufferMaxYVelocity != 1000f;
        s.baseSpeed = 0;
        // Keep native jumping enabled so ClientMovement can report the jump state.
        // The real pogo impulse still comes from our timing/collision system.
        s.jumpForce = 0.5f;
        s.airControlMinMultiplier = 0;
        s.airControlMaxMultiplier = 0;
        s.jumpBufferDuration = 0.3f;
        s.jumpBufferMaxYVelocity = 1000f;
        return changed;
    }

    private static void restore(PogoAttachmentTest state, MovementManager movement, PlayerRef rider) {
        if (state.saved == null || movement == null || movement.getSettings() == null) return;
        MovementSettings s = movement.getSettings();
        s.baseSpeed = state.saved.baseSpeed;
        s.jumpForce = state.saved.jumpForce;
        s.jumpBufferDuration = state.saved.jumpBufferDuration;
        s.jumpBufferMaxYVelocity = state.saved.jumpBufferMaxYVelocity;
        s.airControlMinMultiplier = state.saved.airControlMinMultiplier;
        s.airControlMaxMultiplier = state.saved.airControlMaxMultiplier;
        movement.update(rider.getPacketHandler());
    }

    private static void playRide(PogoAttachmentTest state, Ref<EntityStore> rider, String animation,
                                 ComponentAccessor<EntityStore> access) {
        state.rideAnimation = animation;
        try {
            AnimationUtils.playAnimation(rider, AnimationSlot.Action, RIDE_ANIMATIONS, animation, true, access);
        } catch (RuntimeException ex) {
            System.out.println("[PogoJump] animation " + animation + " failed: " + ex);
        }
    }

    private static void stopRideAnimation(Ref<EntityStore> rider, ComponentAccessor<EntityStore> access) {
        try {
            AnimationUtils.stopAnimation(rider, AnimationSlot.Action, true, access);
        } catch (RuntimeException ex) {
            System.out.println("[PogoJump] animation cleanup failed: " + ex);
        }
    }

    /** Map the existing timing state onto Del's Action-slot animations. */
    private static void updateRideAnimation(PogoAttachmentTest state, PogoJumpTiming timing,
                                            InputTrace.Frame frame, Ref<EntityStore> rider,
                                            boolean launched, boolean landed, boolean resting,
                                            ComponentAccessor<EntityStore> access) {
        if (timing == null || frame == null || !frame.groundKnown()) return;
        long now = System.nanoTime();
        if (launched) {
            playRide(state, rider, "PogoLaunch", access);
            state.restAnimDueAt = 0L;
            return;
        }
        if (!frame.grounded()) {
            // External falls should not retain a looping ground idle Action.
            if (state.rideAnimation != null && (state.rideAnimation.startsWith("PogoRest")
                || state.rideAnimation.startsWith("PogoStop") || state.rideAnimation.equals("PogoLand"))) {
                stopRideAnimation(rider, access);
                state.rideAnimation = null;
                state.restAnimDueAt = 0L;
            }
            return;
        }
        boolean crouching = timing.isCrouching();
        if (resting) {
            if (landed || "PogoLaunch".equals(state.rideAnimation) || "PogoLand".equals(state.rideAnimation)) {
                playRide(state, rider, crouching ? "PogoStopCrouch" : "PogoStop", access);
                state.restAnimDueAt = now + (crouching ? REST_CROUCH_ANIM_DELAY_NANOS : REST_ANIM_DELAY_NANOS);
                return;
            }
            if (now < state.restAnimDueAt) return;
            String idle = crouching ? "PogoRestCrouch" : "PogoRest";
            if (!idle.equals(state.rideAnimation)) playRide(state, rider, idle, access);
        } else if (landed) {
            playRide(state, rider, "PogoLand", access);
        } else if (state.rideAnimation == null || state.rideAnimation.startsWith("PogoRest")) {
            String idle = crouching ? "PogoRestCrouch" : "PogoRest";
            if (!idle.equals(state.rideAnimation)) playRide(state, rider, idle, access);
        }
    }

    private static void logReset(PogoAttachmentTest state, String reason) {
        System.out.println("[PogoJump] " + state.riderId + " reset: " + reason
            + "; next=" + PogoJumpTiming.BASE_FORCE);
    }

    private static void message(PlayerRef player, String text) {
        player.sendMessage(Message.raw("[PogoAttach] " + text));
    }

    private static void finishScore(Ref<EntityStore> rider, PogoAttachmentTest state,
                                    ComponentAccessor<EntityStore> access, String reason) {
        if (!state.scoreTracker.isActive()) return;
        int score = state.scoreTracker.finish();
        var dataType = PogoPlayerData.getComponentType();
        if (dataType == null) return;
        PogoPlayerData data = access.getComponent(rider, dataType);
        if (data == null) {
            data = new PogoPlayerData();
            access.addComponent(rider, dataType, data);
        }
        boolean record = data.recordScore(score);
        state.finishedScore = score;
        state.scoreFinishedAt = System.nanoTime();
        state.finishedNewRecord = record;
        PlayerRef player = access.getComponent(rider, PlayerRef.getComponentType());
        if (player != null && score > 0) {
            message(player, "Score: " + score + (record ? " - New high score!" : " | Best: " + data.getHighScore()));
        }
        System.out.println("[PogoJump] Score series ended (" + reason + "): " + score);
    }

    private static Rotation3f scoreRotation(PogoAttachmentTest state, TransformComponent body) {
        return state.desiredBodyRotation != null ? state.desiredBodyRotation : body.getRotation();
    }

    private static void detach(Ref<EntityStore> rider, PogoAttachmentTest state,
                               ComponentType<EntityStore, PogoAttachmentTest> type,
                               InputTrace trace, ComponentAccessor<EntityStore> access) {
        if (state == null || !state.playerSide) return;
        finishScore(rider, state, access, "dismount");
        PlayerRef player = access.getComponent(rider, PlayerRef.getComponentType());
        if (player != null) {
            stopRideAnimation(rider, access);
            restoreController(state, rider, access, player);
            purgeControllers(rider, access);
            restoreRideModel(state, rider, access);
            restoreBox(state, rider, access);
            restoreClientHitbox(state, rider, access, player);
            restore(state, access.getComponent(rider, MovementManager.getComponentType()), player);
            // Restore an upright body without changing the camera or velocity.
            if (state.wasdTiltActive && !teleportPending(rider, access)) {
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
        if (state.other != null && state.other.isValid() && state.other.getStore() == rider.getStore()) {
            PogoAttachmentTest marker = access.getComponent(state.other, type);
            if (marker != null && rider.equals(marker.other)) revealProp(marker, state.other, access);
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
                || !PogoSkinRegistry.isPogoModel(model.getModel().getModelAssetId())) return;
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
                if (System.nanoTime() - existing.mountedAt < DISMOUNT_GRACE_NANOS) return;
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

            MovementStatesComponent movementStates = commands.getComponent(rider, MovementStatesComponent.getComponentType());
            MovementStates nativeStates = movementStates == null ? null : movementStates.getMovementStates();
            if (nativeStates != null && (nativeStates.crouching || nativeStates.forcedCrouching)) {
                pickUp(pogo, rider, commands, player);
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
            ModelComponent playerModel = commands.getComponent(rider, ModelComponent.getComponentType());
            if (playerModel == null || playerModel.getModel() == null
                || playerModel.getModel().getBoundingBox() == null) {
                message(player, "Missing player model for pogo attachment.");
                return;
            }
            PlayerSkinComponent playerSkin = commands.getComponent(rider, PlayerSkinComponent.getComponentType());
            if (playerSkin == null || playerSkin.getPlayerSkin() == null) {
                message(player, "Missing player skin; cannot create pogo attachment.");
                return;
            }
            state.originalRideModel = playerModel.getModel();
            var cosmetic = PogoPlayerData.appearanceOrDefault(commands.getComponent(rider, PogoPlayerData.getComponentType()));
            Model selectedProp;
            try {
                selectedProp = createPropSkin(cosmetic, model.getModel());
                if (selectedProp == null) {
                    message(player, "Missing pogo skin model.");
                    return;
                }
                state.mountedRideModel = createRideModel(state.originalRideModel, playerSkin.getPlayerSkin(), player.getUuid(), cosmetic);
            } catch (IllegalArgumentException ex) {
                message(player, "Cannot build pogo skin: " + ex.getMessage());
                return;
            }
            state.originalBox = bounding.getBoundingBox().clone();
            state.rideYaw = head.getRotation().yaw();
            state.desiredBodyRotation = new Rotation3f(0f, state.rideYaw, 0f);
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
            state.mountedAt = System.nanoTime();
            RECENT_MOUNTS.put(player.getUuid(), state.mountedAt);
            state.inputSession = trace.activate(player.getUuid(), state.controllerSlot);
            if (nativeStates != null) state.inputSession.shift = nativeStates.sprinting;
            marker.inputSession = state.inputSession;
            commands.addComponent(rider, type, state);
            commands.addComponent(pogo, type, marker);
            commands.putComponent(rider, ModelComponent.getComponentType(), new ModelComponent(state.mountedRideModel));
            if (!cosmetic.propModelId().equals(model.getModel().getModelAssetId())) {
                applyPropSkin(pogo, selectedProp, commands);
            }
            hideProp(marker, pogo, commands);
            lock(movement.getSettings());
            movement.update(player.getPacketHandler());
            message(player, "On the pogo! Space / left click to bounce, time the landing to go higher. WASD to lean, Ctrl to stop, Shift / right click to get off, F for the leaderboard.");
        }
    }

    /** Same visibility-stage filtering used by vanilla HideEntitySystems, but for all
     * viewers (including creative). The real prop remains available to ride logic only. */
    public static final class HideOccupiedPropSystem extends EntityTickingSystem<EntityStore> {
        private final ComponentType<EntityStore, PogoAttachmentTest> type;
        public HideOccupiedPropSystem(ComponentType<EntityStore, PogoAttachmentTest> type) { this.type = type; }
        @Nonnull @Override public Query<EntityStore> getQuery() {
            return EntityTrackerSystems.EntityViewer.getComponentType();
        }
        @Nonnull @Override public SystemGroup<EntityStore> getGroup() {
            return EntityTrackerSystems.FIND_VISIBLE_ENTITIES_GROUP;
        }
        @Nonnull @Override public Set<Dependency<EntityStore>> getDependencies() {
            return Set.of(new SystemDependency<>(Order.AFTER, EntityTrackerSystems.CollectVisible.class));
        }
        @Override public void tick(float dt, int index, @Nonnull ArchetypeChunk<EntityStore> chunk,
            @Nonnull Store<EntityStore> store, @Nonnull CommandBuffer<EntityStore> commands) {
            var viewer = chunk.getComponent(index, EntityTrackerSystems.EntityViewer.getComponentType());
            if (viewer == null) return;
            var iterator = viewer.visible.iterator();
            while (iterator.hasNext()) {
                Ref<EntityStore> ref = iterator.next();
                PogoAttachmentTest marker = commands.getComponent(ref, type);
                if (marker == null || marker.playerSide) continue;
                Ref<EntityStore> rider = marker.other;
                if (rider == null || !rider.isValid() || rider.getStore() != store) continue;
                PogoAttachmentTest state = commands.getComponent(rider, type);
                if (state != null && state.playerSide && ref.equals(state.other)) {
                    iterator.remove();
                    viewer.hiddenCount++;
                }
            }
        }
    }

    /** Manual, buffered and automatic jumps share the same collision and velocity path. */
    private static boolean applyTimedLaunch(PogoAttachmentTest state, PogoJumpTiming timing,
                                             double force, String reason, TransformComponent body,
                                             BoundingBox bounding, Velocity velocity,
                                             CommandBuffer<EntityStore> commands, Store<EntityStore> store) {
        Rotation3f launchRotation = state.desiredBodyRotation != null
            ? state.desiredBodyRotation : body.getRotation();
        Vector3d launchVelocity = jumpVelocity(force, launchRotation);
        if (launchBlocked(store.getExternalData().getWorld(), bounding.getBoundingBox(),
            body.getPosition(), launchVelocity, commands)) {
            timing.rejectLaunch();
            logReset(state, "blocked takeoff");
            return false;
        }
        velocity.addInstruction(launchVelocity, new VelocityConfig(), ChangeVelocityType.Set);
        state.lastPogoLaunchAt = System.nanoTime();
        System.out.println("[PogoJump] " + state.riderId + " " + reason
            + " launch=" + force + " velocity=" + launchVelocity
            + " next=" + timing.nextForce() + " window=" + timing.windowMillis() + "ms"
            + " buffer=" + timing.bufferMillis() + "ms");
        return true;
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
                else {
                    revealProp(state, self, commands);
                    trace.deactivate(state.riderId, state.inputSession);
                }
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
            // Capture the last airborne height/rotation before handling crash, crouch
            // or dismount. This never changes the movement state.
            state.scoreTracker.sampleHeight(store.getExternalData().getWorld(), body.getPosition());
            state.scoreTracker.sampleRotation(scoreRotation(state, body));
            if (frame != null) {
                if (frame.dismountPressed() && frame.capturedAt() - state.mountedAt >= DISMOUNT_GRACE_NANOS) {
                    detach(self, state, type, trace, commands);
                    commands.removeComponent(self, type);
                    commands.removeComponent(other, type);
                    return;
                }
                if (frame.usePressed()) PogoLeaderboardPage.open(player, self, store, type, state);
            }
            boolean launchedThisTick = false;
            boolean landedThisTick = false;
            if (timing != null && frame != null) {
                ItemStack held = InventoryComponent.getItemInHand(commands, self);
                boolean controllerHeld = isController(held);
                Velocity velocity = chunk.getComponent(index, Velocity.getComponentType());
                boolean canLaunch = controllerHeld && frame.grounded() && velocity != null;
                for (InputTrace.Event input : frame.events()) {
                    // Crouch transitions are queued before ground transitions from the
                    // same packet, so landing cannot accidentally consume a buffered jump.
                    if (input.crouchChange() != null) {
                        timing.crouchChanged(input.crouchChange());
                        if (input.crouchChange()) {
                            finishScore(self, state, commands, "crouch");
                            logReset(state, "crouch stop");
                        }
                        continue;
                    }
                    // Inspect the authoritative airborne tilt before any ground clamp or
                    // buffered/automatic bounce can turn an unsafe landing into a valid one.
                    if (input.type() == null && input.onGround() && timing.isAirborne()) {
                        Rotation3f landingRotation = state.desiredBodyRotation != null
                            ? state.desiredBodyRotation : body.getRotation();
                        if (PogoTiltControl.outsideGroundLimit(landingRotation.pitch(), landingRotation.roll())) {
                            finishScore(self, state, commands, "crash");
                            timing.rejectLaunch();
                            // Leave the actual placed pogo at the impact point, not at
                            // the previous airborne follow-system position.
                            pogo.setPosition(new Vector3d(body.getPosition()).add(0, -FOOT_OFFSET, 0));
                            pogo.setRotation(new Rotation3f(0f, landingRotation.yaw(), 0f));
                            state.wasdTiltActive = true;
                            detach(self, state, type, trace, commands);
                            commands.removeComponent(self, type);
                            commands.removeComponent(other, type);
                            message(player, "Crash landing! Stay within 45 degrees of upright when landing.");
                            return;
                        }
                    }
                    if (timing.expire(input.time())) {
                        finishScore(self, state, commands, "timing expired");
                        System.out.println("[PogoJump] timing expired; next=" + timing.nextForce());
                    }
                    if (input.space() && (launchedThisTick || timing.isAwaitingTakeoff()
                        || (state.lastPogoLaunchAt != 0L
                            && input.time() - state.lastPogoLaunchAt <= NATIVE_JUMP_ECHO_NANOS))) {
                        System.out.println("[PogoJump] ignored native jump echo");
                        continue;
                    }
                    // A tiny native hop can report jumping and departure in the same packet.
                    // Accept the press against the preceding ground state, never as a midair boost.
                    boolean eventCanLaunch = canLaunch || (input.space() && input.onGround()
                        && controllerHeld && velocity != null && !timing.isAirborne());
                    // Evaluate a missed deadline before a late press. Ground transitions
                    // to airborne must never cause an automatic midair launch.
                    boolean stillGrounded = input.type() != null || input.onGround();
                    double beforeTimeout = timing.nextForce();
                    double penalty = timing.timeoutBounce(input.time(),
                        eventCanLaunch && !launchedThisTick && stillGrounded);
                    if (penalty > 0) {
                        finishScore(self, state, commands, "missed timing");
                        launchedThisTick = applyTimedLaunch(state, timing, penalty, "missed timing",
                            body, bounding, velocity, commands, store);
                    } else if (timing.nextForce() != beforeTimeout) {
                        finishScore(self, state, commands, "bounce series ended");
                        logReset(state, "bounce series ended");
                    }
                    if (input.type() != null && (!controllerHeld || launchedThisTick || penalty > 0)) continue;
                    double before = timing.nextForce();
                    if (input.type() == null && input.onGround() && timing.isAirborne()) {
                        landedThisTick = true;
                        state.scoreTracker.land();
                    }
                    double launch = input.type() == null
                        ? timing.groundChanged(input.onGround(), input.time(), canLaunch && !launchedThisTick)
                        : timing.press(input.time(), eventCanLaunch && !launchedThisTick);
                    if (input.type() == null && !input.onGround() && timing.isAirborne()) {
                        state.scoreTracker.takeoff(scoreRotation(state, body));
                    }
                    if (launch > 0) {
                        launchedThisTick = applyTimedLaunch(state, timing, launch,
                            input.type() == null ? "buffered landing" : input.space() ? "Space" : input.type().toString(),
                            body, bounding, velocity, commands, store);
                        if (launchedThisTick) state.scoreTracker.launch(scoreRotation(state, body));
                        else finishScore(self, state, commands, "blocked takeoff");
                    } else if (timing.nextForce() < before) {
                        finishScore(self, state, commands, "early press");
                        logReset(state, "early press");
                    }
                }
                if (timing.expire(frame.capturedAt())) {
                    finishScore(self, state, commands, "timing expired");
                    System.out.println("[PogoJump] timing expired; next=" + timing.nextForce());
                }
                double beforeTimeout = timing.nextForce();
                double penalty = timing.timeoutBounce(frame.capturedAt(), canLaunch && !launchedThisTick);
                if (penalty > 0) {
                    finishScore(self, state, commands, "missed timing");
                    launchedThisTick = applyTimedLaunch(state, timing, penalty, "missed timing",
                        body, bounding, velocity, commands, store);
                } else if (timing.nextForce() != beforeTimeout) {
                    finishScore(self, state, commands, "bounce series ended");
                    logReset(state, "bounce series ended");
                }
            }
            boolean resting = timing != null && timing.isResting() && !launchedThisTick;
            if (resting) finishScore(self, state, commands, "rest");
            updateRideAnimation(state, timing, frame, self, launchedThisTick, landedThisTick, resting, commands);
            updateWasdTilt(state, frame, dt, self, body,
                chunk.getComponent(index, HeadRotation.getComponentType()), commands, launchedThisTick, resting);
            if (timing != null && timing.isAirborne()) {
                state.scoreTracker.sampleRotation(scoreRotation(state, body));
            }
            Rotation3f current = body.getRotation();
            Rotation3f desired = state.desiredBodyRotation;
            // While WASD owns rotation, follow its target. Otherwise follow the native
            // body, including camera-driven yaw, without sending rotation teleports.
            Rotation3f r = desired != null
                ? desired : new Rotation3f(current.pitch(), current.yaw(), current.roll());
            // The rendered pogo is now an attachment on the character. Keep only the
            // invisible logical anchor near its rider so detach restores it at that location.
            pogo.setPosition(new Vector3d(body.getPosition()).add(0, -FOOT_OFFSET, 0));
            pogo.setRotation(new Rotation3f(0f, r.yaw(), 0f));
        }
    }

    /** Toggle the no-position owner TransformUpdate experiment per rider. */
    public static final class RotationModeCommand extends AbstractPlayerCommand {
        private final ComponentType<EntityStore, PogoAttachmentTest> type;
        public RotationModeCommand(ComponentType<EntityStore, PogoAttachmentTest> type) {
            super("pogorotation", "Toggle rotation-only packet experiment while riding");
            this.type = type;
        }
        @Override protected void execute(@Nonnull CommandContext context, @Nonnull Store<EntityStore> store,
            @Nonnull Ref<EntityStore> ref, @Nonnull PlayerRef player, @Nonnull World world) {
            PogoAttachmentTest state = store.getComponent(ref, type);
            if (state == null || !state.playerSide) {
                message(player, "Mount a pogo first.");
                return;
            }
            state.rotationOnly = !state.rotationOnly;
            state.lastSentTilt = null;
            message(player, "Rotation mode: " + (state.rotationOnly ? "rotation-only TransformUpdate" : "acknowledged teleport"));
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
            boolean crouching;
            boolean jumping;
            boolean shift;
            boolean dismountPressed;
            boolean usePressed;
            long lastPressAt;
            boolean lastPressSpace;
            double localX;
            double localZ;
            long directionAt;
            boolean directionKnown;
            long directionStartedAt;
            // Exponential moving average of the Held sample interval, in nanos.
            double gapEma = 350_000_000.0;
            boolean directionConsumed;
            boolean directionGrounded;
            final ArrayList<TiltPulse> pulses = new ArrayList<>();
            long diagnosticStart;
            long diagnosticSamples;
            long diagnosticGapSum;
            long diagnosticMaxGap;
            long diagnosticTaps;
            String lastDirectionReport = "";
            final ArrayList<Event> events = new ArrayList<>();
            int pendingPresses;
        }

        // Crouch events take precedence; otherwise null type denotes a ground transition.
        record Event(InteractionType type, boolean onGround, long time, Boolean crouchChange, boolean space) {
            Event(InteractionType type, boolean onGround, long time) {
                this(type, onGround, time, null, false);
            }
            Event(InteractionType type, boolean onGround, long time, Boolean crouchChange) {
                this(type, onGround, time, crouchChange, false);
            }
        }

        /** Coalesce a native jump and an interaction report of the same press.
         * Do not throttle repeated presses from the same source. */
        private static void queuePress(Sample sample, InteractionType type, boolean onGround, long now, boolean space) {
            if (sample.pendingPresses >= 32) return;
            if (sample.lastPressAt != 0L && sample.lastPressSpace != space
                && now - sample.lastPressAt < 75_000_000L) {
                System.out.println("[PogoJump] ignored duplicate jump input");
                return;
            }
            sample.events.add(new Event(type, onGround, now, null, space));
            sample.pendingPresses++;
            sample.lastPressAt = now;
            sample.lastPressSpace = space;
            if (space) System.out.println("[PogoJump] Space edge; ground=" + onGround);
        }
        record TiltPulse(double x, double z, boolean grounded, float seconds) {}
        record Frame(List<Event> events, boolean groundKnown, boolean grounded,
                     long capturedAt, double localX, double localZ, List<TiltPulse> pulses,
                     boolean dismountPressed, boolean usePressed) {}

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
                // Allow roughly 1.6 sample intervals before treating the direction as stale.
                // Matches Del's adaptive 70–400 ms hold window.
                long holdWindow = (long) Math.max(70_000_000.0,
                    Math.min(400_000_000.0, expected.gapEma * 1.6));
                boolean freshDirection = expected.directionKnown
                    && now - expected.directionAt <= holdWindow;
                Frame frame = new Frame(List.copyOf(expected.events), expected.groundKnown,
                    expected.groundKnown && expected.onGround, now,
                    freshDirection ? expected.localX : 0.0, freshDirection ? expected.localZ : 0.0,
                    List.copyOf(expected.pulses), expected.dismountPressed, expected.usePressed);
                expected.dismountPressed = false;
                expected.usePressed = false;
                if (expected.groundKnown) {
                    if (freshDirection && PogoTiltControl.hasInput(expected.localX, expected.localZ))
                        expected.directionConsumed = true;
                    expected.pulses.clear();
                }
                if (expected.diagnosticStart != 0 && now - expected.diagnosticStart >= 2_000_000_000L) {
                    long count = expected.diagnosticSamples;
                    double avgMs = count == 0 ? 0 : expected.diagnosticGapSum / (double) count / 1e6;
                    System.out.printf(java.util.Locale.ROOT,
                        "[PogoTilt] %s input samples=%d avgGap=%.1fms maxGap=%.1fms savedTaps=%d holdWindow=%dms%n",
                        id, count, avgMs, expected.diagnosticMaxGap / 1e6, expected.diagnosticTaps,
                        holdWindow / 1_000_000L);
                    expected.diagnosticStart = now;
                    expected.diagnosticSamples = 0;
                    expected.diagnosticGapSum = 0;
                    expected.diagnosticMaxGap = 0;
                    expected.diagnosticTaps = 0;
                }
                expected.events.clear();
                expected.pendingPresses = 0;
                return frame;
            }
        }

        @Override public boolean test(@Nonnull PlayerRef player, @Nonnull Packet packet) {
            Sample sample = states.get(player.getUuid());
            if (sample == null) return false;
            synchronized (sample) {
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
                    MovementStates s = movement.movementStates;
                    if (s != null) {
                        String value = "ground=" + s.onGround + " jumping=" + s.jumping
                            + " falling=" + s.falling;
                        if (!sample.description.equals(value)) {
                            System.out.println("[PogoAttach] ClientMovement " + value);
                            sample.description = value;
                        }
                        long now = System.nanoTime();
                        if (s.sprinting && !sample.shift) sample.dismountPressed = true;
                        sample.shift = s.sprinting;
                        if (sample.crouching != s.crouching) {
                            sample.crouching = s.crouching;
                            sample.events.add(new Event(null, s.onGround, now, s.crouching));
                        }
                        boolean spaceEdge = s.jumping && !sample.jumping;
                        boolean nativeDeparture = spaceEdge && sample.groundKnown
                            && sample.onGround && !s.onGround;
                        // Preserve the last grounded instant if the small native jump
                        // already caused departure in this movement packet.
                        if (nativeDeparture) queuePress(sample, InteractionType.Primary, true, now, true);
                        if (!sample.groundKnown || sample.onGround != s.onGround) {
                            sample.events.add(new Event(null, s.onGround, now));
                        }
                        sample.groundKnown = true;
                        sample.onGround = s.onGround;
                        if (spaceEdge && !nativeDeparture) {
                            queuePress(sample, InteractionType.Primary, s.onGround, now, true);
                        }
                        sample.jumping = s.jumping;
                    }
                } else if (packet instanceof SyncInteractionChains chains && chains.updates != null) {
                    for (var update : chains.updates) {
                        if (update == null) continue;
                        if (update.interactionType == InteractionType.Held) {
                            if (update.itemInHandId != null && !INPUT_ITEM.equals(update.itemInHandId)) continue;
                            if (update.interactionData != null) {
                                for (var data : update.interactionData) {
                                    // Only the MovementCondition operation carries valid direction.
                                    // Later Simple/branch operations default to None.
                                    if (data == null || data.operationCounter != 0
                                        || data.movementDirection == null) continue;
                                    var direction = data.movementDirection;
                                    double x = switch (direction) {
                                        case Left, ForwardLeft, BackLeft -> -1.0;
                                        case Right, ForwardRight, BackRight -> 1.0;
                                        default -> 0.0;
                                    };
                                    double z = switch (direction) {
                                        case Forward, ForwardLeft, ForwardRight -> -1.0;
                                        case Back, BackLeft, BackRight -> 1.0;
                                        default -> 0.0;
                                    };
                                    long now = System.nanoTime();
                                    if (sample.diagnosticStart == 0) sample.diagnosticStart = now;
                                    if (sample.directionKnown) {
                                        long gap = Math.max(0, now - sample.directionAt);
                                        sample.diagnosticSamples++;
                                        sample.diagnosticGapSum += gap;
                                        sample.diagnosticMaxGap = Math.max(sample.diagnosticMaxGap, gap);
                                        sample.gapEma = sample.gapEma * 0.8
                                            + Math.min(gap, 1_000_000_000L) * 0.2;
                                    }
                                    if (!sample.directionKnown || x != sample.localX || z != sample.localZ) {
                                        if (sample.directionKnown && !sample.directionConsumed
                                            && PogoTiltControl.hasInput(sample.localX, sample.localZ)
                                            && sample.pulses.size() < 32) {
                                            // Preserve a quick tap even when network batching gives
                                            // press and release effectively identical timestamps.
                                            float duration = (float) Math.max(1.0 / 60.0,
                                                Math.min(0.1, (now - sample.directionStartedAt) / 1e9));
                                            sample.pulses.add(new TiltPulse(sample.localX, sample.localZ,
                                                sample.directionGrounded, duration));
                                            sample.diagnosticTaps++;
                                            System.out.printf(java.util.Locale.ROOT,
                                                "[PogoTilt] %s preserved short input %s (%.1fms)%n",
                                                player.getUuid(), sample.lastDirectionReport, duration * 1000);
                                        }
                                        sample.directionStartedAt = now;
                                        sample.directionConsumed = false;
                                        sample.directionGrounded = sample.onGround;
                                        sample.localX = x;
                                        sample.localZ = z;
                                    }
                                    sample.directionAt = now;
                                    sample.directionKnown = true;
                                    String report = direction.name();
                                    if (!report.equals(sample.lastDirectionReport)) {
                                        sample.lastDirectionReport = report;
                                        System.out.println("[PogoTilt] " + player.getUuid()
                                            + " direction=" + report);
                                    }
                                }
                            }
                            continue;
                        }
                        if (!update.initial) continue;
                        if (update.itemInHandId != null && !INPUT_ITEM.equals(update.itemInHandId)) continue;
                        if (update.interactionType == InteractionType.Secondary) {
                            sample.dismountPressed = true;
                            continue;
                        }
                        if (update.interactionType == InteractionType.Use) {
                            sample.usePressed = true;
                            continue;
                        }
                        System.out.println("[PogoAttach] Interaction " + update.interactionType);
                        if (update.interactionType == InteractionType.Primary
                            || update.interactionType == InteractionType.Ability1) {
                            queuePress(sample, update.interactionType,
                                sample.onGround, System.nanoTime(), false);
                        }
                    }
                }
            }
            return false;
        }
    }
}
