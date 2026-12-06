package dev.moxinatdel.pogojump;

import com.hypixel.hytale.component.AddReason;
import com.hypixel.hytale.component.Archetype;
import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.component.Holder;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.RemoveReason;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.dependency.Dependency;
import com.hypixel.hytale.component.dependency.Order;
import com.hypixel.hytale.component.dependency.RootDependency;
import com.hypixel.hytale.component.dependency.SystemGroupDependency;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.HolderSystem;
import com.hypixel.hytale.protocol.GameMode;
import com.hypixel.hytale.protocol.SoundCategory;
import com.hypixel.hytale.server.core.asset.type.soundevent.config.SoundEvent;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.modules.entity.component.Intangible;
import com.hypixel.hytale.server.core.modules.entity.component.Interactable;
import com.hypixel.hytale.server.core.modules.entity.component.ModelComponent;
import com.hypixel.hytale.server.core.modules.entity.component.PropComponent;
import com.hypixel.hytale.server.core.modules.entity.component.RespondToHit;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.modules.entity.damage.Damage;
import com.hypixel.hytale.server.core.modules.entity.damage.DamageEventSystem;
import com.hypixel.hytale.server.core.modules.entity.damage.DamageModule;
import com.hypixel.hytale.server.core.modules.entity.hitboxcollision.HitboxCollision;
import com.hypixel.hytale.server.core.modules.entity.hitboxcollision.HitboxCollisionConfig;
import com.hypixel.hytale.server.core.modules.entity.item.ItemComponent;
import com.hypixel.hytale.server.core.asset.type.model.config.ModelAttachment;
import com.hypixel.hytale.server.core.universe.world.ParticleUtil;
import com.hypixel.hytale.server.core.universe.world.SoundUtil;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.joml.Vector3d;

import javax.annotation.Nonnull;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Placed pogos can be broken by hitting them, like vanilla minecarts:
 * HITS_TO_BREAK hits (0.3.43: 4) within HIT_RESET_NANOS removes the pogo and drops a PogoStick item
 * (no drop in creative, where placing never used the item up).
 *
 * 0.3.3:
 *  - Pogos are spawned like vanilla minecarts (no PropComponent: props seem to be skipped as
 *    attack targets). Older pogos lose PropComponent when they load.
 *  - Hard hitbox collision, so you can't walk through a placed pogo (removed while ridden).
 *  - A hit counts from either the damage event or a left click routed through the pogo's
 *    own Primary interaction, whichever arrives; one swing never counts twice.
 *  - Block-style feedback: hit particles + sound on every hit, break particles + sound on break.
 */
final class PogoBreakSystems {
    static final int HITS_TO_BREAK = 4;   // 0.3.43: crack 1, 2, 3, then break
    static final long HIT_RESET_NANOS = 5_000_000_000L;
    /** One swing can arrive both as damage and as a Primary interaction: count it once. */
    static final long SAME_SWING_NANOS = 250_000_000L;

    // ---- Effects (vanilla IDs; swap for your own particle systems / sound events) ----------
    static final String HIT_PARTICLES = "Block_Hit_Metal";      // 0.3.44: same as the iron pipe (Metal set)
    static final String BREAK_PARTICLES = "Block_Break_Metal";
    static final String HIT_SOUND = "SFX_Metal_Hit";
    static final String BREAK_SOUND = "SFX_Metal_Break";
    /** Vanilla hitbox-collision config that blocks walking through the entity. */
    /** 0.3.46: back to the vanilla config (0.3.45's anchoring-off config didn't stop the climbing;
     *  that was the game's auto-jump over 1-block obstacles, fixed by the taller hitbox in PogoStick.json). */
    static final String COLLISION_CONFIG = "HardCollision";

    private static final Map<Ref<EntityStore>, long[]> HITS = new ConcurrentHashMap<>();
    /** 0.3.42: cracked pogos -> the model to put back once the hits wear off. */
    private static final Map<Ref<EntityStore>, com.hypixel.hytale.server.core.asset.type.model.config.Model> CRACKED
        = new ConcurrentHashMap<>();
    /** 0.3.43: DEL's crack shell, a slightly bigger copy of the main and top body that hangs off the
     *  pogo's root node. It's attached on top of whatever the pogo looks like, so every skin cracks. */
    static final String CRACK_MODEL = "Items/PogoJump/PogoStick_Cracks.blockymodel";
    static final String CRACK_TEXTURE = "Items/PogoJump/Textures/Cracks/Pogo_Crack%d.png";

