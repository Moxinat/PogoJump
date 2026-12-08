package dev.moxinatdel.pogojump;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.protocol.Color;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.RotationTuple;
import com.hypixel.hytale.server.core.universe.world.SetBlockSettings;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.accessor.SectionReader;
import com.hypixel.hytale.server.core.universe.world.chunk.BlockOperations;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.hypixel.hytale.server.core.util.FillerBlockUtil;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;

/**
 * 0.4.30: also the Present pogo's holiday decorations (Drops.HOLIDAY, 3 blocks apart).
 * 0.4.25 Santa pogo (and 0.4.27 Elf): a bounce off the ground drops one Christmas present (the game's small Christmas
 * chests, as our own PogoJump_Present_* blocks with no collision and nothing to open) on the ground
 * next to where you landed. It pops after LIFE_SECONDS. No new present within SPACING blocks of one
 * that's still there, so small hops don't pile them up. Only goes into empty space on top of a solid
 * block, never inside an ice arena, and popping only removes it if it's still our present.
 */
final class PogoPresents {
    private PogoPresents() {}

    /** 0.4.30: what a skin drops, and how far apart. */
    enum Drops {
        /** Santa, Elf: the game's small Christmas chests. */
        PRESENTS(5.0, "PogoJump_Present_Orange", "PogoJump_Present_Green", "PogoJump_Present_Red",
            "PogoJump_Present_RedDotted", "PogoJump_Present_White"),
        /** Present pogo: the game's Winter Holiday candy cane, winter roll and stocking (standing copies). */
        HOLIDAY(3.0, "PogoJump_Holiday_Cane", "PogoJump_Holiday_WinterRoll", "PogoJump_Holiday_Stocking"),
        /** 0.4.39 the Baubles drop: just the game's Winter Holiday bauble (standing copy, its 3 colours). */
        BAUBLES(3.0, "PogoJump_Holiday_Bauble"),
        /** 0.4.31 Tree pogo: the game's Winter Holiday bauble (standing copy, its 3 colours).
         *  0.4.32: and the presents too, half and half (the bauble is listed 5 times against the 5 presents).
         *  0.4.39: was BAUBLES; now the "Tree Gifts" drop. */
        TREE(3.0, "PogoJump_Holiday_Bauble", "PogoJump_Holiday_Bauble", "PogoJump_Holiday_Bauble",
            "PogoJump_Holiday_Bauble", "PogoJump_Holiday_Bauble",
            "PogoJump_Present_Orange", "PogoJump_Present_Green", "PogoJump_Present_Red",
            "PogoJump_Present_RedDotted", "PogoJump_Present_White");

        final double spacing;
        final String[] blocks;
        Drops(double spacing, String... blocks) { this.spacing = spacing; this.blocks = blocks; }
    }

    static final long LIFE_SECONDS = 5;
    private static final int[][] AROUND = { {1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1} };
    private static final Color CONFETTI = new Color((byte) 0xff, (byte) 0xe2, (byte) 0x8a);

