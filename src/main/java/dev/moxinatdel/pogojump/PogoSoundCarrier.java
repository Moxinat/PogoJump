package dev.moxinatdel.pogojump;

import com.hypixel.hytale.component.AddReason;
import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Holder;
import com.hypixel.hytale.component.NonSerialized;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.RemoveReason;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.tick.EntityTickingSystem;
import com.hypixel.hytale.math.vector.Rotation3f;
import com.hypixel.hytale.server.core.asset.type.model.config.Model;
import com.hypixel.hytale.server.core.asset.type.model.config.ModelAsset;
import com.hypixel.hytale.server.core.entity.UUIDComponent;
import com.hypixel.hytale.server.core.modules.entity.component.BoundingBox;
import com.hypixel.hytale.server.core.modules.entity.component.Intangible;
import com.hypixel.hytale.server.core.modules.entity.component.ModelComponent;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.modules.entity.tracker.NetworkId;
import com.hypixel.hytale.server.core.universe.world.SoundUtil;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.joml.Vector3d;

import javax.annotation.Nonnull;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 0.3.36: invisible "sound carriers" so a rider's sounds move with them.
 *
 * The client only plays the first entity-attached sound on any one entity, so every sound gets a
 * fresh carrier: a tiny invisible entity that follows the rider, plays exactly one sound, and is
 * deleted when that sound has finished. Each rider keeps a few carriers spawned in advance (a
 * brand-new entity isn't known to the client until a tick or two later, and a sound sent before
 * that would be lost). When one is used, a replacement is spawned.
 *
 * Cost: per rider about POOL idle carriers plus the ones still playing. No model geometry, no
 * hitbox, no physics, never saved. Playing carriers follow every tick; idle ones only re-sync every
 * IDLE_SYNC_TICKS so they're near the rider when picked.
 */
final class PogoSoundCarrier {
    private PogoSoundCarrier() { }

    static final String MODEL_ID = "PogoJump_SoundCarrier";
    /** One bounce can play up to 5 sounds at once (boing + 2 candy cane jingles + boost + woosh). */
    static final int POOL = 7;   // 0.3.41: a boost can now play 6 at once (boing, skin x2, spring, jump, woosh)
    /** How old a carrier must be before the client is sure to know it. */
    static final long READY_NANOS = 250_000_000L;
    /** A carrier that never showed up (spawn failed) is forgotten after this. */
    static final long LOST_NANOS = 3_000_000_000L;
    static final int IDLE_SYNC_TICKS = 10;
    /** Sounds follow roughly at the rider's chest. */
    static final double HEIGHT = 1.0;

    /** /pogosoundmode: false = 0.3.35 behaviour (2D for you, 3D at the bounce spot for others). */
    static volatile boolean ENABLED = true;

    private static final class Carrier {
        final Ref<EntityStore> rider;
        final long spawnedAt;
        volatile long expireAt;      // 0 = idle, waiting to be used
        volatile boolean released;   // rider got off: remove when idle
        int syncCountdown;
        Carrier(Ref<EntityStore> rider, long spawnedAt) { this.rider = rider; this.spawnedAt = spawnedAt; }
    }

    private static final Map<Ref<EntityStore>, Carrier> CARRIERS = new ConcurrentHashMap<>();
    private static volatile boolean warnedModel;

    /** Sound lengths (plus a little tail) so each carrier lives exactly as long as its sound. */
    private static final Map<String, Long> LIFE = Map.ofEntries(
        Map.entry(PogoSounds.JUMP, ms(1600)),
        Map.entry(PogoSounds.BOOST_SPRING, ms(2600)),
        Map.entry(PogoSounds.BOOST_JUMP, ms(900)),
        Map.entry(PogoSounds.BOOST_WOOSH, ms(3200)),
        Map.entry(PogoSounds.FESTIVE_WOOSH, ms(2200)),
        Map.entry(PogoSounds.CANDY_CANE_BOUNCE, ms(1100)),
        Map.entry(PogoSounds.CANDY_CANE_SPRINT, ms(4600)),
        Map.entry(PogoSounds.GINGERBREAD_BOUNCE, ms(1100)),
        Map.entry(PogoSounds.SNOWMAN_BOUNCE, ms(1500)),
        Map.entry(PogoSounds.WIPEOUT, ms(2000)),
        Map.entry(PogoSounds.STOMP_LAND, ms(2000)),
        Map.entry(PogoLight.TOGGLE_SOUND, ms(700)));
    private static final long DEFAULT_LIFE = ms(3000);
    private static long ms(long m) { return m * 1_000_000L; }

