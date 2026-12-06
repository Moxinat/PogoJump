package dev.moxinatdel.pogojump;

import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.tick.EntityTickingSystem;
import com.hypixel.hytale.math.vector.Rotation3f;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.command.system.CommandContext;
import com.hypixel.hytale.server.core.command.system.arguments.system.DefaultArg;
import com.hypixel.hytale.server.core.command.system.arguments.system.RequiredArg;
import com.hypixel.hytale.server.core.command.system.arguments.types.ArgTypes;
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractCommandCollection;
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractPlayerCommand;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.modules.entity.teleport.Teleport;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.accessor.SectionReader;
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.core.util.EventTitleUtil;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import org.joml.Vector3d;

import javax.annotation.Nonnull;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 0.3.50: named ice arenas (pogo spleef), as planned in the design chat.
 *
 *   /pogoice create <name> <radius>          scan around you once and save every ice block's position
 *   /pogoice rescan <name>                   scan again after editing (keeps ice that pogos broke)
 *   /pogoice reset <name>                    every saved ice block back to full, instantly
 *   /pogoice losey <name> <y>                fall below this height and you're out
 *   /pogoice spectator <name>                this arena's own teleport spot (where you stand)
 *   /pogoice repair <name> <secs>            cracked ice heals 1 stage per N s left alone (0 = off)
 *   /pogoice respawn <name> <secs> [stage]   gone ice comes back after N s (full/green/yellow/red; 0 = off)
 *   /pogoice start <name> [secs] / stop <name>
 *   /pogoice info <name> / list / delete <name>
 *   /pogosetspectatorteleport                where knocked-out players go (where you stand), for every arena
 *
 * Use the name "default" with repair / respawn for ice outside any arena (lobby decoration).
 * Knocked out: off the pogo (it goes back in your inventory) and teleported to the spectator spot.
 */
final class PogoIceArena {
    private PogoIceArena() { }

    static final int DEFAULT_SECONDS = 120;
    static final int MAX_RADIUS = 160;
    static final String DEFAULT_NAME = "default";

    /** Timers for a group of ice. */
    record Settings(int repair, int respawn, int respawnStage) {}

    static final class Arena {
        final String name;
        String world;
        int cx, cy, cz, radius;
        Integer loseY;                 // null = 1 below the lowest ice layer
        double[] spectator;            // x, y, z, yaw; null = the server-wide spot
        volatile Settings settings = new Settings(0, 0, 0);   // arenas: no timers until set
        final List<int[]> spots = new ArrayList<>();
        int minX, maxX, minZ, maxZ, lowY, highY;
        // running game (0.3.64: countdown, points, knockouts, wall, delayed out-teleport)
        volatile boolean running;
        long goAt, endAt, resultsUntil;
        int lastAnnounced, lastCountdown, startedWith;
        String resultTitle = "", resultSub = "";
        final Set<UUID> alive = ConcurrentHashMap.newKeySet();
        final Map<UUID, Ref<EntityStore>> players = new ConcurrentHashMap<>();
        final Map<UUID, String> names = new ConcurrentHashMap<>();
        final Map<UUID, Integer> points = new ConcurrentHashMap<>(), kos = new ConcurrentHashMap<>(),
            iceBroken = new ConcurrentHashMap<>(), stomps = new ConcurrentHashMap<>();
        final Map<UUID, Hole> lastHole = new ConcurrentHashMap<>();
        final Map<UUID, Long> outTeleportAt = new ConcurrentHashMap<>();
        final List<UUID> outOrder = new java.util.concurrent.CopyOnWriteArrayList<>();
        final Map<String, Long> stompPaid = new ConcurrentHashMap<>();
        // 0.3.66 golden ice: one appears every GOLD_EVERY, gone again after GOLD_LASTS
        volatile int[] goldSpot;
        long nextGoldAt, goldUntil;
        final Map<UUID, Integer> golds = new ConcurrentHashMap<>();
        // 0.3.68: off the pogo (wipeout / dismount) -> 5 s to get back on
        final Map<UUID, Long> offPogoSince = new ConcurrentHashMap<>();
        final Map<UUID, Integer> offPogoShown = new ConcurrentHashMap<>();
        final Map<UUID, Long> shimmerAt = new ConcurrentHashMap<>();
        final Set<UUID> lostPogo = ConcurrentHashMap.newKeySet();   // 0.3.71: out off their pogo -> gets one back

        boolean live() { return running && System.nanoTime() >= goAt; }
        void add(Map<UUID, Integer> m, UUID id, int n) { m.merge(id, n, Integer::sum); }

        Arena(String name) { this.name = name; }

        void bounds() {
            minX = minZ = lowY = Integer.MAX_VALUE;
            maxX = maxZ = highY = Integer.MIN_VALUE;
            for (int[] s : spots) {
                minX = Math.min(minX, s[0]); maxX = Math.max(maxX, s[0]);
                lowY = Math.min(lowY, s[1]); highY = Math.max(highY, s[1]);
                minZ = Math.min(minZ, s[2]); maxZ = Math.max(maxZ, s[2]);
            }
            if (spots.isEmpty()) { minX = maxX = cx; minZ = maxZ = cz; lowY = highY = cy; }
        }

        int loseHeight() { return loseY != null ? loseY : lowY - 1; }

        boolean contains(Vector3d p, double below, double above) {
            return !spots.isEmpty() && p.x >= minX && p.x < maxX + 1 && p.z >= minZ && p.z < maxZ + 1
                && p.y >= lowY - below && p.y <= highY + above;
        }
    }

    /** Who broke the ice under a player, and when (for knockout credit). */
    record Hole(UUID by, long at) {}

    /** 0.3.64 arena points. */
    static final int PTS_ICE = 1, PTS_STOMP = 2, PTS_KO = 5, PTS_SURVIVE = 10, PTS_GOLD = 5;
    static final long GOLD_EVERY_NANOS = 15_000_000_000L, GOLD_LASTS_NANOS = 10_000_000_000L;
    static final long OFF_POGO_NANOS = 5_000_000_000L;   // 0.3.68
    private static final com.hypixel.hytale.protocol.Color FIELD = new com.hypixel.hytale.protocol.Color((byte) 0x9f, (byte) 0xe3, (byte) 0xf7);
    static final long COUNTDOWN_NANOS = 5_000_000_000L;
    static final long OUT_TELEPORT_DELAY_NANOS = 1_000_000_000L;
    static final long KO_CREDIT_NANOS = 15_000_000_000L;
    static final long STOMP_POINT_COOLDOWN_NANOS = 3_000_000_000L;
    static final long RESULTS_NANOS = 10_000_000_000L;

    private static Path file;
    private static final Map<String, Arena> ARENAS = new LinkedHashMap<>();
    /** world name -> packed position -> arena, for the timers. */
    private static volatile Map<String, Map<Long, Arena>> INDEX = Map.of();
    static volatile Settings defaults = new Settings(10, 60, 0);   // lobby ice heals and comes back
    private static String spectatorWorld;
    private static double[] spectatorSpot;   // x, y, z, yaw

    static long key(int x, int y, int z) {
        return (((long) x & 0x3FFFFFFL) << 38) | (((long) z & 0x3FFFFFFL) << 12) | (y & 0xFFFL);
    }

    static Settings settingsAt(String world, int x, int y, int z) {
        Map<Long, Arena> spots = INDEX.get(world);
        Arena a = spots == null ? null : spots.get(key(x, y, z));
        return a != null ? a.settings : defaults;
    }

    private static Arena arenaAt(String world, int x, int y, int z) {
        Map<Long, Arena> spots = INDEX.get(world);
        return spots == null ? null : spots.get(key(x, y, z));
    }