    /** Hits 1-3 show crack stage 1-3 (an entity can't use block crack decals). */
    private static void showCracks(Ref<EntityStore> pogo, int stage, CommandBuffer<EntityStore> commands) {
        ModelComponent current = commands.getComponent(pogo, ModelComponent.getComponentType());
        if (current == null || current.getModel() == null) return;
        var original = CRACKED.computeIfAbsent(pogo, r -> current.getModel());
        String texture = String.format(CRACK_TEXTURE, Math.min(3, Math.max(1, stage)));
        commands.putComponent(pogo, ModelComponent.getComponentType(),
            new ModelComponent(withCracks(original, new ModelAttachment(CRACK_MODEL, texture, null, null, 1.0))));
    }

    private static com.hypixel.hytale.server.core.asset.type.model.config.Model withCracks(
            com.hypixel.hytale.server.core.asset.type.model.config.Model m, ModelAttachment cracks) {
        ModelAttachment[] base = m.getAttachments();
        ModelAttachment[] all = base == null ? new ModelAttachment[] { cracks }
            : java.util.Arrays.copyOf(base, base.length + 1);
        all[all.length - 1] = cracks;
        return new com.hypixel.hytale.server.core.asset.type.model.config.Model(m.getModelAssetId(), m.getScale(),
            m.getRandomAttachmentIds(), all, m.getBoundingBox(), m.getModel(), m.getTexture(),
            m.getGradientSet(), m.getGradientId(), m.getEyeHeight(), m.getCrouchOffset(), m.getSittingOffset(),
            m.getSleepingOffset(), m.getAnimationSetMap(), m.getCamera(), m.getLight(), m.getParticles(),
            m.getTrails(), m.getPhysicsValues(), m.getDetailBoxes(), m.getPhobia(), m.getPhobiaModelAssetId());
    }

    /** 0.3.42: the cracks heal when the hits reset (HIT_RESET_NANOS with no new hit). */
    static final class HealCracks extends com.hypixel.hytale.component.system.tick.EntityTickingSystem<EntityStore> {
        private final Query<EntityStore> query = Archetype.of(ModelComponent.getComponentType(),
            TransformComponent.getComponentType());
        @Nonnull @Override public Query<EntityStore> getQuery() { return query; }
        @Override public void tick(float dt, int index, @Nonnull ArchetypeChunk<EntityStore> chunk,
                                   @Nonnull Store<EntityStore> store, @Nonnull CommandBuffer<EntityStore> commands) {
            if (CRACKED.isEmpty()) return;
            Ref<EntityStore> ref = chunk.getReferenceTo(index);
            var original = CRACKED.get(ref);
            if (original == null) return;
            long[] entry = HITS.get(ref);
            if (entry != null && System.nanoTime() - entry[1] <= HIT_RESET_NANOS) return;
            CRACKED.remove(ref);
            CRACKED.keySet().removeIf(r -> !r.isValid());
            commands.putComponent(ref, ModelComponent.getComponentType(), new ModelComponent(original));
        }
    }

    private PogoBreakSystems() {}

    /** 0.3.47: the pogo changed skin; drop its remembered uncracked model so healing doesn't undo the skin. */
    static void forgetCracks(Ref<EntityStore> pogo) {
        CRACKED.remove(pogo);
        HITS.remove(pogo);
    }

    static boolean isPogoProp(ModelComponent model) {
        return model != null && model.getModel() != null
            && PogoSkinRegistry.isPogoModel(model.getModel().getModelAssetId());   // 0.3.47: any skin
    }

    static HitboxCollision newCollision() {
        HitboxCollisionConfig config = HitboxCollisionConfig.getAssetMap().getAsset(COLLISION_CONFIG);
        if (config == null) config = HitboxCollisionConfig.getAssetMap().getAsset("HardCollision");
        return config == null ? null : new HitboxCollision(config);
    }