    /** Called every tick for each rider: keeps POOL idle carriers ready, spawning one per tick. */
    static void keepPool(Ref<EntityStore> rider, Vector3d riderPos, CommandBuffer<EntityStore> commands) {
        if (!ENABLED || rider == null || riderPos == null) return;
        long now = System.nanoTime();
        int idle = 0;
        for (var e : CARRIERS.entrySet()) {
            Carrier c = e.getValue();
            if (!c.rider.equals(rider)) continue;
            if (!e.getKey().isValid() && now - c.spawnedAt > LOST_NANOS) { CARRIERS.remove(e.getKey()); continue; }
            if (c.expireAt == 0 && !c.released) idle++;
        }
        if (idle < POOL) spawn(rider, riderPos, commands, now);
    }

    private static void spawn(Ref<EntityStore> rider, Vector3d riderPos, CommandBuffer<EntityStore> commands, long now) {
        ModelAsset asset = ModelAsset.getAssetMap().getAsset(MODEL_ID);
        if (asset == null) {
            if (!warnedModel) { warnedModel = true; PogoLog.log("[PogoJump] sound carrier model not found: " + MODEL_ID); }
            return;
        }
        try {
            Model model = Model.createScaledModel(asset, 1f);
            Holder<EntityStore> holder = EntityStore.REGISTRY.newHolder();
            holder.ensureComponent(UUIDComponent.getComponentType());
            holder.addComponent(EntityStore.REGISTRY.getNonSerializedComponentType(), NonSerialized.get());
            holder.addComponent(Intangible.getComponentType(), Intangible.INSTANCE);
            holder.addComponent(TransformComponent.getComponentType(),
                new TransformComponent(new Vector3d(riderPos.x, riderPos.y + HEIGHT, riderPos.z), new Rotation3f(0f, 0f, 0f)));
            holder.addComponent(ModelComponent.getComponentType(), new ModelComponent(model));
            holder.addComponent(BoundingBox.getComponentType(), new BoundingBox(model.getBoundingBox().clone()));
            holder.addComponent(NetworkId.getComponentType(), new NetworkId(commands.getExternalData().takeNextNetworkId()));
            Ref<EntityStore> ref = commands.addEntity(holder, AddReason.SPAWN);
            if (ref != null) CARRIERS.put(ref, new Carrier(rider, now));
        } catch (RuntimeException ex) {
            PogoLog.log("[PogoJump] could not spawn sound carrier: " + ex);
        }
    }

    /** Plays the sound on a fresh carrier following the rider. False if none is ready yet
     *  (the caller then falls back to the 0.3.35 way). */
    static boolean play(String id, int soundIndex, Ref<EntityStore> rider, CommandBuffer<EntityStore> commands) {
        if (!ENABLED || rider == null) return false;
        long now = System.nanoTime();
        Ref<EntityStore> pick = null;
        Carrier picked = null;
        for (var e : CARRIERS.entrySet()) {
            Carrier c = e.getValue();
            if (c.expireAt != 0 || c.released || !c.rider.equals(rider)) continue;
            if (now - c.spawnedAt < READY_NANOS || !e.getKey().isValid()) continue;
            if (picked == null || c.spawnedAt < picked.spawnedAt) { pick = e.getKey(); picked = c; }
        }
        if (pick == null) return false;
        NetworkId net = commands.getComponent(pick, NetworkId.getComponentType());
        if (net == null) return false;
        // Snap it onto the rider before the sound starts.
        TransformComponent carrierT = commands.getComponent(pick, TransformComponent.getComponentType());
        TransformComponent riderT = commands.getComponent(rider, TransformComponent.getComponentType());
        if (carrierT != null && riderT != null) {
            Vector3d p = riderT.getPosition();
            carrierT.setPosition(new Vector3d(p.x, p.y + HEIGHT, p.z));
        }
        picked.expireAt = now + LIFE.getOrDefault(id, DEFAULT_LIFE);
        SoundUtil.playSoundEventEntity(soundIndex, net.getId(), commands);
        return true;
    }