    private record Spot(World world, int x, int y, int z, int blockId, Drops kind) {}
    /** Presents still standing -> when they pop (nanoTime). */
    private static final Map<Spot, Long> POP_AT = new ConcurrentHashMap<>();
    private static final ScheduledExecutorService TIMER = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "PogoJump-presents");
        t.setDaemon(true);
        return t;
    });
    private static boolean warned;

    /** A Santa pogo bounced off the ground at these feet. Blocks change in a world task, not mid-tick. */
    static void bounce(World world, Vector3d feet) { bounce(world, feet, Drops.PRESENTS, System.nanoTime()); }

    static void bounce(World world, Vector3d feet, Drops kind) { bounce(world, feet, kind, System.nanoTime()); }

    /** 0.4.48: soundAt = when the drop's clink should play (System.nanoTime), straight after the
     *  rider's landing sound. */
    static void bounce(World world, Vector3d feet, Drops kind, long soundAt) {
        if (world == null || feet == null || kind == null) return;
        Vector3d at = new Vector3d(feet);
        try { world.execute(() -> place(world, at, kind, soundAt)); }
        catch (RuntimeException ex) { PogoLog.log("[PogoJump] could not queue a present: " + ex); }
    }

    private static void place(World world, Vector3d feet, Drops kind, long soundAt) {
        for (Spot s : POP_AT.keySet())   // one at a time per area (per kind of drop)
            if (s.world() == world && s.kind() == kind
                && Math.hypot(Math.hypot(s.x() + 0.5 - feet.x, s.z() + 0.5 - feet.z), s.y() - feet.y) < kind.spacing) return;
        // 0.4.36: in ice arenas only the small drops (they can't hide a block's colour): no presents.
        String[] pool = kind.blocks;
        if (PogoIceArena.insideAnyArena(world.getName(), feet)) {
            pool = java.util.Arrays.stream(kind.blocks).filter(b -> !b.startsWith("PogoJump_Present_")).toArray(String[]::new);
            if (pool.length == 0) return;
        }
        String name = pool[ThreadLocalRandom.current().nextInt(pool.length)];
        int id = BlockType.getAssetMap().getIndex(name);
        BlockType present = id < 0 ? null : BlockType.getAssetMap().getAsset(id);
        if (present == null || id == BlockType.EMPTY_ID) {
            if (!warned) { warned = true; PogoLog.log("[PogoJump] drop block " + name + " not found"); }
            return;
        }
        ChunkStore chunks = world.getChunkStore();
        SectionReader blocks = new SectionReader(chunks);
        int y = (int) Math.floor(feet.y + 0.05);   // the air block your foot stands in
        int fx = (int) Math.floor(feet.x), fz = (int) Math.floor(feet.z);
        List<int[]> around = new ArrayList<>(List.of(AROUND));
        Collections.shuffle(around);
        for (int[] o : around) {   // next to you, not under you
            int x = fx + o[0], z = fz + o[1];
            if (!blocks.hasStorageInMemory(x, y, z) || !blocks.hasStorageInMemory(x, y - 1, z)) continue;
            if (blocks.getBlock(x, y, z) != BlockType.EMPTY_ID) continue;                 // something is there
            if (!SpawnPogoInteraction.isSolid(blocks.getBlock(x, y - 1, z))) continue;   // nothing to stand on
            Ref<ChunkStore> section = blocks.sectionAt(x, y, z);
            if (section == null || !section.isValid()) continue;
            int rotation = RotationTuple.NONE_INDEX;
            try {
                if (!BlockOperations.setBlock(chunks, section, x, y, z, id, present,
                    rotation, FillerBlockUtil.NO_FILLER, SetBlockSettings.NONE)) continue;
            } catch (RuntimeException ex) {
                PogoLog.log("[PogoJump] could not place a present: " + ex);
                return;
            }
            // 0.4.42: a glass cling for a bauble. 0.4.45: a box sound for a present (Santa, Elf, Tree);
            // candy canes / winter rolls / stockings are silent again (the coin drop is a shop sound now)
            String clink = name.contains("Bauble") ? "SFX_PogoJump_Drop_Bauble"
                : name.startsWith("PogoJump_Present_") ? "SFX_PogoJump_Drop_Present" : null;
            if (clink != null) {
                Vector3d at = new Vector3d(x + 0.5, y + 0.2, z + 0.5);
                // 0.4.48: straight after the landing sound's thump (0.4.47 waited a fixed 0.4 s: too long)
                long waitMs = Math.max(0, (soundAt - System.nanoTime()) / 1_000_000L);
                if (waitMs <= 5) PogoSounds.at(clink, at, world.getEntityStore().getStore());
                else TIMER.schedule(() -> world.execute(() -> PogoSounds.at(clink, at, world.getEntityStore().getStore())),
                    waitMs, TimeUnit.MILLISECONDS);
            }
            Spot spot = new Spot(world, x, y, z, id, kind);
            POP_AT.put(spot, System.nanoTime() + TimeUnit.SECONDS.toNanos(LIFE_SECONDS));
            TIMER.schedule(() -> pop(spot), LIFE_SECONDS * 1000 + 50, TimeUnit.MILLISECONDS);
            return;   // one per bounce
        }
    }

    private static void pop(Spot spot) {
        if (POP_AT.remove(spot) == null) return;
        try {
            spot.world().execute(() -> {
                if (remove(spot))
                    PogoIce.particles("Block_Break_Wood", new Vector3d(spot.x() + 0.5, spot.y() + 0.4, spot.z() + 0.5), 0.8f, CONFETTI, spot.world());
            });
        } catch (RuntimeException ex) {
            PogoLog.log("[PogoJump] could not pop a present: " + ex);
        }
    }

    /** On the world thread: removes the present at this spot if it's still ours. */
    private static boolean remove(Spot spot) {
        ChunkStore chunks = spot.world().getChunkStore();
        SectionReader blocks = new SectionReader(chunks);
        if (!blocks.hasStorageInMemory(spot.x(), spot.y(), spot.z())) return false;
        if (blocks.getBlock(spot.x(), spot.y(), spot.z()) != spot.blockId()) return false;   // replaced: leave it
        Ref<ChunkStore> section = blocks.sectionAt(spot.x(), spot.y(), spot.z());
        if (section == null || !section.isValid()) return false;
        return BlockOperations.setBlock(chunks, section, spot.x(), spot.y(), spot.z(), BlockType.EMPTY_ID,
            BlockType.EMPTY, RotationTuple.NONE_INDEX, FillerBlockUtil.NO_FILLER, SetBlockSettings.NO_DROP_ITEMS);
    }

    /** 0.4.36 world thread: the ice under this spot broke: a drop standing here goes with it. */
    static void clearAt(World world, int x, int y, int z) {
        for (Spot s : POP_AT.keySet()) {
            if (s.world() != world || s.x() != x || s.y() != y || s.z() != z) continue;
            if (POP_AT.remove(s) != null) remove(s);
        }
    }

    /** Server shutting down: remove every present now, so none are left in the save. Waits up to 3 s per world. */
    static void removeAll() {
        if (POP_AT.isEmpty()) return;
        Map<World, List<Spot>> byWorld = new java.util.HashMap<>();
        for (Spot s : POP_AT.keySet()) byWorld.computeIfAbsent(s.world(), w -> new ArrayList<>()).add(s);
        POP_AT.clear();
        int removed = 0;
        for (var e : byWorld.entrySet()) {
            java.util.concurrent.CompletableFuture<Integer> done = new java.util.concurrent.CompletableFuture<>();
            try {
                e.getKey().execute(() -> {
                    int n = 0;
                    try { for (Spot s : e.getValue()) if (remove(s)) n++; }
                    finally { done.complete(n); }
                });
                removed += done.get(3, TimeUnit.SECONDS);
            } catch (Exception ex) {
                PogoLog.log("[PogoJump] could not remove presents on shutdown: " + ex);
            }
        }
        PogoLog.log("[PogoJump] shutdown: removed " + removed + " presents and decorations");
    }
}