    /**
     * Registers one hit on a placed (not ridden) pogo. Returns true if it broke.
     * @param hitter the attacking entity (may be null)
     */
    static boolean hit(Ref<EntityStore> pogo, Ref<EntityStore> hitter, CommandBuffer<EntityStore> commands,
                       String via) {
        if (pogo == null || !pogo.isValid()) return false;
        long now = System.nanoTime();
        HITS.keySet().removeIf(r -> !r.isValid());
        long[] entry = HITS.computeIfAbsent(pogo, r -> new long[] { 0, 0 });
        if (entry[1] != 0 && now - entry[1] < SAME_SWING_NANOS) return false;   // same swing, other path
        if (entry[1] != 0 && now - entry[1] > HIT_RESET_NANOS) entry[0] = 0;
        entry[0]++;
        entry[1] = now;
        TransformComponent transform = commands.getComponent(pogo, TransformComponent.getComponentType());
        Vector3d centre = transform == null ? null
            : new Vector3d(transform.getPosition()).add(new Vector3d(0, 0.5, 0));
        System.out.println("[PogoJump] pogo hit " + entry[0] + "/" + HITS_TO_BREAK + " (" + via + ")");
        if (entry[0] < HITS_TO_BREAK) {
            effects(HIT_PARTICLES, HIT_SOUND, centre, commands);   // sparks
            PogoFx.metalShards(BREAK_PARTICLES, centre, 0.7f, commands);   // 0.3.45: dark shards on every hit
            showCracks(pogo, (int) entry[0], commands);   // 0.3.42
            return false;
        }
        HITS.remove(pogo);
        CRACKED.remove(pogo);
        effects(null, BREAK_SOUND, centre, commands);
        PogoFx.metalShards(BREAK_PARTICLES, centre, 1f, commands);   // 0.3.45: dark grey, was light grey

        boolean drop = true;
        if (hitter != null && hitter.isValid()) {
            Player player = commands.getComponent(hitter, Player.getComponentType());
            if (player != null && player.getGameMode() == GameMode.Creative) drop = false;
        }
        commands.removeEntity(pogo, RemoveReason.REMOVE);
        System.out.println("[PogoJump] pogo broken" + (drop ? ", dropped item" : " (creative)"));
        if (drop && centre != null) {
            ModelComponent dropModel = commands.getComponent(pogo, ModelComponent.getComponentType());   // 0.3.55: drop it in its own skin
            String dropId = PogoSkinRegistry.itemForPropModel(dropModel == null || dropModel.getModel() == null
                ? null : dropModel.getModel().getModelAssetId());
            Holder<EntityStore> item = ItemComponent.generateItemDrop(commands, new ItemStack(dropId, 1),
                centre, transform.getRotation(), 0f, 1f, 0f);
            if (item != null) commands.addEntity(item, AddReason.SPAWN);
        }
        return true;
    }

    private static void effects(String particles, String sound, Vector3d at, CommandBuffer<EntityStore> commands) {
        if (at == null) return;
        if (particles != null) try { ParticleUtil.spawnParticleEffect(particles, at, commands); }
        catch (RuntimeException ex) { System.out.println("[PogoJump] particles " + particles + " failed: " + ex); }
        try {
            int index = SoundEvent.getAssetMap().getIndex(sound);
            if (index >= 0) SoundUtil.playSoundEvent3d(index, SoundCategory.SFX, at, commands);
        } catch (RuntimeException ex) { System.out.println("[PogoJump] sound " + sound + " failed: " + ex); }
    }

    /** Makes placed pogos (new ones and ones saved by older versions) hittable and solid. */
    static final class EnsureHittable extends HolderSystem<EntityStore> {
        private final Query<EntityStore> query = Archetype.of(ModelComponent.getComponentType(),
            TransformComponent.getComponentType());