    /** 0.4.41: carriers playing a menu preview, per player (so the next Play cuts the last one off). */
    private static final Map<java.util.UUID, java.util.List<Ref<EntityStore>>> PREVIEWS = new ConcurrentHashMap<>();

    /** 0.4.41: the Customize tab's Play button. Stops this player's last preview (its carrier is
     *  removed, which ends its sound), then plays these sound events on fresh carriers that only this
     *  player is told about. False if no carrier is ready (the caller then plays it plainly). */
    static boolean preview(java.util.UUID player, com.hypixel.hytale.server.core.universe.PlayerRef to,
                           int[] soundIndexes, long lifeNanos, Ref<EntityStore> rider,
                           com.hypixel.hytale.component.ComponentAccessor<EntityStore> access) {
        stopPreview(player);
        if (!ENABLED || rider == null || to == null) return false;
        long now = System.nanoTime();
        java.util.List<Ref<EntityStore>> used = new java.util.ArrayList<>();
        for (int soundIndex : soundIndexes) {
            Ref<EntityStore> pick = null;
            Carrier picked = null;
            for (var e : CARRIERS.entrySet()) {
                Carrier c = e.getValue();
                if (c.expireAt != 0 || c.released || !c.rider.equals(rider) || used.contains(e.getKey())) continue;
                if (now - c.spawnedAt < READY_NANOS || !e.getKey().isValid()) continue;
                if (picked == null || c.spawnedAt < picked.spawnedAt) { pick = e.getKey(); picked = c; }
            }
            if (pick == null) break;
            NetworkId net = access.getComponent(pick, NetworkId.getComponentType());
            if (net == null) break;
            picked.expireAt = now + lifeNanos;
            used.add(pick);
            to.getPacketHandler().write(new com.hypixel.hytale.protocol.packets.world.PlaySoundEventEntity(
                soundIndex, net.getId(), 1f, 1f));
        }
        if (used.isEmpty()) return false;
        PREVIEWS.put(player, used);
        return true;
    }

    /** 0.4.41: end a player's menu preview now (its carriers go on the next tick). */
    static void stopPreview(java.util.UUID player) {
        var old = player == null ? null : PREVIEWS.remove(player);
        if (old == null) return;
        for (Ref<EntityStore> ref : old) {
            Carrier c = CARRIERS.get(ref);
            if (c != null && c.expireAt != 0) c.expireAt = 1;   // done: removed next tick
        }
    }

    /** Rider got off: idle carriers go away; ones still playing finish their sound first. */
    static void release(Ref<EntityStore> rider) {
        if (rider == null) return;
        for (Carrier c : CARRIERS.values()) if (c.rider.equals(rider)) c.released = true;
    }

    static int count() { return CARRIERS.size(); }

    /** Moves carriers with their rider and deletes them when their sound is done. */
    public static final class Tick extends EntityTickingSystem<EntityStore> {
        @Nonnull @Override public Query<EntityStore> getQuery() {
            return Query.and(ModelComponent.getComponentType(), TransformComponent.getComponentType());
        }

        @Override public void tick(float dt, int index, @Nonnull ArchetypeChunk<EntityStore> chunk,
            @Nonnull Store<EntityStore> store, @Nonnull CommandBuffer<EntityStore> commands) {
            if (CARRIERS.isEmpty()) return;
            Ref<EntityStore> ref = chunk.getReferenceTo(index);
            Carrier c = CARRIERS.get(ref);
            if (c == null) return;
            long now = System.nanoTime();
            boolean playing = c.expireAt != 0;
            boolean done = playing ? now >= c.expireAt : c.released;
            if (done || !c.rider.isValid() || c.rider.getStore() != store) {
                CARRIERS.remove(ref);
                try { commands.removeEntity(ref, RemoveReason.REMOVE); } catch (RuntimeException ignored) { }
                return;
            }
            if (!playing && --c.syncCountdown > 0) return;   // idle: only re-sync now and then
            c.syncCountdown = IDLE_SYNC_TICKS;
            TransformComponent riderT = commands.getComponent(c.rider, TransformComponent.getComponentType());
            TransformComponent t = chunk.getComponent(index, TransformComponent.getComponentType());
            if (riderT == null || t == null) return;
            Vector3d p = riderT.getPosition();
            t.setPosition(new Vector3d(p.x, p.y + HEIGHT, p.z));
        }
    }
}