    /** 0.3.65: arena ice only cracks while that arena's game is live (after GO, before the end). */
    static boolean frozen(String world, int x, int y, int z) {
        Arena a = arenaAt(world, x, y, z);
        return a != null && !a.live();
    }

    /** World thread: a pogo broke this ice block. Points for the breaker, and anyone standing on it
     *  remembers who opened the hole (credit if they then fall through). */
    static void onIceBroken(World world, int x, int y, int z, UUID by) {
        Arena a = arenaAt(world.getName(), x, y, z);
        if (a == null || !a.live()) return;
        long now = System.nanoTime();
        if (by != null && a.alive.contains(by)) { a.add(a.points, by, PTS_ICE); a.add(a.iceBroken, by, 1); }
        Store<EntityStore> store = world.getEntityStore().getStore();
        for (UUID id : a.alive) {
            Ref<EntityStore> ref = a.players.get(id);
            if (ref == null || !ref.isValid() || ref.getStore() != store) continue;
            TransformComponent t = store.getComponent(ref, TransformComponent.getComponentType());
            if (t == null) continue;
            Vector3d p = t.getPosition();
            if (Math.abs(p.x - (x + 0.5)) < 1.4 && Math.abs(p.z - (z + 0.5)) < 1.4 && p.y > y - 1 && p.y < y + 4)
                a.lastHole.put(id, new Hole(by, now));
        }
    }

    /** 0.3.66 world thread: a pogo landed on golden ice. Points and the coin sound for the grabber.
     *  Returns true if it was this game's live golden block. */
    static boolean collectGold(World world, int x, int y, int z, UUID by) {
        Arena a = arenaAt(world.getName(), x, y, z);
        int[] g = a == null ? null : a.goldSpot;
        if (a == null || !a.live() || g == null || g[0] != x || g[1] != y || g[2] != z) return false;
        a.goldSpot = null;
        if (by != null && a.alive.contains(by)) {
            a.add(a.points, by, PTS_GOLD);
            a.add(a.golds, by, 1);
            PlayerRef p = Universe.get().getPlayer(by);
            if (p != null) PogoSounds.coin(p);
            tell(a, name(a, by) + " grabbed the golden ice! (+" + PTS_GOLD + ")");
        }
        return true;
    }

    /** 0.3.66: spawn golden ice on schedule, and take it away when its time is up. Any tick, world thread via execute. */
    private static void goldTick(Arena a, World world, long now) {
        int[] g = a.goldSpot;
        if (g != null && now >= a.goldUntil) {
            a.goldSpot = null;
            world.execute(() -> PogoIce.unGold(world, g[0], g[1], g[2]));
            return;
        }
        if (g != null || now < a.nextGoldAt || a.spots.isEmpty()) return;
        a.nextGoldAt = now + GOLD_EVERY_NANOS;
        a.goldUntil = now + GOLD_LASTS_NANOS;
        a.goldSpot = new int[] { Integer.MIN_VALUE, 0, 0 };   // reserved until the block is placed
        world.execute(() -> {
            java.util.concurrent.ThreadLocalRandom r = java.util.concurrent.ThreadLocalRandom.current();
            for (int tries = 0; tries < 60; tries++) {
                int[] s = a.spots.get(r.nextInt(a.spots.size()));
                if (PogoIce.makeGold(world, s[0], s[1], s[2])) {
                    a.goldSpot = s;
                    tell(a, "A golden ice block appeared! Land on it for +" + PTS_GOLD + " (10 s).");
                    return;
                }
            }
            a.goldSpot = null;   // nowhere free this time; try again next round
        });
    }

    /** 0.3.64: a rider landed on another arena player's head and launched them. */
    static void onPlayerStomp(UUID by, UUID target) {
        if (by == null || target == null || by.equals(target)) return;
        long now = System.nanoTime();
        for (Arena a : arenas()) {
            if (!a.live() || !a.alive.contains(by) || !a.alive.contains(target)) continue;
            String pair = by + ">" + target;
            Long last = a.stompPaid.get(pair);
            if (last != null && now - last < STOMP_POINT_COOLDOWN_NANOS) return;
            a.stompPaid.put(pair, now);
            a.add(a.points, by, PTS_STOMP);
            a.add(a.stomps, by, 1);
            a.lastHole.put(target, new Hole(by, now));   // launched off the ice and fell? that's a KO too
            return;
        }
    }

    static boolean isPlaying(UUID id) {
        for (Arena a : arenas()) if (a.running && a.alive.contains(id)) return true;
        return false;
    }

    private static volatile List<Arena> SNAPSHOT = List.of();
    private static List<Arena> arenas() { return SNAPSHOT; }

    private static synchronized void reindex() {
        Map<String, Map<Long, Arena>> index = new HashMap<>();
        for (Arena a : ARENAS.values()) {
            Map<Long, Arena> m = index.computeIfAbsent(a.world, w -> new HashMap<>());
            for (int[] s : a.spots) m.put(key(s[0], s[1], s[2]), a);
        }
        INDEX = index;
        SNAPSHOT = List.copyOf(ARENAS.values());
    }

    // ---------------------------------------------------------------- saving

    static synchronized void init(Path dataDirectory) {
        if (dataDirectory == null) return;
        file = dataDirectory.resolve("ice_arenas.txt");
        ARENAS.clear();
        try {
            if (Files.exists(file)) {
                Arena a = null;
                for (String raw : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                    String line = raw.trim();
                    String[] p = line.split("\\s+");
                    if (p.length == 0 || p[0].isEmpty()) continue;
                    switch (p[0]) {
                        case "default" -> defaults = new Settings(i(p[1]), i(p[2]), i(p[3]));
                        case "spectatorspot" -> { spectatorWorld = p[1]; spectatorSpot = doubles(p, 2); }
                        case "arena" -> { a = new Arena(p[1]); ARENAS.put(p[1], a); }
                        case "world" -> { if (a != null) a.world = line.substring(6); }
                        case "centre" -> { if (a != null) { a.cx = i(p[1]); a.cy = i(p[2]); a.cz = i(p[3]); a.radius = i(p[4]); } }
                        case "losey" -> { if (a != null) a.loseY = i(p[1]); }
                        case "spectator" -> { if (a != null) a.spectator = doubles(p, 1); }
                        case "timers" -> { if (a != null) a.settings = new Settings(i(p[1]), i(p[2]), i(p[3])); }
                        case "ice" -> { if (a != null) a.spots.add(new int[] { i(p[1]), i(p[2]), i(p[3]) }); }
                        default -> { }
                    }
                }
            } else {
                importOldArena(dataDirectory.resolve("ice_arena.txt"));
            }
            for (Arena a : ARENAS.values()) a.bounds();
            reindex();
            System.out.println("[PogoJump] ice arenas loaded: " + ARENAS.size() + ", default timers " + defaults);
        } catch (IOException | RuntimeException ex) {
            System.out.println("[PogoJump] could not read " + file + ": " + ex);
        }
    }

    /** 0.3.49 had one unnamed arena; bring it over as "arena". */
    private static void importOldArena(Path old) throws IOException {
        if (!Files.exists(old)) return;
        Arena a = new Arena("arena");
        for (String raw : Files.readAllLines(old, StandardCharsets.UTF_8)) {
            String[] p = raw.trim().split("\\s+");
            if (p.length == 0) continue;
            if (p[0].equals("world")) a.world = raw.trim().substring(6);
            else if (p[0].equals("heal")) a.settings = new Settings(i(p[1]), 0, 0);
            else if (p[0].equals("ice")) a.spots.add(new int[] { i(p[1]), i(p[2]), i(p[3]) });
        }
        if (a.world == null || a.spots.isEmpty()) return;
        a.bounds();
        a.cx = (a.minX + a.maxX) / 2; a.cy = a.lowY; a.cz = (a.minZ + a.maxZ) / 2;
        a.radius = Math.max(a.maxX - a.minX, a.maxZ - a.minZ) / 2 + 1;
        ARENAS.put(a.name, a);
        save();
        System.out.println("[PogoJump] imported the 0.3.49 ice arena as \"arena\"");
    }