        @Override public void onEntityAdd(@Nonnull Holder<EntityStore> holder, @Nonnull AddReason reason,
                                          @Nonnull Store<EntityStore> store) {
            if (!isPogoProp(holder.getComponent(ModelComponent.getComponentType()))) return;
            if (holder.getComponent(com.hypixel.hytale.server.core.entity.entities.Player.getComponentType()) != null) return;
            holder.ensureComponent(RespondToHit.getComponentType());
            if (reason != AddReason.LOAD) return;
            // Loaded from the save: no rider can exist yet.
            // 0.3.6: pogos are props again (DEL's test: prop + collision added later gives the
            // "Press F" prompt, a solid hitbox and hits). 0.3.3-0.3.5 pogos get it back here.
            holder.ensureComponent(PropComponent.getComponentType());
            // 0.3.1: a pogo saved while ridden loads hidden and un-usable: make it normal again.
            if (holder.getComponent(Intangible.getComponentType()) != null) {
                holder.removeComponent(Intangible.getComponentType());
            }
            if (holder.getComponent(Interactable.getComponentType()) == null) {
                holder.addComponent(Interactable.getComponentType(), Interactable.INSTANCE);
            }
            // 0.3.6: hitbox collision is added a moment later by Solidify (see there).
            if (holder.getComponent(HitboxCollision.getComponentType()) != null) {
                holder.removeComponent(HitboxCollision.getComponentType());
            }
            var interactions = holder.getComponent(
                com.hypixel.hytale.server.core.modules.interaction.Interactions.getComponentType());
            if (interactions != null) {
                // 0.3.4: the Primary entry from 0.3.3 hid the "Press F" prompt; hits use the damage path.
                interactions.removeInteractionId(com.hypixel.hytale.protocol.InteractionType.Primary);
                interactions.setInteractionHint("server.interactionHints.mount");
            }
        }

        @Override public void onEntityRemoved(@Nonnull Holder<EntityStore> holder, @Nonnull RemoveReason reason,
                                              @Nonnull Store<EntityStore> store) {}

        @Nonnull @Override public Query<EntityStore> getQuery() { return query; }

        @Nonnull @Override public Set<Dependency<EntityStore>> getDependencies() {
            return RootDependency.firstSet();
        }
    }

    /**
     * 0.3.6: makes placed pogos solid a moment after they appear. DEL's test showed the
     * "Press F" prompt is missing when the client first receives the pogo already solid, but
     * stays when collision is added afterwards (as on getting off). Ridden pogos are skipped
     * (the rider code removes/restores collision itself).
     */
    static final class Solidify extends com.hypixel.hytale.component.system.tick.EntityTickingSystem<EntityStore> {
        /** 0.3.6: mounting and dismounting a pogo (which takes Interactable away and gives it back) is
         *  what made the client show "Press F". Every new or loaded pogo goes through the same off/on
         *  cycle by itself: Interactable off at 0.3 s, back on with its collision at 0.6 s. */
        static final long HIDE_NANOS = 300_000_000L;
        static final long SHOW_NANOS = 600_000_000L;
        private final ComponentType<EntityStore, PogoRide> markerType;
        private final Query<EntityStore> query = Archetype.of(ModelComponent.getComponentType(),
            TransformComponent.getComponentType(),
            com.hypixel.hytale.server.core.modules.interaction.Interactions.getComponentType());
        /** ref -> {first seen, stage (0 waiting, 1 interactable removed)} */
        private final Map<Ref<EntityStore>, long[]> pending = new ConcurrentHashMap<>();
        /** 0.3.7: lying pogos already refreshed (they stay without collision). */
        private final Set<Ref<EntityStore>> lyingDone = ConcurrentHashMap.newKeySet();

        Solidify(ComponentType<EntityStore, PogoRide> markerType) { this.markerType = markerType; }

        @Nonnull @Override public Query<EntityStore> getQuery() { return query; }

