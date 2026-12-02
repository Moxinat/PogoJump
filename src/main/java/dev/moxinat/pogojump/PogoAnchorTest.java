package dev.moxinat.pogojump;

import com.hypixel.hytale.component.*;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.EntityEventSystem;
import com.hypixel.hytale.component.system.tick.EntityTickingSystem;
import com.hypixel.hytale.math.vector.Rotation3f;
import com.hypixel.hytale.protocol.InteractionType;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.event.events.ecs.UseEntityEvent;
import com.hypixel.hytale.server.core.modules.entity.component.ModelComponent;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.modules.entity.hitboxcollision.HitboxCollision;
import com.hypixel.hytale.server.core.modules.entity.hitboxcollision.HitboxCollisionConfig;
import com.hypixel.hytale.server.core.modules.entity.teleport.Teleport;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.joml.Vector3d;
import javax.annotation.Nonnull;

/** Experimental collision anchoring only. No NPCMountComponent or movement packet changes. */
public final class PogoAnchorTest implements Component<EntityStore> {
    Ref<EntityStore> rider;
    float elapsed;
    @Nonnull @Override public PogoAnchorTest clone() { return new PogoAnchorTest(); }

    public static final class UseSystem extends EntityEventSystem<EntityStore, UseEntityEvent.Pre> {
        private final ComponentType<EntityStore, PogoAnchorTest> type;
        public UseSystem(ComponentType<EntityStore, PogoAnchorTest> type) {
            super(UseEntityEvent.Pre.class);
            this.type = type;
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
            if (player == null) return;
            event.setCancelled(true);
            if (commands.getComponent(pogo, type) != null) {
                commands.removeComponent(pogo, type);
                TransformComponent t = commands.getComponent(pogo, TransformComponent.getComponentType());
                if (t != null) t.getRotation().set(0, 0, 0);
                player.sendMessage(Message.raw("[AnchorTest] Stopped."));
                return;
            }
            var map = HitboxCollisionConfig.getAssetMap();
            var config = map.getAsset(map.getIndex("PogoAnchorCollision"));
            TransformComponent t = commands.getComponent(pogo, TransformComponent.getComponentType());
            if (config == null || t == null) {
                player.sendMessage(Message.raw("[AnchorTest] Missing collision config or transform."));
                return;
            }
            HitboxCollision collision = commands.getComponent(pogo, HitboxCollision.getComponentType());
            if (collision == null) {
                commands.addComponent(pogo, HitboxCollision.getComponentType(), new HitboxCollision(config));
            } else {
                collision.setHitboxCollisionConfig(config);
            }
            PogoAnchorTest test = new PogoAnchorTest();
            test.rider = rider;
            commands.addComponent(pogo, type, test);
            t.getRotation().set(0, 0, 0);
            Vector3d top = new Vector3d(t.getPosition()).add(0, 1.05, 0);
            commands.addComponent(rider, Teleport.getComponentType(),
                Teleport.createForPlayer(top, new Rotation3f()));
            player.sendMessage(Message.raw("[AnchorTest] Step onto collision anchor; rotation begins in 2 seconds. Do not move."));
        }
    }

    public static final class RotationSystem extends EntityTickingSystem<EntityStore> {
        private final ComponentType<EntityStore, PogoAnchorTest> type;
        public RotationSystem(ComponentType<EntityStore, PogoAnchorTest> type) { this.type = type; }
        @Nonnull @Override public Query<EntityStore> getQuery() {
            return Query.and(type, TransformComponent.getComponentType());
        }
        @Override public void tick(float dt, int index, @Nonnull ArchetypeChunk<EntityStore> chunk,
            @Nonnull Store<EntityStore> store, @Nonnull CommandBuffer<EntityStore> commands) {
            PogoAnchorTest test = chunk.getComponent(index, type);
            TransformComponent transform = chunk.getComponent(index, TransformComponent.getComponentType());
            if (test == null || transform == null) return;
            if (test.rider == null || !test.rider.isValid() || test.rider.getStore() != store) {
                transform.getRotation().set(0, 0, 0);
                commands.removeComponent(chunk.getReferenceTo(index), type);
                return;
            }
            test.elapsed += dt;
            // Separate axes: yaw first, then pitch and roll. No player transform overrides.
            float t = test.elapsed - 2f;
            if (t < 0) return;
            float angle = (float) (Math.PI * 2 * (t % 8f) / 8f);
            if (t < 8f) transform.getRotation().set(0, angle, 0);
            else if (t < 16f) transform.getRotation().set(angle, 0, 0);
            else if (t < 24f) transform.getRotation().set(0, 0, angle);
            else {
                transform.getRotation().set(0, 0, 0);
                commands.removeComponent(chunk.getReferenceTo(index), type);
                PlayerRef player = commands.getComponent(test.rider, PlayerRef.getComponentType());
                if (player != null) player.sendMessage(Message.raw("[AnchorTest] Finished all three axes."));
            }
        }
    }
}
