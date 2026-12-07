package dev.moxinatdel.pogojump;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.RotationTuple;
import com.hypixel.hytale.server.core.universe.world.SetBlockSettings;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.accessor.SectionReader;
import com.hypixel.hytale.server.core.universe.world.chunk.BlockOperations;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.hypixel.hytale.server.core.util.FillerBlockUtil;
import org.joml.Vector3d;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * 0.3.32 snowman pogo: every bounce off the ground leaves a thin layer of snow (a small plus
 * shape around the foot) that melts MELT_SECONDS later. The snow block (PogoJump_SnowLayer) has
 * no collision, so it never changes the bounce. It only goes into empty space on top of a solid
 * block, and melting only removes it if it is still our snow (anything built there stays).
 * Bouncing on snow that is already there restarts its melt timer.
 */
final class PogoSnow {
    private PogoSnow() {}

    static final String SNOW_BLOCK = "PogoJump_SnowLayer";
    static final long MELT_SECONDS = 5;
    private static final int[][] PATCH = { {0, 0}, {1, 0}, {-1, 0}, {0, 1}, {0, -1} };

    private record Spot(World world, int x, int y, int z) {}
    /** Spot -> when it melts (nanoTime). */
    private static final Map<Spot, Long> MELT_AT = new ConcurrentHashMap<>();
    private static final ScheduledExecutorService TIMER = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "PogoJump-snow-melt");
        t.setDaemon(true);
        return t;
    });
    private static boolean warned;

    /** A snowman pogo bounced off the ground at these feet. The blocks are changed in a world task
     *  (not in the middle of the entity tick that calls this). */
    static void bounce(World world, Vector3d feet) {
        if (world == null || feet == null) return;
        Vector3d at = new Vector3d(feet);
        try { world.execute(() -> place(world, at)); }
        catch (RuntimeException ex) { PogoLog.log("[PogoJump] could not queue snow: " + ex); }
    }

    private static void place(World world, Vector3d feet) {
        if (PogoIceArena.insideAnyArena(world.getName(), feet)) return;   // 0.4.36: snow would hide the ice colours
        int id = BlockType.getAssetMap().getIndex(SNOW_BLOCK);
        BlockType snow = id < 0 ? null : BlockType.getAssetMap().getAsset(id);
        if (snow == null || id == BlockType.EMPTY_ID) {
            if (!warned) { warned = true; PogoLog.log("[PogoJump] snow block " + SNOW_BLOCK + " not found"); }
            return;
        }
        ChunkStore chunks = world.getChunkStore();
        SectionReader blocks = new SectionReader(chunks);
        int y = (int) Math.floor(feet.y + 0.05);   // the air block your foot stands in
        int fx = (int) Math.floor(feet.x), fz = (int) Math.floor(feet.z);
        long meltAt = System.nanoTime() + TimeUnit.SECONDS.toNanos(MELT_SECONDS);
        int placed = 0;
        for (int[] o : PATCH) {
            int x = fx + o[0], z = fz + o[1];
            if (!blocks.hasStorageInMemory(x, y, z) || !blocks.hasStorageInMemory(x, y - 1, z)) continue;
            int here = blocks.getBlock(x, y, z);
            if (here != BlockType.EMPTY_ID && here != id) continue;            // something is there
            if (!SpawnPogoInteraction.isSolid(blocks.getBlock(x, y - 1, z))) continue;   // nothing to lie on
            Spot spot = new Spot(world, x, y, z);
            if (here != id) {
                Ref<ChunkStore> section = blocks.sectionAt(x, y, z);
                if (section == null || !section.isValid()) continue;
                try {
                    if (!BlockOperations.setBlock(chunks, section, x, y, z, id, snow,
                        RotationTuple.NONE_INDEX, FillerBlockUtil.NO_FILLER, SetBlockSettings.NONE)) continue;
                } catch (RuntimeException ex) {
                    PogoLog.log("[PogoJump] could not place snow: " + ex);
                    continue;
                }
                placed++;
            }
            MELT_AT.put(spot, meltAt);
            TIMER.schedule(() -> melt(spot), MELT_SECONDS * 1000 + 50, TimeUnit.MILLISECONDS);
        }
        if (placed > 0) PogoLog.log("[PogoJump] snowman pogo left snow (" + placed + " blocks)");
    }

    private static void melt(Spot spot) {
        Long due = MELT_AT.get(spot);
        if (due == null) return;
        if (System.nanoTime() < due) return;   // bounced on again: a later timer melts it
        MELT_AT.remove(spot, due);
        try {
            spot.world().execute(() -> removeSnow(spot));
        } catch (RuntimeException ex) {
            PogoLog.log("[PogoJump] could not melt snow: " + ex);
        }
    }

    /** On the world thread: removes the snow at this spot if it's still our snow. */
    private static boolean removeSnow(Spot spot) {
        ChunkStore chunks = spot.world().getChunkStore();
        SectionReader blocks = new SectionReader(chunks);
        int id = BlockType.getAssetMap().getIndex(SNOW_BLOCK);
        if (!blocks.hasStorageInMemory(spot.x(), spot.y(), spot.z())) return false;
        if (blocks.getBlock(spot.x(), spot.y(), spot.z()) != id) return false;   // replaced: leave it
        Ref<ChunkStore> section = blocks.sectionAt(spot.x(), spot.y(), spot.z());
        if (section == null || !section.isValid()) return false;
        return BlockOperations.setBlock(chunks, section, spot.x(), spot.y(), spot.z(), BlockType.EMPTY_ID,
            BlockType.EMPTY, RotationTuple.NONE_INDEX, FillerBlockUtil.NO_FILLER,
            SetBlockSettings.NO_DROP_ITEMS);
    }

    /** 0.3.38: server/world shutting down: melt every snow patch now, while the world threads still
     *  take tasks (the 5 s timers would fire too late and leave the snow in the save). Waits up
     *  to 3 s per world. */
    static void meltAll() {
        if (MELT_AT.isEmpty()) return;
        java.util.Map<World, java.util.List<Spot>> byWorld = new java.util.HashMap<>();
        for (Spot s : MELT_AT.keySet()) byWorld.computeIfAbsent(s.world(), w -> new java.util.ArrayList<>()).add(s);
        MELT_AT.clear();   // any timers still pending now do nothing
        int melted = 0, failed = 0;
        for (var e : byWorld.entrySet()) {
            java.util.concurrent.CompletableFuture<Integer> done = new java.util.concurrent.CompletableFuture<>();
            try {
                e.getKey().execute(() -> {
                    int n = 0;
                    try { for (Spot s : e.getValue()) if (removeSnow(s)) n++; }
                    finally { done.complete(n); }
                });
                melted += done.get(3, TimeUnit.SECONDS);
            } catch (Exception ex) {
                failed += e.getValue().size();
                PogoLog.log("[PogoJump] could not melt snow on shutdown: " + ex);
            }
        }
        PogoLog.log("[PogoJump] shutdown: melted " + melted + " snow blocks"
            + (failed > 0 ? " (" + failed + " could not be reached)" : ""));
    }
}