        @Override public void tick(float dt, int index, @Nonnull ArchetypeChunk<EntityStore> chunk,
                                   @Nonnull Store<EntityStore> store, @Nonnull CommandBuffer<EntityStore> commands) {
            if (chunk.getComponent(index, HitboxCollision.getComponentType()) != null) return;
            if (!isPogoProp(chunk.getComponent(index, ModelComponent.getComponentType()))) return;
            if (chunk.getComponent(index, Player.getComponentType()) != null) return;
            Ref<EntityStore> ref = chunk.getReferenceTo(index);
            if (chunk.getComponent(index, markerType) != null) { pending.remove(ref); lyingDone.remove(ref); return; }
            if (lyingDone.contains(ref)) {
                TransformComponent t = chunk.getComponent(index, TransformComponent.getComponentType());
                if (t != null && PogoRide.isLying(t.getRotation())) return;
                lyingDone.remove(ref);
            }
            long now = System.nanoTime();
            long[] state = pending.computeIfAbsent(ref, r -> new long[] {now, 0});
            long age = now - state[0];
            if (state[1] == 0) {
                if (age < HIDE_NANOS) return;
                state[1] = 1;
                if (chunk.getComponent(index, Interactable.getComponentType()) != null) {
                    commands.removeComponent(ref, Interactable.getComponentType());
                }
                if (chunk.getComponent(index, Intangible.getComponentType()) == null) {
                    commands.addComponent(ref, Intangible.getComponentType(), Intangible.INSTANCE);
                }
                return;
            }
            if (age < SHOW_NANOS) return;
            pending.remove(ref);
            pending.keySet().removeIf(r -> !r.isValid());
            lyingDone.removeIf(r -> !r.isValid());
            if (chunk.getComponent(index, Interactable.getComponentType()) == null) {
                commands.addComponent(ref, Interactable.getComponentType(), Interactable.INSTANCE);
            }
            if (chunk.getComponent(index, Intangible.getComponentType()) != null) {
                commands.removeComponent(ref, Intangible.getComponentType());
            }
            // 0.3.7: a pogo lying flat after a wipeout keeps no upright hitbox; it comes back on remount.
            TransformComponent transform = chunk.getComponent(index, TransformComponent.getComponentType());
            if (transform != null && PogoRide.isLying(transform.getRotation())) {
                lyingDone.add(ref);
                System.out.println("[PogoJump] pogo refreshed: interactable re-added (lying flat, no collision)");
                return;
            }
            HitboxCollision collision = newCollision();
            if (collision != null) commands.addComponent(ref, HitboxCollision.getComponentType(), collision);
            System.out.println("[PogoJump] pogo refreshed: interactable re-added, collision on");
        }
    }

    /** Hits from attacks (fists, swords ...) through the damage system. */
    static final class OnPogoHit extends DamageEventSystem {
        private final ComponentType<EntityStore, PogoRide> markerType;
        private final Query<EntityStore> query = Archetype.of(ModelComponent.getComponentType(),
            TransformComponent.getComponentType());
        private final Set<Dependency<EntityStore>> dependencies = Set.of(
            new SystemGroupDependency<>(Order.AFTER, DamageModule.get().getGatherDamageGroup()),
            new SystemGroupDependency<>(Order.AFTER, DamageModule.get().getFilterDamageGroup()),
            new SystemGroupDependency<>(Order.BEFORE, DamageModule.get().getInspectDamageGroup()));

        OnPogoHit(ComponentType<EntityStore, PogoRide> markerType) {
            this.markerType = markerType;
        }

        @Nonnull @Override public Query<EntityStore> getQuery() { return query; }
        @Nonnull @Override public Set<Dependency<EntityStore>> getDependencies() { return dependencies; }

        @Override public void handle(int index, @Nonnull ArchetypeChunk<EntityStore> chunk,
                                     @Nonnull Store<EntityStore> store, @Nonnull CommandBuffer<EntityStore> commands,
                                     @Nonnull Damage damage) {
            if (!isPogoProp(chunk.getComponent(index, ModelComponent.getComponentType()))) return;
            if (chunk.getComponent(index, Player.getComponentType()) != null) return;
            System.out.println("[PogoJump] pogo damage event amount=" + damage.getAmount()
                + " cancelled=" + damage.isCancelled());
            if (chunk.getComponent(index, markerType) != null) return;   // someone is riding it
            Ref<EntityStore> hitter = damage.getSource() instanceof Damage.EntitySource source ? source.getRef() : null;
            hit(chunk.getReferenceTo(index), hitter, commands, "attack");
            damage.setCancelled(true);   // the pogo has no health; we handle it
        }
    }
}
