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
import com.hypixel.hytale.server.core.asset.type.model.config.ModelAttachment;
import com.hypixel.hytale.server.core.modules.entity.component.Interactable;
import com.hypixel.hytale.server.core.modules.entity.component.Intangible;
import com.hypixel.hytale.protocol.InteractionType;
import com.hypixel.hytale.protocol.InteractionState;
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
import org.joml.Quaterniond;
import javax.annotation.Nonnull;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.ArrayList;
import java.util.List;

/** The placed prop is a hidden logical ride anchor; the ridden pogo is a native player model attachment. */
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
    private Model originalRideModel;
    private Model mountedRideModel;
    private boolean removedInteractable;
    private boolean addedIntangible;
    private static final String ATTACHMENT_MODEL = "Items/PogoJump/PogoStick_Attachment.blockymodel";
    private static final String ATTACHMENT_TEXTURE = "Items/PogoJump/PogoStickTexture_v2.png";
    private com.hypixel.hytale.protocol.Model originalClientModel;
    private boolean modelSent;
    // Authoritative requested body tilt, independent of client movement feedback.
    private Rotation3f desiredBodyRotation;
    private boolean mouseTiltActive;
    private float rideYaw;
    private boolean rotationOnly;
    private Rotation3f lastSentTilt;
    private long mouseDiagnosticAt;
    private int mouseBusyTicks;
    private int mouseSentTicks;
    private Quaterniond mouseOrientation;
    private static final double MOUSE_ROTATION_SPEED = Math.toRadians(360.0);
    private static final double MOUSE_DEAD_ZONE_DEGREES = 1.5;
    private static final double MOUSE_FULL_SPEED_DEGREES = 18.0;

    static void setDesiredBodyRotation(ComponentAccessor<EntityStore> access,
                                       Ref<EntityStore> rider,
                                       ComponentType<EntityStore, PogoAttachmentTest> type,
                                       Rotation3f body) {
        PogoAttachmentTest state = access.getComponent(rider, type);
        if (state == null || !state.playerSide) return;
        // External debug rotation invalidates the accumulated mouse orientation.
        state.mouseOrientation = null;
        // A neutral tilt releases yaw back to the normal player controller.
        state.desiredBodyRotation = body.pitch() == 0f && body.roll() == 0f
            ? null : new Rotation3f(body.pitch(), body.yaw(), body.roll());
    }

    /** Hytale's native Rotation3f is Y-X-Z (vector rotations Z, X, Y).
     * Clamp the actual pogo axis, not the Euler-angle magnitude. */
    private static Vector3d jumpVelocity(double force, Rotation3f rotation) {
        Quaterniond q = new Quaterniond().rotationYXZ(rotation.yaw(), rotation.pitch(), rotation.roll());
        clampGroundTilt(q, rotation.yaw());
        return q.transform(new Vector3d(0, force, 0));
    }

    private static void clampGroundTilt(Quaterniond q, float cameraYaw) {
        Vector3d up = q.transform(new Vector3d(0, 1, 0));
        double tilt = Math.acos(Math.max(-1.0, Math.min(1.0, up.y)));
        double excess = tilt - PogoTiltControl.GROUND_LIMIT;
        if (excess <= 0) return;
        Vector3d axis = up.cross(new Vector3d(0, 1, 0));
        if (axis.lengthSquared() < 1e-12) axis.set(1, 0, 0).rotateY(cameraYaw);
        axis.normalize();
        q.premul(new Quaterniond().rotationAxis(excess, axis.x, axis.y, axis.z)).normalize();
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

    /** Relative look deflection acts as an analog rotation-rate control while RMB is held.
     * Keep the native camera free, and leave the last requested tilt unchanged on release.
     * Pitch/roll can wrap freely in the air; the original ground limit still applies. */
    private static double mouseAxis(double angle) {
        double degrees = Math.toDegrees(angle);
        double magnitude = Math.abs(degrees);
        return Math.copySign(Math.min(1.0, Math.max(0.0,
            (magnitude - MOUSE_DEAD_ZONE_DEGREES) / (MOUSE_FULL_SPEED_DEGREES - MOUSE_DEAD_ZONE_DEGREES))), degrees);
    }

    private static double wrapAngle(double angle) {
        return Math.atan2(Math.sin(angle), Math.cos(angle));
    }

    private static void updateMouseTarget(PogoAttachmentTest state, InputTrace.Frame frame, float dt,
                                          TransformComponent body) {
        if (frame == null || !frame.groundKnown()) return;
        // Hytale yaw increases toward the left (lookAt uses atan2(-x,-z)).
        // Pitch increases toward the sky. Screen right/up are therefore -yaw/+pitch.
        boolean steering = frame.mouseHeld() && frame.lookFresh();
        double right = steering ? -mouseAxis(wrapAngle(frame.lookYaw() - frame.anchorYaw())) : 0.0;
        double forward = steering ? mouseAxis(frame.lookPitch() - frame.anchorPitch()) : 0.0;
        double strength = Math.hypot(right, forward);
        boolean moving = strength > 1e-5;
        if (!moving && !state.mouseTiltActive) return;
        if (state.mouseOrientation == null) {
            Rotation3f previous = state.desiredBodyRotation != null
                ? state.desiredBodyRotation : body.getRotation();
            state.mouseOrientation = new Quaterniond().rotationYXZ(
                state.mouseTiltActive ? previous.yaw() : frame.anchorYaw(),
                previous.pitch(), previous.roll());
        }
        if (moving) {
            state.mouseTiltActive = true;
            // World-space axis in the camera basis captured at RMB down:
            // negative X leans toward screen forward; negative Z leans toward screen right.
            // Pre-multiplication keeps steering camera-relative even when already upside down.
            Vector3d axis = new Vector3d(-forward / strength, 0, -right / strength)
                .rotateY(frame.anchorYaw());
            double angle = MOUSE_ROTATION_SPEED * Math.min(1.0, strength)
                * Math.max(0.0, Math.min(dt, 0.1));
            state.mouseOrientation.premul(new Quaterniond().rotationAxis(angle, axis.x, axis.y, axis.z))
                .normalize();
        }
        if (frame.grounded()) clampGroundTilt(state.mouseOrientation, frame.anchorYaw());
        Vector3d euler = state.mouseOrientation.getEulerAnglesYXZ(new Vector3d());
        state.desiredBodyRotation = new Rotation3f((float)euler.x, (float)euler.y, (float)euler.z);
    }

    private static void syncMouseTilt(PogoAttachmentTest state, InputTrace.Frame frame,
                                      Ref<EntityStore> rider, TransformComponent body, HeadRotation head,
                                      CommandBuffer<EntityStore> commands, boolean launchedThisTick) {
        if (frame == null || head == null || !state.mouseTiltActive || state.desiredBodyRotation == null) return;
        Rotation3f target = state.desiredBodyRotation;
        boolean busy = launchedThisTick || teleportPending(rider, commands);
        if (busy) state.mouseBusyTicks++;
        long now = frame.capturedAt();
        if (frame.mouseHeld() && now - state.mouseDiagnosticAt >= 1_000_000_000L) {
            System.out.printf(java.util.Locale.ROOT,
                "[PogoMouse] lookPitch=%.1f lookYaw=%.1f targetPitch=%.1f targetRoll=%.1f busyTicks=%d sent=%d%n",
                Math.toDegrees(frame.lookPitch() - frame.anchorPitch()),
                Math.toDegrees(wrapAngle(frame.lookYaw() - frame.anchorYaw())),
                Math.toDegrees(target.pitch()), Math.toDegrees(target.roll()),
                state.mouseBusyTicks, state.mouseSentTicks);
            state.mouseDiagnosticAt = now;
            state.mouseBusyTicks = 0;
            state.mouseSentTicks = 0;
        }
        if (busy) return;
        Rotation3f sent = state.lastSentTilt;
        if (sent != null && !PogoTiltControl.differs(sent.pitch(), sent.yaw(), sent.roll(),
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
            // The packet filter sees the latest look before the world-thread input
            // queue updates HeadRotation. Reusing the older ECS look can pull the
            // camera backwards, especially while a teleport acknowledgement is pending.
            Rotation3f view = frame.lookKnown()
                ? new Rotation3f(frame.lookPitch(), frame.lookYaw(), frame.lookRoll())
                : new Rotation3f(h.pitch(), h.yaw(), h.roll());
            Teleport tilt = Teleport.createExact(new Vector3d(body.getPosition()), target, view);
            tilt.withoutVelocityReset();
            commands.addComponent(rider, Teleport.getComponentType(), tilt);
        }
        state.lastSentTilt = new Rotation3f(target.pitch(), target.yaw(), target.roll());
        state.mouseSentTicks++;
    }

    /** Preserve every original model property, add one attachment and extend the model's hitbox.
     * Never mutate the shared asset or its cached protocol packet. The native tracker replicates
     * the new ModelComponent to other viewers, including players who arrive later. */
    private static Model createRideModel(Model original, PlayerSkin skin, UUID playerId) {
        Box box = original.getBoundingBox().clone();
        box.getMin().y -= FOOT_OFFSET;
        return PogoRideSkin.build(original, skin, playerId, box,
            new ModelAttachment(ATTACHMENT_MODEL, ATTACHMENT_TEXTURE, null, null, 1.0));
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
            restoreRideModel(state, rider, access);
            restoreBox(state, rider, access);
            restoreClientHitbox(state, rider, access, player);
            restore(state, access.getComponent(rider, MovementManager.getComponentType()), player);
            // Restore an upright body without changing the camera or velocity.
            if (state.mouseTiltActive && !teleportPending(rider, access)) {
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
            try {
                state.mountedRideModel = createRideModel(state.originalRideModel, playerSkin.getPlayerSkin(), player.getUuid());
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
            state.inputSession = trace.activate(player.getUuid(), state.controllerSlot);
            marker.inputSession = state.inputSession;
            commands.addComponent(rider, type, state);
            commands.addComponent(pogo, type, marker);
            commands.putComponent(rider, ModelComponent.getComponentType(), new ModelComponent(state.mountedRideModel));
            hideProp(marker, pogo, commands);
            lock(movement.getSettings());
            movement.update(player.getPacketHandler());
            message(player, "Attached. Left click or Ability1 to jump; /pogodetach to leave.");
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
            updateMouseTarget(state, frame, dt, body);
            boolean launchedThisTick = false;
            if (timing != null && frame != null) {
                ItemStack held = InventoryComponent.getItemInHand(commands, self);
                boolean controllerHeld = isController(held);
                Velocity velocity = chunk.getComponent(index, Velocity.getComponentType());
                boolean canLaunch = controllerHeld && frame.grounded() && velocity != null;
                for (InputTrace.Event input : frame.events()) {
                    if (timing.expire(input.time())) logReset(state, "timing or takeoff timeout");
                    // Evaluate a missed deadline before a late press. Ground transitions
                    // to airborne must never cause an automatic midair launch.
                    boolean stillGrounded = input.type() != null || input.onGround();
                    double beforeTimeout = timing.nextForce();
                    double penalty = timing.timeoutBounce(input.time(),
                        canLaunch && !launchedThisTick && stillGrounded);
                    if (penalty > 0) {
                        launchedThisTick = applyTimedLaunch(state, timing, penalty, "missed timing",
                            body, bounding, velocity, commands, store);
                    } else if (timing.nextForce() != beforeTimeout) {
                        logReset(state, "bounce series ended");
                    }
                    if (input.type() != null && (!controllerHeld || launchedThisTick || penalty > 0)) continue;
                    double before = timing.nextForce();
                    double launch = input.type() == null
                        ? timing.groundChanged(input.onGround(), input.time(), canLaunch && !launchedThisTick)
                        : timing.press(input.time(), canLaunch && !launchedThisTick);
                    if (launch > 0) {
                        launchedThisTick = applyTimedLaunch(state, timing, launch,
                            input.type() == null ? "buffered landing" : input.type().toString(),
                            body, bounding, velocity, commands, store);
                    } else if (timing.nextForce() < before) {
                        logReset(state, "early press");
                    }
                }
                if (timing.expire(frame.capturedAt())) logReset(state, "timing or takeoff timeout");
                double beforeTimeout = timing.nextForce();
                double penalty = timing.timeoutBounce(frame.capturedAt(), canLaunch && !launchedThisTick);
                if (penalty > 0) {
                    launchedThisTick = applyTimedLaunch(state, timing, penalty, "missed timing",
                        body, bounding, velocity, commands, store);
                } else if (timing.nextForce() != beforeTimeout) {
                    logReset(state, "bounce series ended");
                }
            }
            syncMouseTilt(state, frame, self, body,
                chunk.getComponent(index, HeadRotation.getComponentType()), commands, launchedThisTick);
            Rotation3f current = body.getRotation();
            Rotation3f desired = state.desiredBodyRotation;
            // While mouse tilt owns rotation, follow its target. Otherwise follow the native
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
            boolean lookKnown;
            float lookPitch;
            float lookYaw;
            float lookRoll;
            long movementAt;
            boolean mouseHeld;
            int mouseChain;
            boolean anchorKnown;
            float anchorPitch;
            float anchorYaw;
            long lookSamples;
            long lookGapSum;
            long lookMaxGap;
            long lastLookAt;
            long lookDiagnosticAt;
            final ArrayList<Event> events = new ArrayList<>();
            int pendingPresses;
        }

        // Null type denotes a ground-state transition; otherwise this is a fresh press.
        record Event(InteractionType type, boolean onGround, long time) {}
        record Frame(List<Event> events, boolean groundKnown, boolean grounded,
                     long capturedAt, boolean mouseHeld, boolean lookFresh, boolean lookKnown,
                     float lookPitch, float lookYaw, float lookRoll, float anchorPitch, float anchorYaw) {}

        Sample activate(UUID id, byte slot) {
            Sample sample = new Sample(slot);
            states.put(id, sample);
            System.out.println("[PogoMouse] Input session activated for " + id);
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
                boolean freshLook = expected.lookKnown && expected.anchorKnown
                    && now - expected.movementAt <= 500_000_000L;
                Frame frame = new Frame(List.copyOf(expected.events), expected.groundKnown,
                    expected.groundKnown && expected.onGround, now, expected.mouseHeld,
                    freshLook, expected.lookKnown, expected.lookPitch, expected.lookYaw, expected.lookRoll,
                    expected.anchorPitch, expected.anchorYaw);
                if (expected.mouseHeld && now - expected.lookDiagnosticAt >= 1_000_000_000L) {
                    double avgMs = expected.lookSamples == 0 ? 0
                        : expected.lookGapSum / (double) expected.lookSamples / 1e6;
                    System.out.printf(java.util.Locale.ROOT,
                        "[PogoMouse] %s lookSamples=%d avgGap=%.1fms maxGap=%.1fms fresh=%s%n",
                        id, expected.lookSamples, avgMs, expected.lookMaxGap / 1e6, freshLook);
                    expected.lookDiagnosticAt = now;
                    expected.lookSamples = 0;
                    expected.lookGapSum = 0;
                    expected.lookMaxGap = 0;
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
                    long now = System.nanoTime();
                    sample.movementAt = now;
                    Direction look = movement.lookOrientation;
                    if (look != null && Float.isFinite(look.pitch) && Float.isFinite(look.yaw)) {
                        if (sample.mouseHeld && sample.lastLookAt != 0) {
                            long gap = Math.max(0, now - sample.lastLookAt);
                            sample.lookSamples++;
                            sample.lookGapSum += gap;
                            sample.lookMaxGap = Math.max(sample.lookMaxGap, gap);
                        }
                        sample.lastLookAt = now;
                        sample.lookKnown = true;
                        sample.lookPitch = look.pitch;
                        sample.lookYaw = look.yaw;
                        sample.lookRoll = Float.isFinite(look.roll) ? look.roll : 0f;
                        if (sample.mouseHeld && !sample.anchorKnown) {
                            sample.anchorKnown = true;
                            sample.anchorPitch = look.pitch;
                            sample.anchorYaw = look.yaw;
                        }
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
                        if (update.interactionType == InteractionType.Secondary) {
                            if (update.itemInHandId != null && !INPUT_ITEM.equals(update.itemInHandId)) continue;
                            if (update.initial) {
                                sample.mouseHeld = true;
                                sample.mouseChain = update.chainId;
                                sample.anchorKnown = sample.lookKnown;
                                sample.anchorPitch = sample.lookPitch;
                                sample.anchorYaw = sample.lookYaw;
                                sample.lastLookAt = 0;
                                sample.lookSamples = 0;
                                sample.lookGapSum = 0;
                                sample.lookMaxGap = 0;
                                sample.lookDiagnosticAt = System.nanoTime();
                                System.out.println("[PogoMouse] RMB down chain=" + update.chainId);
                            }
                            if (!sample.mouseHeld || sample.mouseChain != update.chainId) continue;
                            boolean released = !update.initial && update.state != InteractionState.NotFinished;
                            if (update.interactionData != null) {
                                for (var data : update.interactionData) {
                                    if (data == null || data.operationCounter != 0) continue;
                                    if (data.chargeValue != -1.0f || data.state == InteractionState.Failed
                                        || data.state == InteractionState.ItemChanged || data.state == InteractionState.Skip) {
                                        released = true;
                                    }
                                }
                            }
                            if (released) {
                                sample.mouseHeld = false;
                                System.out.println("[PogoMouse] RMB up chain=" + update.chainId);
                            }
                            continue;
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
