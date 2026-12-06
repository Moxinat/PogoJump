package dev.moxinatdel.pogojump;

import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.EntityEventSystem;
import com.hypixel.hytale.component.system.tick.EntityTickingSystem;
import com.hypixel.hytale.protocol.Color;
import com.hypixel.hytale.protocol.GameMode;
import com.hypixel.hytale.protocol.SoundCategory;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.RotationTuple;
import com.hypixel.hytale.server.core.asset.type.soundevent.config.SoundEvent;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.entity.movement.MovementStatesComponent;
import com.hypixel.hytale.server.core.event.events.ecs.BreakBlockEvent;
import com.hypixel.hytale.server.core.event.events.ecs.DamageBlockEvent;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.ParticleUtil;
import com.hypixel.hytale.server.core.universe.world.SetBlockSettings;
import com.hypixel.hytale.server.core.universe.world.SoundUtil;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.accessor.SectionReader;
import com.hypixel.hytale.server.core.universe.world.chunk.BlockOperations;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.core.util.FillerBlockUtil;
import org.joml.Vector3d;

import javax.annotation.Nonnull;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Breakable ice blocks (DEL's models).
 *
 * Stages: full -> crack 1 (green) -> crack 2 (yellow) -> crack 3 (red) -> gone.
 * Only pogo riders crack it: a landing 1 stage, a hard landing (boost) 2, a stomp 3, and a stomp on
 * ice that's already cracked punches straight through. A rider standing still on ice cracks it 1 stage
 * every 2 s. Walkers never crack it, and in survival it can't be mined (lobby decoration is safe).
 *
 * 0.3.50 timers (per arena, or the "default" settings for ice outside any arena):
 *   repair  - cracked ice heals 1 stage every N s nobody cracks it (gone ice never repairs)
 *   respawn - gone ice comes back after N s at a chosen stage, but never inside a player
 */
final class PogoIce {
    private PogoIce() { }

    static final String[] STAGES = { "PogoJump_Ice", "PogoJump_Ice_Crack1", "PogoJump_Ice_Crack2", "PogoJump_Ice_Crack3" };
    static final String[] STAGE_NAMES = { "full", "green", "yellow", "red" };
    static final long STAND_NANOS = 2_000_000_000L;
    static final String SOUND_CRACK = "SFX_PogoJump_Ice_Crack";
    static final String SOUND_HEAVY = "SFX_PogoJump_Ice_HeavyCrack";
    static final String SOUND_BREAK = "SFX_PogoJump_Ice_Break";
    static final String SOUND_PLACE = "SFX_PogoJump_Ice_Place";
    /** 0.3.66: golden ice (vanilla gold texture, our ice sounds), the arena's bonus block. */
    static final String GOLD = "PogoJump_Ice_Gold";
    private static final Color GOLD_COLOR = new Color((byte) 0xff, (byte) 0xd2, (byte) 0x4a);
    static int goldId() { return BlockType.getAssetMap().getIndex(GOLD); }
    private static final Color ICE_BLUE = new Color((byte) 0xbf, (byte) 0xee, (byte) 0xff);
    private static final Color ICE_WHITE = new Color((byte) 0xf4, (byte) 0xfb, (byte) 0xff);

    record Spot(String world, int x, int y, int z) {}
    /** Cracked spots -> last time they were cracked or repaired (nanoTime). */
    private static final Map<Spot, Long> CRACKED_AT = new ConcurrentHashMap<>();
    /** Gone spots -> when they broke (nanoTime), or when the next respawn try is due. */
    private static final Map<Spot, Long> GONE_AT = new ConcurrentHashMap<>();
    private static final Map<UUID, long[]> STANDING = new ConcurrentHashMap<>();   // player -> {x, y, z, since}
    private static final Map<String, Long> LAST_TIMER_RUN = new ConcurrentHashMap<>();

    /** 0..3 for our ice blocks, -1 for anything else. */
    static int stageOf(int blockId) {
        if (blockId == BlockType.EMPTY_ID) return -1;
        BlockType type = BlockType.getAssetMap().getAsset(blockId);
        return type == null ? -1 : stageOf(type);
    }

    static int stageOf(BlockType type) {
        if (type == null) return -1;
        String id = type.getId();
        for (int i = 0; i < STAGES.length; i++) if (STAGES[i].equals(id)) return i;
        return -1;
    }

    static int idOf(int stage) { return BlockType.getAssetMap().getIndex(STAGES[stage]); }

    /** "full"/"perfect"/"0", "green"/"crack1"/"1", "yellow"/"crack2"/"2", "red"/"crack3"/"3"; -1 if unknown. */
    static int parseStage(String s) {
        if (s == null) return -1;
        return switch (s.trim().toLowerCase(java.util.Locale.ROOT)) {
            case "full", "perfect", "0" -> 0;
            case "green", "crack1", "cracked1", "1" -> 1;
            case "yellow", "crack2", "cracked2", "2" -> 2;
            case "red", "crack3", "cracked3", "3" -> 3;
            default -> -1;
        };
    }

    /** A pogo hit the ground at these feet. amount = stages to crack; punch = break if already cracked. */
    static void impact(World world, Vector3d feet, int amount, boolean punch, UUID by) {
        if (world == null || feet == null || amount <= 0) return;
        int x = (int) Math.floor(feet.x), y = (int) Math.floor(feet.y - 0.05), z = (int) Math.floor(feet.z);
        try { world.execute(() -> crack(world, x, y, z, amount, punch, amount >= 2, by)); }
        catch (RuntimeException ex) { System.out.println("[PogoJump] could not queue ice crack: " + ex); }
    }

    /** World thread: crack the ice at this block. Returns true if it changed. */
    static boolean crack(World world, int x, int y, int z, int amount, boolean punch, boolean heavy, UUID by) {
        if (PogoIceArena.frozen(world.getName(), x, y, z)) return false;   // 0.3.64: arena counting down
        ChunkStore chunks = world.getChunkStore();
        SectionReader blocks = new SectionReader(chunks);
        if (!blocks.hasStorageInMemory(x, y, z)) return false;
        int here = blocks.getBlock(x, y, z);
        if (here == goldId()) {   // 0.3.66: landed on golden ice: grab it (+5, coin), it turns to red ice
            if (!PogoIceArena.collectGold(world, x, y, z, by)) return false;
            if (!set(chunks, blocks, x, y, z, idOf(3))) return false;
            CRACKED_AT.put(new Spot(world.getName(), x, y, z), System.nanoTime());
            Vector3d c = new Vector3d(x + 0.5, y + 0.6, z + 0.5);
            sound(SOUND_HEAVY, c, world);
            goldBurst(world, x, y, z, 1.2f);
            return true;
        }
        int stage = stageOf(here);
        if (stage < 0) return false;
        int next = punch && stage >= 1 ? STAGES.length : stage + amount;
        Spot spot = new Spot(world.getName(), x, y, z);
        Vector3d centre = new Vector3d(x + 0.5, y + 0.6, z + 0.5);
        if (next >= STAGES.length) {
            if (!set(chunks, blocks, x, y, z, BlockType.EMPTY_ID)) return false;
            CRACKED_AT.remove(spot);
            GONE_AT.put(spot, System.nanoTime());
            PogoIceArena.onIceBroken(world, x, y, z, by);   // 0.3.64: points and knockout credit
            sound(SOUND_BREAK, centre, world);
            particles("Block_Break_Ice", centre, 1.2f, ICE_BLUE, world);
            particles(PogoFx.PUFF, new Vector3d(x + 0.5, y + 0.2, z + 0.5), 1.1f, ICE_WHITE, world);
            return true;
        }
        if (!set(chunks, blocks, x, y, z, idOf(next))) return false;
        CRACKED_AT.put(spot, System.nanoTime());
        sound(heavy ? SOUND_HEAVY : SOUND_CRACK, centre, world);
        particles("Block_Hit_Ice", centre, 1f, ICE_BLUE, world);
        particles(PogoFx.PUFF, new Vector3d(x + 0.5, y + 1.02, z + 0.5), 0.6f, ICE_WHITE, world);
        return true;
    }

    /** World thread: set this spot to ice at the given stage (arena reset). */
    static boolean restore(World world, int x, int y, int z, int stage) {
        ChunkStore chunks = world.getChunkStore();
        SectionReader blocks = new SectionReader(chunks);
        if (!blocks.hasStorageInMemory(x, y, z)) return false;
        Spot spot = new Spot(world.getName(), x, y, z);
        GONE_AT.remove(spot);
        if (stage <= 0) CRACKED_AT.remove(spot); else CRACKED_AT.put(spot, System.nanoTime());
        int want = idOf(stage);
        if (blocks.getBlock(x, y, z) == want) return true;
        return set(chunks, blocks, x, y, z, want);
    }

    /** 0.3.67: golden ice breaking up: ice shards and a white puff, plus gold shards and a gold puff. */
    private static void goldBurst(World world, int x, int y, int z, float size) {
        Vector3d c = new Vector3d(x + 0.5, y + 0.6, z + 0.5);
        Vector3d top = new Vector3d(x + 0.5, y + 1.02, z + 0.5);
        particles("Block_Hit_Ice", c, size, ICE_BLUE, world);
        particles("Block_Hit_Ice", c, size, GOLD_COLOR, world);
        particles(PogoFx.PUFF, top, size * 0.7f, ICE_WHITE, world);
        particles(PogoFx.PUFF, top, size * 0.9f, GOLD_COLOR, world);
    }

    /** 0.3.66 world thread: turn full ice here into golden ice (true if it did). */
    static boolean makeGold(World world, int x, int y, int z) {
        ChunkStore chunks = world.getChunkStore();
        SectionReader blocks = new SectionReader(chunks);
        if (!blocks.hasStorageInMemory(x, y, z) || stageOf(blocks.getBlock(x, y, z)) != 0) return false;
        if (blocks.hasStorageInMemory(x, y + 1, z) && blocks.getBlock(x, y + 1, z) != BlockType.EMPTY_ID) return false;
        if (!set(chunks, blocks, x, y, z, goldId())) return false;
        Vector3d c = new Vector3d(x + 0.5, y + 0.6, z + 0.5);
        sound(SOUND_PLACE, c, world);
        particles(PogoFx.PUFF, new Vector3d(x + 0.5, y + 1.02, z + 0.5), 1.2f, GOLD_COLOR, world);
        return true;
    }

    /** 0.3.66 world thread: golden ice that wasn't grabbed goes back to full ice. */
    static void unGold(World world, int x, int y, int z) {
        ChunkStore chunks = world.getChunkStore();
        SectionReader blocks = new SectionReader(chunks);
        if (!blocks.hasStorageInMemory(x, y, z) || blocks.getBlock(x, y, z) != goldId()) return;
        if (set(chunks, blocks, x, y, z, idOf(0))) {
            Vector3d c = new Vector3d(x + 0.5, y + 0.6, z + 0.5);
            sound(SOUND_CRACK, c, world);
            goldBurst(world, x, y, z, 0.9f);
        }
    }

    /** True if a pogo broke the ice here and it hasn't come back yet. */
    static boolean brokeHere(World world, int x, int y, int z) {
        return GONE_AT.containsKey(new Spot(world.getName(), x, y, z));
    }

    /** Forget everything we know about this world's spots inside the given list (arena deleted). */
    static void forget(String world, int x, int y, int z) {
        Spot s = new Spot(world, x, y, z);
        CRACKED_AT.remove(s);
        GONE_AT.remove(s);
    }

    private static boolean set(ChunkStore chunks, SectionReader blocks, int x, int y, int z, int id) {
        var section = blocks.sectionAt(x, y, z);
        if (section == null || !section.isValid()) return false;
        BlockType type = id == BlockType.EMPTY_ID ? BlockType.EMPTY : BlockType.getAssetMap().getAsset(id);
        if (type == null) return false;
        try {
            return BlockOperations.setBlock(chunks, section, x, y, z, id, type,
                RotationTuple.NONE_INDEX, FillerBlockUtil.NO_FILLER, SetBlockSettings.NO_DROP_ITEMS);
        } catch (RuntimeException ex) {
            System.out.println("[PogoJump] ice block change failed: " + ex);
            return false;
        }
    }

    /** World thread: repair cracked ice and respawn gone ice whose timers are up. */
    private static void runTimers(World world) {
        if (CRACKED_AT.isEmpty() && GONE_AT.isEmpty()) return;
        String name = world.getName();
        long now = System.nanoTime();
        ChunkStore chunks = world.getChunkStore();
        SectionReader blocks = new SectionReader(chunks);
        for (var e : CRACKED_AT.entrySet()) {
            Spot s = e.getKey();
            if (!s.world().equals(name)) continue;
            int seconds = PogoIceArena.settingsAt(name, s.x(), s.y(), s.z()).repair();
            if (seconds <= 0 || now - e.getValue() < seconds * 1_000_000_000L) continue;
            if (!blocks.hasStorageInMemory(s.x(), s.y(), s.z())) continue;
            int stage = stageOf(blocks.getBlock(s.x(), s.y(), s.z()));
            if (stage <= 0) { CRACKED_AT.remove(s); continue; }
            if (set(chunks, blocks, s.x(), s.y(), s.z(), idOf(stage - 1))) {
                if (stage - 1 == 0) CRACKED_AT.remove(s); else CRACKED_AT.put(s, now);
            }
        }
        for (var e : GONE_AT.entrySet()) {
            Spot s = e.getKey();
            if (!s.world().equals(name)) continue;
            PogoIceArena.Settings settings = PogoIceArena.settingsAt(name, s.x(), s.y(), s.z());
            int seconds = settings.respawn();
            if (seconds <= 0 || now - e.getValue() < seconds * 1_000_000_000L) continue;
            if (!blocks.hasStorageInMemory(s.x(), s.y(), s.z())) continue;
            if (blocks.getBlock(s.x(), s.y(), s.z()) != BlockType.EMPTY_ID) { GONE_AT.remove(s); continue; }  // something was built there
            if (occupied(world, s.x(), s.y(), s.z())) {
                // Someone's in the gap: try again in a second.
                GONE_AT.put(s, now - seconds * 1_000_000_000L + 1_000_000_000L);
                continue;
            }
            int stage = Math.max(0, Math.min(3, settings.respawnStage()));
            if (set(chunks, blocks, s.x(), s.y(), s.z(), idOf(stage))) {
                GONE_AT.remove(s);
                if (stage > 0) CRACKED_AT.put(s, now);
                Vector3d centre = new Vector3d(s.x() + 0.5, s.y() + 0.6, s.z() + 0.5);
                sound(SOUND_PLACE, centre, world);
                particles(PogoFx.PUFF, centre, 0.8f, ICE_WHITE, world);
            }
        }
    }

    /** Is any player's body in (or standing right in) this block? */
    private static boolean occupied(World world, int x, int y, int z) {
        Store<EntityStore> store = world.getEntityStore().getStore();
        for (PlayerRef p : Universe.get().getPlayers()) {
            Ref<EntityStore> ref = p.getReference();
            if (ref == null || !ref.isValid() || ref.getStore() != store) continue;
            TransformComponent t = store.getComponent(ref, TransformComponent.getComponentType());
            if (t == null) continue;
            Vector3d pos = t.getPosition();
            if (Math.abs(pos.x - (x + 0.5)) < 0.85 && Math.abs(pos.z - (z + 0.5)) < 0.85
                && pos.y > y - 2.0 && pos.y < y + 1.0) return true;
        }
        return false;
    }

    private static void sound(String id, Vector3d at, World world) {
        try {
            int index = SoundEvent.getAssetMap().getIndex(id);
            if (index >= 0) SoundUtil.playSoundEvent3d(index, SoundCategory.SFX, at, world.getEntityStore().getStore());
        } catch (RuntimeException ignored) { }
    }

    static void particles(String system, Vector3d at, float scale, Color color, World world) {
        try {
            var store = world.getEntityStore().getStore();
            var players = store.getResource(com.hypixel.hytale.server.core.modules.entity.EntityModule.get().getPlayerSpatialResourceType());
            java.util.List<Ref<EntityStore>> refs = com.hypixel.hytale.component.spatial.SpatialResource.getThreadLocalReferenceList();
            players.getSpatialStructure().collect(at, ParticleUtil.DEFAULT_PARTICLE_DISTANCE, refs);
            ParticleUtil.spawnParticleEffect(system, at, 0f, 0f, 0f, scale, color, refs, store);
        } catch (RuntimeException ex) {
            System.out.println("[PogoJump] ice particles " + system + " failed: " + ex);
        }
    }

    /** A pogo rider (or an ice arena player) standing still on ice cracks it every 2 s; also runs the timers. */
    public static final class StandTick extends EntityTickingSystem<EntityStore> {
        @Nonnull @Override public Query<EntityStore> getQuery() {
            return Query.and(Player.getComponentType(), TransformComponent.getComponentType());
        }

        @Override public void tick(float dt, int index, @Nonnull ArchetypeChunk<EntityStore> chunk,
                                   @Nonnull Store<EntityStore> store, @Nonnull CommandBuffer<EntityStore> commands) {
            World world = store.getExternalData().getWorld();
            long now = System.nanoTime();
            Long last = LAST_TIMER_RUN.get(world.getName());
            if (last == null || now - last > 250_000_000L) {
                LAST_TIMER_RUN.put(world.getName(), now);
                if (!CRACKED_AT.isEmpty() || !GONE_AT.isEmpty()) world.execute(() -> runTimers(world));
            }
            Player player = chunk.getComponent(index, Player.getComponentType());
            TransformComponent t = chunk.getComponent(index, TransformComponent.getComponentType());
            MovementStatesComponent ms = chunk.getComponent(index, MovementStatesComponent.getComponentType());
            if (player == null || t == null) return;
            UUID id = player.getUuid();
            var rideType = PogoRide.RIDE_TYPE;
            boolean riding = rideType != null && PogoRide.riding(chunk.getComponent(index, rideType));
            if (!riding && !PogoIceArena.isPlaying(id)) { STANDING.remove(id); return; }   // walkers never crack ice
            boolean grounded = ms != null && ms.getMovementStates() != null && ms.getMovementStates().onGround;
            Vector3d p = t.getPosition();
            int x = (int) Math.floor(p.x), y = (int) Math.floor(p.y - 0.05), z = (int) Math.floor(p.z);
            if (!grounded) { STANDING.remove(id); return; }
            SectionReader blocks = new SectionReader(world.getChunkStore());
            if (!blocks.hasStorageInMemory(x, y, z) || stageOf(blocks.getBlock(x, y, z)) < 0) {
                STANDING.remove(id);
                return;
            }
            long[] s = STANDING.get(id);
            if (s == null || s[0] != x || s[1] != y || s[2] != z) {
                STANDING.put(id, new long[] { x, y, z, now });
                return;
            }
            if (now - s[3] >= STAND_NANOS) {
                s[3] = now;
                world.execute(() -> crack(world, x, y, z, 1, false, false, id));
            }
        }
    }

    private static boolean protectedFrom(ArchetypeChunk<EntityStore> chunk, int index, BlockType type) {
        if (stageOf(type) < 0 && (type == null || !GOLD.equals(type.getId()))) return false;
        Player player = chunk.getComponent(index, Player.getComponentType());
        return player == null || player.getGameMode() != GameMode.Creative;   // creative can still build/edit arenas
    }

    /** 0.3.50: ice can't be mined in survival (only pogos break it). */
    public static final class NoMining extends EntityEventSystem<EntityStore, DamageBlockEvent> {
        public NoMining() { super(DamageBlockEvent.class); }
        @Nonnull @Override public Query<EntityStore> getQuery() { return Player.getComponentType(); }
        @Override public void handle(int index, @Nonnull ArchetypeChunk<EntityStore> chunk, @Nonnull Store<EntityStore> store,
                                     @Nonnull CommandBuffer<EntityStore> commands, @Nonnull DamageBlockEvent event) {
            if (protectedFrom(chunk, index, event.getBlockType())) event.setCancelled(true);
        }
    }

    public static final class NoBreaking extends EntityEventSystem<EntityStore, BreakBlockEvent> {
        public NoBreaking() { super(BreakBlockEvent.class); }
        @Nonnull @Override public Query<EntityStore> getQuery() { return Player.getComponentType(); }
        @Override public void handle(int index, @Nonnull ArchetypeChunk<EntityStore> chunk, @Nonnull Store<EntityStore> store,
                                     @Nonnull CommandBuffer<EntityStore> commands, @Nonnull BreakBlockEvent event) {
            if (protectedFrom(chunk, index, event.getBlockType())) event.setCancelled(true);
        }
    }
}
