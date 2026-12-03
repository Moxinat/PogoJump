package dev.moxinat.pogojump;

import com.hypixel.hytale.component.*;
import com.hypixel.hytale.component.dependency.*;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.HolderSystem;
import com.hypixel.hytale.protocol.GameMode;
import com.hypixel.hytale.protocol.InteractionType;
import com.hypixel.hytale.server.core.modules.interaction.Interactions;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.modules.entity.component.*;
import com.hypixel.hytale.server.core.modules.entity.damage.*;
import com.hypixel.hytale.server.core.modules.entity.item.ItemComponent;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.joml.Vector3d;
import javax.annotation.Nonnull;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Del's placed-pogo recovery mechanics, including props loaded from disk. */
final class PogoBreakSystems {
    private static boolean isPogoProp(ModelComponent model) {
        return model != null && model.getModel() != null
            && PogoSkinRegistry.isPogoModel(model.getModel().getModelAssetId());
    }

    /** Restore idle pogo interaction state on spawn or disk/chunk load.
     * Identify by the saved model reference: the rendered ModelComponent is
     * reconstructed by vanilla later in the holder lifecycle. */
    static final class EnsurePogoInteractions extends HolderSystem<EntityStore> {
        private final ComponentType<EntityStore, PogoAttachmentTest> markerType;

        EnsurePogoInteractions(ComponentType<EntityStore, PogoAttachmentTest> markerType) {
            this.markerType = markerType;
        }

        @Nonnull @Override public Query<EntityStore> getQuery() {
            return Query.and(PropComponent.getComponentType(), PersistentModel.getComponentType(),
                Query.not(markerType));
        }
        @Nonnull @Override public Set<Dependency<EntityStore>> getDependencies() {
            return RootDependency.firstSet();
        }
        @Override public void onEntityAdd(@Nonnull Holder<EntityStore> holder, @Nonnull AddReason reason,
            @Nonnull Store<EntityStore> store) {
            PersistentModel saved = holder.getComponent(PersistentModel.getComponentType());
            if (saved == null || saved.getModelReference() == null
                || !PogoSkinRegistry.isPogoModel(saved.getModelReference().getModelAssetId())) return;

            // Interactable and Intangible are persisted, unlike the ride marker.
            // A pogo saved while occupied must reload as an ordinary idle prop.
            holder.ensureComponent(Interactable.getComponentType());
            holder.ensureComponent(RespondToHit.getComponentType());
            holder.tryRemoveComponent(Intangible.getComponentType());

            Interactions interactions = holder.getComponent(Interactions.getComponentType());
            if (interactions == null) {
                interactions = new Interactions();
                holder.addComponent(Interactions.getComponentType(), interactions);
            }
            interactions.setInteractionHint("server.interactionHints.mount");
            interactions.setInteractionId(InteractionType.Use, "PogoJump_UseEntity");
        }
        @Override public void onEntityRemoved(@Nonnull Holder<EntityStore> holder, @Nonnull RemoveReason reason,
            @Nonnull Store<EntityStore> store) {}
    }

    static final class OnPogoHit extends DamageEventSystem {
        private final ComponentType<EntityStore, PogoAttachmentTest> markerType;
        private final ConcurrentHashMap<Ref<EntityStore>, long[]> hits = new ConcurrentHashMap<>();
        OnPogoHit(ComponentType<EntityStore, PogoAttachmentTest> markerType) { this.markerType = markerType; }
        @Nonnull @Override public Query<EntityStore> getQuery() {
            return Archetype.of(PropComponent.getComponentType(), ModelComponent.getComponentType(),
                TransformComponent.getComponentType());
        }
        @Nonnull @Override public Set<Dependency<EntityStore>> getDependencies() {
            DamageModule module = DamageModule.get();
            return Set.of(new SystemGroupDependency<>(Order.AFTER, module.getGatherDamageGroup()),
                new SystemGroupDependency<>(Order.AFTER, module.getFilterDamageGroup()),
                new SystemGroupDependency<>(Order.BEFORE, module.getInspectDamageGroup()));
        }
        @Override public void handle(int index, @Nonnull ArchetypeChunk<EntityStore> chunk,
            @Nonnull Store<EntityStore> store, @Nonnull CommandBuffer<EntityStore> commands,
            @Nonnull Damage damage) {
            if (!isPogoProp(chunk.getComponent(index, ModelComponent.getComponentType()))) return;
            Ref<EntityStore> pogo = chunk.getReferenceTo(index);
            if (commands.getComponent(pogo, markerType) != null || damage.getAmount() <= 0) return;
            long now = System.nanoTime();
            hits.entrySet().removeIf(e -> !e.getKey().isValid() || now - e.getValue()[1] > 5_000_000_000L);
            long[] count = hits.computeIfAbsent(pogo, key -> new long[]{0L, now});
            if (++count[0] < 2) { count[1] = now; return; }
            hits.remove(pogo);
            boolean drop = true;
            if (damage.getSource() instanceof Damage.EntitySource source && source.getRef() != null
                && source.getRef().isValid() && source.getRef().getStore() == store) {
                Player attacker = commands.getComponent(source.getRef(), Player.getComponentType());
                if (attacker != null && attacker.getGameMode() == GameMode.Creative) drop = false;
            }
            TransformComponent transform = chunk.getComponent(index, TransformComponent.getComponentType());
            if (transform == null) return;
            if (drop) {
                Holder<EntityStore> item = ItemComponent.generateItemDrop(commands, new ItemStack("PogoStick", 1),
                    new Vector3d(transform.getPosition()).add(0, 0.5, 0), transform.getRotation(), 0f, 1f, 0f);
                if (item == null) return;
                commands.addEntity(item, AddReason.SPAWN);
            }
            commands.removeEntity(pogo, RemoveReason.REMOVE);
        }
    }
}