    private static int i(String s) { return Integer.parseInt(s); }
    private static double[] doubles(String[] p, int from) {
        double[] d = new double[4];
        for (int k = 0; k < 4 && from + k < p.length; k++) d[k] = Double.parseDouble(p[from + k]);
        return d;
    }
    private static String fmt(double[] d) { return String.format(Locale.ROOT, "%.2f %.2f %.2f %.3f", d[0], d[1], d[2], d[3]); }

    private static synchronized void save() {
        if (file == null) return;
        StringBuilder out = new StringBuilder();
        out.append("default ").append(defaults.repair()).append(' ').append(defaults.respawn()).append(' ').append(defaults.respawnStage()).append('\n');
        if (spectatorSpot != null) out.append("spectatorspot ").append(spectatorWorld).append(' ').append(fmt(spectatorSpot)).append('\n');
        for (Arena a : ARENAS.values()) {
            out.append("arena ").append(a.name).append('\n');
            out.append("world ").append(a.world).append('\n');
            out.append("centre ").append(a.cx).append(' ').append(a.cy).append(' ').append(a.cz).append(' ').append(a.radius).append('\n');
            if (a.loseY != null) out.append("losey ").append(a.loseY).append('\n');
            if (a.spectator != null) out.append("spectator ").append(fmt(a.spectator)).append('\n');
            Settings s = a.settings;
            out.append("timers ").append(s.repair()).append(' ').append(s.respawn()).append(' ').append(s.respawnStage()).append('\n');
            for (int[] p : a.spots) out.append("ice ").append(p[0]).append(' ').append(p[1]).append(' ').append(p[2]).append('\n');
        }
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, out.toString(), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            System.out.println("[PogoJump] could not write " + file + ": " + ex);
        }
    }

    // ---------------------------------------------------------------- arena helpers

    private static void say(PlayerRef player, String text) { player.sendMessage(Message.raw("[Ice Arena] " + text)); }

    private static synchronized Arena find(String name) {
        return name == null ? null : ARENAS.get(name.toLowerCase(Locale.ROOT));
    }

    private static Arena need(PlayerRef player, String name) {
        Arena a = find(name);
        if (a == null) say(player, "No arena called \"" + name + "\". /pogoice list shows them, /pogoice create <name> <radius> makes one.");
        return a;
    }

    private static World worldOf(Arena a) {
        try { return Universe.get().getWorld(a.world); } catch (RuntimeException ex) { return null; }
    }

    /** Where knocked-out players go: the arena's own spot, else the server-wide one, else just off the arena's edge. */
    private static double[] spectatorFor(Arena a) {
        if (a.spectator != null) return a.spectator;
        if (spectatorSpot != null && a.world.equals(spectatorWorld)) return spectatorSpot;
        return new double[] { a.maxX + 4.5, a.highY + 4, (a.minZ + a.maxZ) / 2.0 + 0.5, (float) (Math.PI / 2) };
    }

    /** World thread: every saved spot back to full ice. */
    private static int resetNow(Arena a, World world) {
        int ok = 0;
        for (int[] s : a.spots) if (PogoIce.restore(world, s[0], s[1], s[2], 0)) ok++;
        return ok;
    }

    record Scan(List<int[]> found, int unloadedSections, int sectionsRead) {}

    /** World thread: find every ice block within radius of the centre. Sections whose palette has
     *  no ice are skipped without reading a single block, so a big radius is cheap. */
    private static Scan scan(World world, int cx, int cy, int cz, int r) {
        SectionReader blocks = new SectionReader(world.getChunkStore());
        IntArrayList ice = new IntArrayList();
        for (int s = 0; s < PogoIce.STAGES.length; s++) ice.add(PogoIce.idOf(s));
        List<int[]> found = new ArrayList<>();
        int unloaded = 0, read = 0;
        int y0 = Math.max(0, cy - r), y1 = Math.min(319, cy + r);
        for (int sx = Math.floorDiv(cx - r, 32); sx <= Math.floorDiv(cx + r, 32); sx++)
            for (int sz = Math.floorDiv(cz - r, 32); sz <= Math.floorDiv(cz + r, 32); sz++)
                for (int sy = y0 >> 5; sy <= y1 >> 5; sy++) {
                    int bx = sx * 32, by = sy * 32, bz = sz * 32;
                    if (!blocks.hasStorageInMemory(bx, by, bz)) { unloaded++; continue; }
                    try {
                        Ref<ChunkStore> section = blocks.sectionAt(bx, by, bz);
                        if (section == null || !section.isValid()) { unloaded++; continue; }
                        BlockSection bs = section.getStore().getComponent(section, BlockSection.getComponentType());
                        if (bs != null && !bs.containsAny(ice)) continue;
                    } catch (RuntimeException ignored) { /* no palette: read the blocks */ }
                    read++;
                    for (int x = Math.max(bx, cx - r); x <= Math.min(bx + 31, cx + r); x++)
                        for (int y = Math.max(by, y0); y <= Math.min(by + 31, y1); y++)
                            for (int z = Math.max(bz, cz - r); z <= Math.min(bz + 31, cz + r); z++)
                                if (PogoIce.stageOf(blocks.getBlock(x, y, z)) >= 0) found.add(new int[] { x, y, z });
                }
        return new Scan(found, unloaded, read);
    }

    private static String layers(Arena a) {
        java.util.TreeSet<Integer> ys = new java.util.TreeSet<>();
        for (int[] s : a.spots) ys.add(s[1]);
        return ys.size() + " layer(s)" + (ys.isEmpty() ? "" : " (y " + ys.first() + " to " + ys.last() + ")");
    }

    // ---------------------------------------------------------------- game

    private static PlayerRef refOf(Ref<EntityStore> ref) {
        return ref == null || !ref.isValid() ? null : ref.getStore().getComponent(ref, PlayerRef.getComponentType());
    }

    private static void titleTo(Arena a, String title, String sub, boolean major) {
        titleTo(a, title, sub, major, 3.0f);
    }

    /** 0.3.65: titles queue up on the client, so each one sets its own short duration, and the one
     *  still showing is cleared first (the countdown was taking ~5 s per number). */
    private static void titleTo(Arena a, String title, String sub, boolean major, float seconds) {
        for (Ref<EntityStore> ref : a.players.values()) {
            PlayerRef p = refOf(ref);
            if (p == null) continue;
            try {
                EventTitleUtil.hideEventTitleFromPlayer(p, 0f);
                EventTitleUtil.showEventTitleToPlayer(p, Message.raw(title), Message.raw(sub), major, null,
                    seconds, 0.05f, Math.min(0.3f, seconds * 0.2f));
            } catch (RuntimeException ignored) { }
        }
    }

    private static void tell(Arena a, String text) {
        for (Ref<EntityStore> ref : a.players.values()) {
            PlayerRef p = refOf(ref);
            if (p != null) say(p, text);
        }
    }

    private static String name(Arena a, UUID id) { return a.names.getOrDefault(id, "?"); }

    /** Standings: survivors first, then by points, then knockouts, then who lasted longer. */
    static List<UUID> standings(Arena a) {
        List<UUID> all = new ArrayList<>(a.players.keySet());
        all.sort((x, y) -> {
            int c = Boolean.compare(a.alive.contains(y), a.alive.contains(x));
            if (c == 0) c = Integer.compare(a.points.getOrDefault(y, 0), a.points.getOrDefault(x, 0));
            if (c == 0) c = Integer.compare(a.kos.getOrDefault(y, 0), a.kos.getOrDefault(x, 0));
            if (c == 0) c = Integer.compare(a.outOrder.indexOf(y), a.outOrder.indexOf(x));
            return c;
        });
        return all;
    }

    private static void end(Arena a, World world, String reason) {
        if (!a.running) return;
        a.running = false;
        a.goldSpot = null;   // the reset 3 s later turns it back into ice
        for (UUID id : a.alive) a.add(a.points, id, PTS_SURVIVE);
        List<UUID> order = standings(a);
        List<String> winners = new ArrayList<>();
        if (!order.isEmpty() && (a.alive.contains(order.get(0)) || a.startedWith > 1)) {
            UUID top = order.get(0);
            for (UUID id : order) {
                if (a.alive.contains(id) == a.alive.contains(top)
                    && a.points.getOrDefault(id, 0).equals(a.points.getOrDefault(top, 0))) winners.add(name(a, id));
            }
        }
        String title = winners.isEmpty() ? "NO WINNER" : winners.size() == 1 ? winners.get(0) + " WINS!" : "TIE!";
        String sub = winners.size() > 1 ? String.join(" & ", winners)
            : winners.isEmpty() ? reason : a.points.getOrDefault(order.get(0), 0) + " points - " + reason;
        a.resultTitle = title;
        a.resultSub = sub;
        a.resultsUntil = System.nanoTime() + RESULTS_NANOS;
        titleTo(a, title, sub, true, 4.0f);
        tell(a, "Game over (" + reason + ") - " + title);
        int rank = 1;
        for (UUID id : order) {
            tell(a, rank++ + ". " + name(a, id) + " - " + a.points.getOrDefault(id, 0) + " pts ("
                + (a.alive.contains(id) ? "survived" : "out") + ", " + a.kos.getOrDefault(id, 0) + " KO, "
                + a.stomps.getOrDefault(id, 0) + " stomps, " + a.iceBroken.getOrDefault(id, 0) + " ice, "
                + a.golds.getOrDefault(id, 0) + " gold)");
        }
        tell(a, "Arena resets in 3 s.");
        System.out.println("[PogoJump] ice arena " + a.name + " game over: " + title + " (" + reason + ")");
        new Thread(() -> {
            try { Thread.sleep(3000); } catch (InterruptedException ignored) { }
            try { world.execute(() -> resetNow(a, world)); } catch (RuntimeException ignored) { }
        }, "PogoJump-ice-reset").start();
    }

    /** Fell below the floor: out now (title, credit), teleported out a second later. */
    private static void knockOut(Arena a, World world, UUID id, PlayerRef playerRef) {
        knockOut(a, world, id, playerRef, "fell through", "You fell through the ice");
    }

    private static void knockOut(Arena a, World world, UUID id, PlayerRef playerRef, String how, String subtitle) {
        long now = System.nanoTime();
        a.alive.remove(id);
        a.outOrder.add(id);
        a.outTeleportAt.put(id, now + OUT_TELEPORT_DELAY_NANOS);
        String who = name(a, id);
        Hole hole = a.lastHole.get(id);
        if (hole != null && hole.by() != null && !hole.by().equals(id) && now - hole.at() < KO_CREDIT_NANOS
            && a.players.containsKey(hole.by())) {
            a.add(a.kos, hole.by(), 1);
            a.add(a.points, hole.by(), PTS_KO);
            tell(a, name(a, hole.by()) + " knocked out " + who + "! (+" + PTS_KO + ") " + a.alive.size() + " left.");
        } else {
            tell(a, who + " " + how + "! " + a.alive.size() + " left.");
        }
        if (playerRef != null) {
            try {
                EventTitleUtil.hideEventTitleFromPlayer(playerRef, 0f);
                EventTitleUtil.showEventTitleToPlayer(playerRef, Message.raw("OUT!"),
                    Message.raw(subtitle), true, null, 2.0f, 0.05f, 0.3f);
            } catch (RuntimeException ignored) { }
        }
        System.out.println("[PogoJump] ice arena " + a.name + ": " + who + " out (" + a.alive.size() + " left)");
        if (a.alive.isEmpty() || (a.startedWith > 1 && a.alive.size() <= 1))
            end(a, world, a.alive.isEmpty() ? "everyone fell" : "last one standing");
    }

    /** The invisible wall (world bottom to top): one block outside the arena's ice on every side. */
    private static boolean insideWall(Arena a, Vector3d p) {
        return p.x > a.minX - 1 && p.x < a.maxX + 2 && p.z > a.minZ - 1 && p.z < a.maxZ + 2;
    }

    private static Vector3d clampInside(Arena a, Vector3d p) {
        return new Vector3d(Math.max(a.minX - 0.5, Math.min(a.maxX + 1.5, p.x)), p.y,
            Math.max(a.minZ - 0.5, Math.min(a.maxZ + 1.5, p.z)));
    }

    private static Vector3d pushOutside(Arena a, Vector3d p) {
        double w = p.x - (a.minX - 1), e = (a.maxX + 2) - p.x, n = p.z - (a.minZ - 1), s = (a.maxZ + 2) - p.z;
        double m = Math.min(Math.min(w, e), Math.min(n, s));
        if (m == w) return new Vector3d(a.minX - 1.6, p.y, p.z);
        if (m == e) return new Vector3d(a.maxX + 2.6, p.y, p.z);
        if (m == n) return new Vector3d(p.x, p.y, a.minZ - 1.6);
        return new Vector3d(p.x, p.y, a.maxZ + 2.6);
    }

    private static void wallTeleport(Ref<EntityStore> ref, Vector3d to, TransformComponent t,
                                     ArchetypeChunk<EntityStore> chunk, int index, CommandBuffer<EntityStore> commands) {
        if (commands.getComponent(ref, Teleport.getComponentType()) != null) return;   // one already on its way
        ripple(commands.getExternalData().getWorld(), t.getPosition(), to);
        var head = chunk.getComponent(index, com.hypixel.hytale.server.core.modules.entity.component.HeadRotation.getComponentType());
        Rotation3f body = t.getRotation();
        Rotation3f look = head != null ? head.getRotation() : body;
        commands.putComponent(ref, Teleport.getComponentType(), Teleport.createExact(to,
            new Rotation3f(0f, body.yaw(), 0f), new Rotation3f(look.pitch(), look.yaw(), look.roll())));
    }

    /** 0.3.68 force field: a ring of pale-blue shimmer on the wall where someone bumped into it. */
    private static void ripple(World world, Vector3d from, Vector3d to) {
        double mx = (from.x + to.x) / 2, mz = (from.z + to.z) / 2, y = from.y + 1.0;
        boolean xWall = Math.abs(to.x - from.x) > Math.abs(to.z - from.z);   // the wall runs along z
        world.execute(() -> {
            for (int k = 0; k < 10; k++) {
                double ang = k * Math.PI / 5, u = Math.cos(ang) * 1.1, v = Math.sin(ang) * 1.1;
                Vector3d at = xWall ? new Vector3d(mx, y + v, mz + u) : new Vector3d(mx + u, y + v, mz);
                PogoIce.particles(PogoFx.PUFF, at, 0.45f, FIELD, world);
            }
        });
    }

    /** 0.3.68 force field: faint shimmer on the wall in front of anyone within 3 blocks of it. */
    private static void shimmer(Arena a, World world, UUID id, Vector3d p) {
        long now = System.nanoTime();
        Long last = a.shimmerAt.get(id);
        if (last != null && now - last < 350_000_000L) return;
        double x0 = a.minX - 1, x1 = a.maxX + 2, z0 = a.minZ - 1, z1 = a.maxZ + 2;
        List<Vector3d> spots = new ArrayList<>();
        java.util.concurrent.ThreadLocalRandom r = java.util.concurrent.ThreadLocalRandom.current();
        if (p.z > z0 - 3 && p.z < z1 + 3) {
            if (Math.abs(p.x - x0) < 3) spots.add(new Vector3d(x0, p.y + r.nextDouble(0.2, 2.4), clamp(p.z + r.nextDouble(-1.5, 1.5), z0, z1)));
            if (Math.abs(p.x - x1) < 3) spots.add(new Vector3d(x1, p.y + r.nextDouble(0.2, 2.4), clamp(p.z + r.nextDouble(-1.5, 1.5), z0, z1)));
        }
        if (p.x > x0 - 3 && p.x < x1 + 3) {
            if (Math.abs(p.z - z0) < 3) spots.add(new Vector3d(clamp(p.x + r.nextDouble(-1.5, 1.5), x0, x1), p.y + r.nextDouble(0.2, 2.4), z0));
            if (Math.abs(p.z - z1) < 3) spots.add(new Vector3d(clamp(p.x + r.nextDouble(-1.5, 1.5), x0, x1), p.y + r.nextDouble(0.2, 2.4), z1));
        }
        if (spots.isEmpty()) return;
        a.shimmerAt.put(id, now);
        world.execute(() -> { for (Vector3d at : spots) PogoIce.particles(PogoFx.PUFF, at, 0.3f, FIELD, world); });
    }

    private static double clamp(double v, double lo, double hi) { return Math.max(lo, Math.min(hi, v)); }

    /** 0.3.68: alive players must ride. Off the pogo (wipeout, dismount) -> 5..1, then out. */
    private static void offPogoCheck(Arena a, World world, UUID id, PlayerRef playerRef, boolean riding) {
        if (riding) {
            if (a.offPogoSince.remove(id) != null) {
                a.offPogoShown.remove(id);
                try { EventTitleUtil.hideEventTitleFromPlayer(playerRef, 0.1f); } catch (RuntimeException ignored) { }
            }
            return;
        }
        long now = System.nanoTime();
        Long since = a.offPogoSince.putIfAbsent(id, now);
        if (since == null) since = now;
        if (now - since >= OFF_POGO_NANOS) {
            a.offPogoSince.remove(id);
            a.offPogoShown.remove(id);
            a.lostPogo.add(id);   // their pogo is left lying in the arena (the sweep removes it); give one back
            knockOut(a, world, id, playerRef, "didn't get back on their pogo", "You didn't get back on your pogo");
            return;
        }
        int n = (int) Math.ceil((OFF_POGO_NANOS - (now - since)) / 1e9);
        Integer shown = a.offPogoShown.put(id, n);
        if (shown == null || shown != n) {
            try {
                EventTitleUtil.hideEventTitleFromPlayer(playerRef, 0f);
                EventTitleUtil.showEventTitleToPlayer(playerRef, Message.raw(Integer.toString(n)),
                    Message.raw("Get back on your pogo!"), true, null, 0.75f, 0.05f, 0.15f);
            } catch (RuntimeException ignored) { }
        }
    }

    private static Arena liveArenaAround(String world, Vector3d p) {
        for (Arena a : arenas()) if (a.live() && a.world.equals(world) && insideWall(a, p)) return a;
        return null;
    }

    private static boolean anyLive() {
        for (Arena a : arenas()) if (a.live()) return true;
        return false;
    }

    /** 0.3.71: while an arena game is live, any pogo inside that arena's wall that nobody has been
     *  riding for 5 s is removed (left behind by a player who got knocked out). Players still in their
     *  5 s "get back on" warning keep theirs, and anyone out that way gets a pogo back in their inventory. */
    public static final class PropSweep extends EntityTickingSystem<EntityStore> {
        private final Map<Ref<EntityStore>, Long> idleSince = new ConcurrentHashMap<>();

        @Nonnull @Override public Query<EntityStore> getQuery() {
            return Query.and(com.hypixel.hytale.server.core.modules.entity.component.ModelComponent.getComponentType(),
                TransformComponent.getComponentType());
        }

        @Override public void tick(float dt, int index, @Nonnull ArchetypeChunk<EntityStore> chunk,
                                   @Nonnull Store<EntityStore> store, @Nonnull CommandBuffer<EntityStore> commands) {
            if (!anyLive()) {
                if (!idleSince.isEmpty()) idleSince.clear();
                return;
            }
            if (chunk.getComponent(index, PlayerRef.getComponentType()) != null) return;
            var model = chunk.getComponent(index, com.hypixel.hytale.server.core.modules.entity.component.ModelComponent.getComponentType());
            if (model == null || model.getModel() == null || !PogoSkinRegistry.isPogoModel(model.getModel().getModelAssetId())) return;
            Ref<EntityStore> ref = chunk.getReferenceTo(index);
            TransformComponent t = chunk.getComponent(index, TransformComponent.getComponentType());
            World world = store.getExternalData().getWorld();
            if (t == null || liveArenaAround(world.getName(), t.getPosition()) == null) { idleSince.remove(ref); return; }
            var rideType = PogoRide.RIDE_TYPE;
            if (rideType != null && chunk.getComponent(index, rideType) != null) { idleSince.remove(ref); return; }   // being ridden
            long now = System.nanoTime();
            Long since = idleSince.putIfAbsent(ref, now);
            if (since == null || now - since < OFF_POGO_NANOS + 1_000_000_000L) return;   // 1 s after the warning runs out
            idleSince.remove(ref);
            idleSince.keySet().removeIf(r -> !r.isValid());
            PogoBreakSystems.forgetCracks(ref);
            commands.removeEntity(ref, com.hypixel.hytale.component.RemoveReason.REMOVE);
            System.out.println("[PogoJump] ice arena: removed a pogo left unridden for 5 s");
        }
    }

    /** Runs on each player's world tick: countdowns, the wall, knockouts, out-teleports, the HUD. */
    public static final class Tick extends EntityTickingSystem<EntityStore> {
        @Nonnull @Override public Query<EntityStore> getQuery() {
            return Query.and(Player.getComponentType(), TransformComponent.getComponentType());
        }

        @Override public void tick(float dt, int index, @Nonnull ArchetypeChunk<EntityStore> chunk,
                                   @Nonnull Store<EntityStore> store, @Nonnull CommandBuffer<EntityStore> commands) {
            World world = store.getExternalData().getWorld();
            Player player = chunk.getComponent(index, Player.getComponentType());
            PlayerRef playerRef = chunk.getComponent(index, PlayerRef.getComponentType());
            UUID id = playerRef != null ? playerRef.getUuid() : null;
            Arena hudArena = null;
            for (Arena a : arenas()) {
                if (!a.world.equals(world.getName())) continue;
                if (a.running) clock(a, world);
                if (id == null) continue;
                Ref<EntityStore> ref = chunk.getReferenceTo(index);
                TransformComponent t = chunk.getComponent(index, TransformComponent.getComponentType());
                if (t == null) continue;
                Vector3d p = t.getPosition();
                // Out a second ago: now off the pogo (into the inventory) and over to the spectator spot.
                Long due = a.outTeleportAt.get(id);
                if (due != null) {
                    if (System.nanoTime() >= due) {
                        a.outTeleportAt.remove(id);
                        boolean pocketed = PogoRide.pocket(ref, commands);
                        if (!pocketed && a.lostPogo.remove(id)) PogoRide.givePogo(ref, commands);   // 0.3.71
                        double[] spot = spectatorFor(a);
                        commands.putComponent(ref, Teleport.getComponentType(), Teleport.createExact(
                            new Vector3d(spot[0], spot[1], spot[2]), new Rotation3f(0f, (float) spot[3], 0f)));
                    }
                } else if (a.running) {
                    // The wall: players keep in, everyone else keeps out.
                    boolean playing = a.alive.contains(id);
                    boolean inside = insideWall(a, p);
                    if (playing && !inside) wallTeleport(ref, clampInside(a, p), t, chunk, index, commands);
                    else if (!playing && inside) wallTeleport(ref, pushOutside(a, p), t, chunk, index, commands);
                    shimmer(a, world, id, p);
                    if (playing && a.live() && p.y < a.loseHeight()) knockOut(a, world, id, playerRef);
                    else if (playing && a.live()) {
                        var rideType = PogoRide.RIDE_TYPE;
                        boolean riding = rideType != null && PogoRide.riding(chunk.getComponent(index, rideType));
                        offPogoCheck(a, world, id, playerRef, riding);
                    }
                }
                if (a.players.containsKey(id) && (a.running || System.nanoTime() < a.resultsUntil)) hudArena = a;
            }
            if (player != null && playerRef != null) PogoArenaHud.show(player, playerRef, hudArena, id);
        }

        /** Countdown to GO, then the end-of-game clock. Any player's tick drives it (titles are de-duplicated). */
        private void clock(Arena a, World world) {
            long now = System.nanoTime();
            if (now < a.goAt) {
                int n = (int) Math.ceil((a.goAt - now) / 1e9);
                if (n != a.lastCountdown) {
                    a.lastCountdown = n;
                    titleTo(a, Integer.toString(n), "Get ready...", true, 0.75f);
                }
                return;
            }
            if (a.lastCountdown != 0) {
                a.lastCountdown = 0;
                titleTo(a, "GO!", "Don't fall through the ice!", true, 1.2f);
                tell(a, "GO! Points: 1 per ice block you break, " + PTS_STOMP + " per player you stomp, "
                    + PTS_GOLD + " per golden ice, " + PTS_KO + " per knockout, " + PTS_SURVIVE + " for surviving.");
            }
            int left = (int) Math.ceil((a.endAt - now) / 1e9);
            if (left <= 0) { end(a, world, "time's up"); return; }
            goldTick(a, world, now);
            if (left != a.lastAnnounced && (left == 60 || left == 30 || left <= 10)) {
                a.lastAnnounced = left;
                titleTo(a, left <= 10 ? Integer.toString(left) : left + " SECONDS", a.alive.size() + " still standing", left <= 3,
                    left <= 10 ? 0.75f : 1.5f);
            }
        }
    }

    // ---------------------------------------------------------------- commands

    static AbstractCommandCollection command() {
        AbstractCommandCollection root = new AbstractCommandCollection("pogoice",
            "Pogo ice arenas: create, rescan, reset, losey, spectator, repair, respawn, start, stop, info, list, delete") { };
        root.requireNoPermission();
        root.addSubCommand(new CreateCommand());
        root.addSubCommand(new RescanCommand());
        root.addSubCommand(new ResetCommand());
        root.addSubCommand(new LoseYCommand());
        root.addSubCommand(new SpectatorCommand());
        root.addSubCommand(new RepairCommand());
        root.addSubCommand(new RespawnCommand());
        root.addSubCommand(new StartCommand());
        root.addSubCommand(new StopCommand());
        root.addSubCommand(new InfoCommand());
        root.addSubCommand(new ListCommand());
        root.addSubCommand(new DeleteCommand());
        return root;
    }

    static AbstractPlayerCommand spectatorTeleportCommand() { return new SetSpectatorTeleportCommand(); }

    private abstract static class Sub extends AbstractPlayerCommand {
        Sub(String name, String desc) { super(name, desc); requireNoPermission(); }
    }

    private abstract static class Named extends Sub {
        final RequiredArg<String> arena = withRequiredArg("name", "Arena name", ArgTypes.STRING);
        Named(String name, String desc) { super(name, desc); }
    }

    private static double[] standingSpot(Store<EntityStore> store, Ref<EntityStore> ref) {
        TransformComponent t = store.getComponent(ref, TransformComponent.getComponentType());
        if (t == null) return null;
        Vector3d p = t.getPosition();
        Rotation3f r = t.getRotation();
        return new double[] { p.x, p.y, p.z, r == null ? 0 : r.yaw() };
    }

    private static final class CreateCommand extends Named {
        private final RequiredArg<Integer> radius = withRequiredArg("radius", "Blocks around you to scan for ice", ArgTypes.INTEGER);
        CreateCommand() { super("create", "Make an arena: scan around you once and save every ice block"); }
        @Override protected void execute(@Nonnull CommandContext context, @Nonnull Store<EntityStore> store,
            @Nonnull Ref<EntityStore> ref, @Nonnull PlayerRef player, @Nonnull World world) {
            if (!PogoAdmin.check(player)) return;   // 0.4.17: admins only
            String name = arena.get(context).toLowerCase(Locale.ROOT);
            if (name.equals(DEFAULT_NAME)) { say(player, "\"default\" is reserved for ice outside arenas. Pick another name."); return; }
            if (!name.matches("[a-z0-9_\\-]{1,32}")) { say(player, "Use letters, numbers, - or _ for the name."); return; }
            Arena old = find(name);
            if (old != null && old.running) { say(player, "\"" + name + "\" is mid-game. /pogoice stop " + name + " first."); return; }
            int r = Math.max(1, Math.min(MAX_RADIUS, radius.get(context)));
            TransformComponent t = store.getComponent(ref, TransformComponent.getComponentType());
            if (t == null) return;
            Vector3d p = t.getPosition();
            Arena a = new Arena(name);
            a.world = world.getName();
            a.cx = (int) Math.floor(p.x); a.cy = (int) Math.floor(p.y); a.cz = (int) Math.floor(p.z); a.radius = r;
            if (old != null) { a.loseY = old.loseY; a.spectator = old.spectator; a.settings = old.settings; }
            long started = System.nanoTime();
            Scan scan = scan(world, a.cx, a.cy, a.cz, r);
            a.spots.addAll(scan.found());
            a.bounds();
            synchronized (PogoIceArena.class) { ARENAS.put(name, a); }
            reindex();
            save();
            int restored = resetNow(a, world);
            long ms = (System.nanoTime() - started) / 1_000_000;
            say(player, (old != null ? "Replaced" : "Created") + " arena \"" + name + "\": " + a.spots.size() + " ice blocks on " + layers(a)
                + ", all set to full (" + restored + "). Lose height: y " + a.loseHeight() + ". Scan took " + ms + " ms."
                + (scan.unloadedSections() > 0 ? " " + scan.unloadedSections() + " chunk sections weren't loaded - stand closer and /pogoice rescan " + name + "." : ""));
            System.out.println("[PogoJump] ice arena " + name + " created: " + a.spots.size() + " ice, " + scan.sectionsRead()
                + " sections read, " + scan.unloadedSections() + " unloaded, " + ms + " ms");
        }
    }

    private static final class RescanCommand extends Named {
        RescanCommand() { super("rescan", "Scan an arena again after editing it"); }
        @Override protected void execute(@Nonnull CommandContext context, @Nonnull Store<EntityStore> store,
            @Nonnull Ref<EntityStore> ref, @Nonnull PlayerRef player, @Nonnull World world) {
            if (!PogoAdmin.check(player)) return;   // 0.4.17: admins only
            Arena a = need(player, arena.get(context));
            if (a == null) return;
            if (!a.world.equals(world.getName())) { say(player, "That arena is in world " + a.world + "."); return; }
            if (a.running) { say(player, "Mid-game. /pogoice stop " + a.name + " first."); return; }
            Scan scan = scan(world, a.cx, a.cy, a.cz, a.radius);
            Set<Long> seen = new HashSet<>();
            List<int[]> next = new ArrayList<>();
            for (int[] s : scan.found()) if (seen.add(key(s[0], s[1], s[2]))) next.add(s);
            int kept = 0;
            for (int[] s : a.spots) {   // ice a pogo broke is still part of the arena
                if (PogoIce.brokeHere(world, s[0], s[1], s[2]) && seen.add(key(s[0], s[1], s[2]))) { next.add(s); kept++; }
            }
            int before = a.spots.size();
            synchronized (PogoIceArena.class) { a.spots.clear(); a.spots.addAll(next); a.bounds(); }
            reindex();
            save();
            int restored = resetNow(a, world);
            say(player, "Rescanned \"" + a.name + "\": " + a.spots.size() + " ice blocks (was " + before + ", " + kept
                + " broken ones kept) on " + layers(a) + ", all full (" + restored + ")."
                + (scan.unloadedSections() > 0 ? " " + scan.unloadedSections() + " chunk sections weren't loaded." : ""));
        }
    }

    private static final class ResetCommand extends Named {
        ResetCommand() { super("reset", "Put every saved ice block in an arena back to full"); }
        @Override protected void execute(@Nonnull CommandContext context, @Nonnull Store<EntityStore> store,
            @Nonnull Ref<EntityStore> ref, @Nonnull PlayerRef player, @Nonnull World world) {
            if (!PogoAdmin.check(player)) return;   // 0.4.17: admins only
            Arena a = need(player, arena.get(context));
            if (a == null) return;
            World w = worldOf(a);
            if (w == null) { say(player, "World " + a.world + " isn't loaded."); return; }
            if (w == world) say(player, "Reset " + resetNow(a, w) + " / " + a.spots.size() + " ice blocks.");
            else { w.execute(() -> resetNow(a, w)); say(player, "Resetting " + a.spots.size() + " ice blocks in " + a.world + "."); }
        }
    }

    private static final class LoseYCommand extends Named {
        private final RequiredArg<Integer> y = withRequiredArg("y", "Fall below this height and you're out", ArgTypes.INTEGER);
        LoseYCommand() { super("losey", "Set the height you're out below"); }
        @Override protected void execute(@Nonnull CommandContext context, @Nonnull Store<EntityStore> store,
            @Nonnull Ref<EntityStore> ref, @Nonnull PlayerRef player, @Nonnull World world) {
            if (!PogoAdmin.check(player)) return;   // 0.4.17: admins only
            Arena a = need(player, arena.get(context));
            if (a == null) return;
            a.loseY = y.get(context);
            save();
            say(player, "\"" + a.name + "\": fall below y " + a.loseY + " and you're out (lowest ice is y " + a.lowY + ").");
        }
    }

    private static final class SpectatorCommand extends Named {
        SpectatorCommand() { super("spectator", "Set this arena's own knocked-out teleport spot to where you stand"); }
        @Override protected void execute(@Nonnull CommandContext context, @Nonnull Store<EntityStore> store,
            @Nonnull Ref<EntityStore> ref, @Nonnull PlayerRef player, @Nonnull World world) {
            if (!PogoAdmin.check(player)) return;   // 0.4.17: admins only
            Arena a = need(player, arena.get(context));
            if (a == null) return;
            if (!a.world.equals(world.getName())) { say(player, "Stand in the arena's world (" + a.world + ")."); return; }
            a.spectator = standingSpot(store, ref);
            save();
            say(player, "Knocked-out players from \"" + a.name + "\" now go to " + fmt(a.spectator).substring(0, fmt(a.spectator).lastIndexOf(' ')) + ".");
        }
    }

    private static final class SetSpectatorTeleportCommand extends AbstractPlayerCommand {
        SetSpectatorTeleportCommand() {
            super("pogosetspectatorteleport", "Knocked-out ice arena players get teleported to where you're standing");
            requireNoPermission();
        }
        @Override protected void execute(@Nonnull CommandContext context, @Nonnull Store<EntityStore> store,
            @Nonnull Ref<EntityStore> ref, @Nonnull PlayerRef player, @Nonnull World world) {
            if (!PogoAdmin.check(player)) return;   // 0.4.17: admins only
            double[] spot = standingSpot(store, ref);
            if (spot == null) return;
            synchronized (PogoIceArena.class) { spectatorSpot = spot; spectatorWorld = world.getName(); }
            save();
            say(player, String.format(Locale.ROOT, "Spectator teleport set to %.1f %.1f %.1f. Knocked-out players from every arena in this world land here"
                + " (unless an arena has its own: /pogoice spectator <name>).", spot[0], spot[1], spot[2]));
        }
    }

    private static final class RepairCommand extends Named {
        private final RequiredArg<Integer> seconds = withRequiredArg("seconds", "Seconds per stage healed (0 = off)", ArgTypes.INTEGER);
        RepairCommand() { super("repair", "Cracked ice heals 1 stage every N s nobody cracks it (\"default\" = ice outside arenas)"); }
        @Override protected void execute(@Nonnull CommandContext context, @Nonnull Store<EntityStore> store,
            @Nonnull Ref<EntityStore> ref, @Nonnull PlayerRef player, @Nonnull World world) {
            if (!PogoAdmin.check(player)) return;   // 0.4.17: admins only
            String name = arena.get(context);
            int secs = Math.max(0, Math.min(3600, seconds.get(context)));
            String what;
            if (name.equalsIgnoreCase(DEFAULT_NAME)) {
                Settings s = defaults;
                defaults = new Settings(secs, s.respawn(), s.respawnStage());
                what = "Ice outside arenas";
            } else {
                Arena a = need(player, name);
                if (a == null) return;
                Settings s = a.settings;
                a.settings = new Settings(secs, s.respawn(), s.respawnStage());
                what = "\"" + a.name + "\"";
            }
            save();
            say(player, what + (secs == 0 ? ": cracked ice stays cracked (no repair)." : ": cracked ice heals 1 stage every " + secs
                + " s it's left alone (red to full in " + secs * 3 + " s). Gone ice never repairs - use respawn for that."));
        }
    }

    private static final class RespawnCommand extends Named {
        private final RequiredArg<Integer> seconds = withRequiredArg("seconds", "Seconds until gone ice comes back (0 = never)", ArgTypes.INTEGER);
        private final DefaultArg<String> stage = withDefaultArg("stage", "Comes back as full, green, yellow or red", ArgTypes.STRING, "full", "full");
        RespawnCommand() { super("respawn", "Gone ice comes back after N s at a chosen stage (\"default\" = ice outside arenas)"); }
        @Override protected void execute(@Nonnull CommandContext context, @Nonnull Store<EntityStore> store,
            @Nonnull Ref<EntityStore> ref, @Nonnull PlayerRef player, @Nonnull World world) {
            if (!PogoAdmin.check(player)) return;   // 0.4.17: admins only
            String name = arena.get(context);
            int secs = Math.max(0, Math.min(36000, seconds.get(context)));
            int st = PogoIce.parseStage(stage.get(context));
            if (st < 0) { say(player, "Stage must be full, green, yellow or red."); return; }
            String what;
            if (name.equalsIgnoreCase(DEFAULT_NAME)) {
                Settings s = defaults;
                defaults = new Settings(s.repair(), secs, st);
                what = "Ice outside arenas";
            } else {
                Arena a = need(player, name);
                if (a == null) return;
                Settings s = a.settings;
                a.settings = new Settings(s.repair(), secs, st);
                what = "\"" + a.name + "\"";
            }
            save();
            say(player, what + (secs == 0 ? ": gone ice stays gone until a reset." : ": gone ice comes back " + PogoIce.STAGE_NAMES[st]
                + " after " + secs + " s (it waits if someone's standing in the gap)."));
        }
    }

    private static final class StartCommand extends Named {
        private final DefaultArg<Integer> seconds = withDefaultArg("seconds", "Game length in seconds",
            ArgTypes.INTEGER, DEFAULT_SECONDS, Integer.toString(DEFAULT_SECONDS));
        StartCommand() { super("start", "Reset an arena and start a game with everyone standing in it"); }
        @Override protected void execute(@Nonnull CommandContext context, @Nonnull Store<EntityStore> store,
            @Nonnull Ref<EntityStore> ref, @Nonnull PlayerRef player, @Nonnull World world) {
            if (!PogoAdmin.check(player)) return;   // 0.4.17: admins only
            Arena a = need(player, arena.get(context));
            if (a == null) return;
            if (!a.world.equals(world.getName())) { say(player, "Run this in the arena's world (" + a.world + ")."); return; }
            if (a.spots.isEmpty()) { say(player, "\"" + a.name + "\" has no ice. Build it, then /pogoice rescan " + a.name + "."); return; }
            if (a.running) { say(player, "A game is already running (/pogoice stop " + a.name + ")."); return; }
            int secs = Math.max(10, Math.min(3600, seconds.get(context)));
            resetNow(a, world);
            a.alive.clear(); a.players.clear(); a.names.clear(); a.points.clear(); a.kos.clear();
            a.iceBroken.clear(); a.stomps.clear(); a.lastHole.clear(); a.outTeleportAt.clear();
            a.outOrder.clear(); a.stompPaid.clear(); a.golds.clear(); a.goldSpot = null;
            a.offPogoSince.clear(); a.offPogoShown.clear(); a.lostPogo.clear();
            for (PlayerRef p : Universe.get().getPlayers()) {
                Ref<EntityStore> r = p.getReference();
                if (r == null || !r.isValid() || r.getStore() != store) continue;
                TransformComponent t = store.getComponent(r, TransformComponent.getComponentType());
                if (t == null || !a.contains(t.getPosition(), 0.5, 6)) continue;
                if (isPlaying(p.getUuid())) continue;
                a.alive.add(p.getUuid());
                a.players.put(p.getUuid(), r);
                a.names.put(p.getUuid(), p.getUsername());
            }
            if (a.alive.isEmpty()) { say(player, "Nobody is standing in \"" + a.name + "\"."); return; }
            if (!a.players.containsKey(player.getUuid())) {   // the host sees the titles and HUD too
                a.players.put(player.getUuid(), ref);
                a.names.put(player.getUuid(), player.getUsername());
            }
            a.startedWith = a.alive.size();
            long now = System.nanoTime();
            a.goAt = now + COUNTDOWN_NANOS;
            a.nextGoldAt = a.goAt + GOLD_EVERY_NANOS;
            a.endAt = a.goAt + secs * 1_000_000_000L;
            a.lastAnnounced = -1;
            a.lastCountdown = -1;
            a.resultsUntil = 0;
            a.running = true;
            tell(a, "Ice arena! " + a.startedWith + " player(s), " + secs + " s. The ice can't break until GO.");
            System.out.println("[PogoJump] ice arena " + a.name + " starting: " + a.startedWith + " players, " + secs + " s");
        }
    }

    private static final class StopCommand extends Named {
        StopCommand() { super("stop", "End an ice arena game now"); }
        @Override protected void execute(@Nonnull CommandContext context, @Nonnull Store<EntityStore> store,
            @Nonnull Ref<EntityStore> ref, @Nonnull PlayerRef player, @Nonnull World world) {
            if (!PogoAdmin.check(player)) return;   // 0.4.17: admins only
            Arena a = need(player, arena.get(context));
            if (a == null) return;
            if (!a.running) { say(player, "No game running in \"" + a.name + "\"."); return; }
            World w = worldOf(a);
            end(a, w != null ? w : world, "stopped");
        }
    }

    private static String timers(Settings s) {
        return "repair " + (s.repair() == 0 ? "off" : s.repair() + " s") + ", respawn "
            + (s.respawn() == 0 ? "off" : s.respawn() + " s as " + PogoIce.STAGE_NAMES[Math.max(0, Math.min(3, s.respawnStage()))]);
    }

    private static final class InfoCommand extends Named {
        InfoCommand() { super("info", "Show an arena's settings"); }
        @Override protected void execute(@Nonnull CommandContext context, @Nonnull Store<EntityStore> store,
            @Nonnull Ref<EntityStore> ref, @Nonnull PlayerRef player, @Nonnull World world) {
            String name = arena.get(context);
            if (name.equalsIgnoreCase(DEFAULT_NAME)) { say(player, "Ice outside arenas: " + timers(defaults) + "."); return; }
            Arena a = need(player, name);
            if (a == null) return;
            double[] spot = spectatorFor(a);
            say(player, "\"" + a.name + "\" in " + a.world + " | centre " + a.cx + " " + a.cy + " " + a.cz + ", radius " + a.radius
                + " | " + a.spots.size() + " ice on " + layers(a) + " | out below y " + a.loseHeight()
                + " | spectators to " + String.format(Locale.ROOT, "%.1f %.1f %.1f", spot[0], spot[1], spot[2])
                + (a.spectator != null ? " (arena's own)" : spectatorSpot != null && a.world.equals(spectatorWorld) ? " (server-wide)" : " (arena edge)")
                + " | " + timers(a.settings)
                + " | game: " + (a.running ? a.alive.size() + " standing, " + Math.max(0, (int) ((a.endAt - System.nanoTime()) / 1e9)) + " s left" : "not running"));
        }
    }

    private static final class ListCommand extends Sub {
        ListCommand() { super("list", "List the ice arenas"); }
        @Override protected void execute(@Nonnull CommandContext context, @Nonnull Store<EntityStore> store,
            @Nonnull Ref<EntityStore> ref, @Nonnull PlayerRef player, @Nonnull World world) {
            List<Arena> all = arenas();
            if (all.isEmpty()) say(player, "No arenas yet. Stand in the middle of your ice and /pogoice create <name> <radius>.");
            for (Arena a : all) say(player, a.name + " - " + a.spots.size() + " ice in " + a.world + (a.running ? " (game running)" : ""));
            say(player, "Ice outside arenas: " + timers(defaults) + ".");
        }
    }

    private static final class DeleteCommand extends Named {
        DeleteCommand() { super("delete", "Forget an arena (the ice blocks stay)"); }
        @Override protected void execute(@Nonnull CommandContext context, @Nonnull Store<EntityStore> store,
            @Nonnull Ref<EntityStore> ref, @Nonnull PlayerRef player, @Nonnull World world) {
            if (!PogoAdmin.check(player)) return;   // 0.4.17: admins only
            Arena a = need(player, arena.get(context));
            if (a == null) return;
            if (a.running) end(a, world, "arena deleted");
            synchronized (PogoIceArena.class) { ARENAS.remove(a.name); }
            reindex();
            save();
            say(player, "Deleted arena \"" + a.name + "\". Its ice now follows the default timers.");
        }
    }
}
