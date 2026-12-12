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
import com.hypixel.hytale.server.core.modules.entity.component.HeadRotation;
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
 *   /pogoice pos1 / pos2, create <name>      0.4.20: or scan the box between two corners you stood at
 *   /pogoice rescan <name>                   scan again after editing (keeps ice that pogos broke)
 *   /pogoice reset <name>                    every saved ice block back to full, instantly
 *   /pogoice losey <name> <y>                fall below this height and you're out
 *   /pogoice spread <name> on|off            0.4.36: landings crack the 8 blocks around too (default on)
 *   /pogoice autoreset <name> on|off         0.4.36: perfect ice at the start and 3 s after the end (default on)
 *   /pogoice spectator <name> [1-4|clear]    this arena's own teleport spots (where you stand); out players get a random one
 *   /pogoice setgamemode <name> normal|team  0.4.20 team mode
 *   /pogoice setnumberofteams <name> <2-4>
 *   /pogoice setteamspawn <name> <team> <teamname> <radius>   team pad (square, centred where you stand)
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
        final double[][] spectators = new double[4][];   // 0.4.20: up to 4 spots (x, y, z, yaw); none = the server-wide spot
        int[] box;                     // 0.4.20: x0 y0 z0 x1 y1 z1 scanned for ice; null = centre +- radius
        boolean teamMode;              // 0.4.20
        boolean spread = true;         // 0.4.36: landings crack the 8 blocks around too
        boolean autoReset = true;      // 0.4.36: perfect ice again 3 s after a game ends (and at the start)
        int teamCount = 2;
        final Team[] teams = new Team[4];
        final Map<UUID, Integer> teamOf = new ConcurrentHashMap<>();   // running game: player -> team index
        final List<Integer> teamsInPlay = new java.util.concurrent.CopyOnWriteArrayList<>();
        volatile boolean teamGame;     // this game was started in team mode
        final Map<UUID, double[]> startSpot = new ConcurrentHashMap<>();
        long entryGraceUntil;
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

        int[] scanBox() {
            return box != null ? box : new int[] { cx - radius, Math.max(0, cy - radius), cz - radius,
                cx + radius, Math.min(319, cy + radius), cz + radius };
        }

        boolean hasSpectator() { for (double[] d : spectators) if (d != null) return true; return false; }
        int spectatorCount() { int n = 0; for (double[] d : spectators) if (d != null) n++; return n; }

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

    /** 0.4.20: a team's pad: players standing on it at /pogoice start play for this team. */
    static final class Team {
        String name;
        double[] spot;   // pad centre x, y, z, yaw
        String colour;   // 0.4.20: random pick when the name isn't a colour (saved, so it stays the same)
        double radius;   // half the pad's width, from where the admin stood (5 x 5 pad = 2.5)
        boolean on(Vector3d p) {
            return spot != null && Math.abs(p.x - spot[0]) <= radius && Math.abs(p.z - spot[2]) <= radius
                && p.y >= spot[1] - 2 && p.y <= spot[1] + 4;
        }
    }

    static final String[] TEAM_DEFAULTS = { "Red", "Blue", "Green", "Yellow" };
    private static final String[] TEAM_DEFAULT_COLOURS = { "#ff5555", "#5599ff", "#55dd55", "#ffdd44" };

    static String teamName(Arena a, int k) {
        Team t = k >= 0 && k < 4 ? a.teams[k] : null;
        return t != null && t.name != null ? t.name : TEAM_DEFAULTS[Math.max(0, Math.min(3, k))];
    }

    /** A colour for chat and titles: the team name if it is one, else the random colour it was given, else the team number's default. */
    static String teamColour(Arena a, int k) {
        Team t = k >= 0 && k < 4 ? a.teams[k] : null;
        if (t != null && t.colour != null) return t.colour;   // chosen with the command, or a random pick
        String named = namedColour(teamName(a, k));
        if (named != null) return named;
        return TEAM_DEFAULT_COLOURS[Math.max(0, Math.min(3, k))];
    }

    /** Colours a random pick can get, with names for the setup message. */
    private static final String[][] RANDOM_COLOURS = {
        { "red", "#ff5555" }, { "blue", "#5599ff" }, { "green", "#55dd55" }, { "yellow", "#ffdd44" }, { "orange", "#ff9933" },
        { "purple", "#bb77ff" }, { "pink", "#ff77cc" }, { "aqua", "#55dddd" }, { "white", "#ffffff" } };

    /** A random colour no other team in this arena already shows. */
    static String[] pickColour(Arena a, int except) {
        List<String> used = new ArrayList<>();
        for (int k = 0; k < 4; k++) if (k != except && a.teams[k] != null && a.teams[k].spot != null) used.add(teamColour(a, k));
        List<String[]> free = new ArrayList<>();
        for (String[] c : RANDOM_COLOURS) if (!used.contains(c[1])) free.add(c);
        if (free.isEmpty()) free = java.util.Arrays.asList(RANDOM_COLOURS);
        return free.get(java.util.concurrent.ThreadLocalRandom.current().nextInt(free.size()));
    }

    /** A colour typed in setteamspawn: a colour name or a hex code (#rrggbb or rrggbb), else null. */
    static String parseColour(String text) {
        String c = text.trim().toLowerCase(Locale.ROOT);
        if (c.matches("#?[0-9a-f]{6}")) return c.startsWith("#") ? c : "#" + c;
        return namedColour(c);
    }

    /** The colour a team name means, or null if the name isn't a colour. */
    static String namedColour(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        return switch (n) {
            case "red", "crimson" -> "#ff5555";
            case "blue", "navy" -> "#5599ff";
            case "green", "lime" -> "#55dd55";
            case "yellow", "gold" -> "#ffdd44";
            case "orange" -> "#ff9933";
            case "purple", "violet" -> "#bb77ff";
            case "pink" -> "#ff77cc";
            case "white", "snow" -> "#ffffff";
            case "black", "grey", "gray", "silver" -> "#aaaaaa";
            case "aqua", "cyan", "teal", "ice" -> "#55dddd";
            default -> null;
        };
    }

    static int teamPoints(Arena a, int k) {
        int sum = 0;
        for (Map.Entry<UUID, Integer> e : a.teamOf.entrySet()) if (e.getValue() == k) sum += a.points.getOrDefault(e.getKey(), 0);
        return sum;
    }

    static int teamAlive(Arena a, int k) {
        int n = 0;
        for (UUID id : a.alive) { Integer t = a.teamOf.get(id); if (t != null && t == k) n++; }
        return n;
    }

    static int teamSize(Arena a, int k) {
        int n = 0;
        for (Integer t : a.teamOf.values()) if (t == k) n++;
        return n;
    }

    /** Teams with players left first, then most points, then most players left. */
    static List<Integer> teamStandings(Arena a) {
        List<Integer> order = new ArrayList<>(a.teamsInPlay);
        order.sort((x, y) -> {
            int c = Boolean.compare(teamAlive(a, y) > 0, teamAlive(a, x) > 0);
            if (c == 0) c = Integer.compare(teamPoints(a, y), teamPoints(a, x));
            if (c == 0) c = Integer.compare(teamAlive(a, y), teamAlive(a, x));
            return c;
        });
        return order;
    }

    private static boolean sameTeam(Arena a, UUID x, UUID y) {
        if (!a.teamGame || x == null || y == null) return false;
        Integer tx = a.teamOf.get(x), ty = a.teamOf.get(y);
        return tx != null && tx.equals(ty);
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
    static synchronized int count() { return ARENAS.size(); }   // 0.4.50: start-up line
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

    /** 0.4.25: is this point inside (or just above) any ice arena in this world? */
    static synchronized boolean insideAnyArena(String world, Vector3d p) {
        for (Arena a : ARENAS.values()) if (a.world.equals(world) && a.contains(p, 1, 4)) return true;
        return false;
    }

    private static Arena arenaAt(String world, int x, int y, int z) {
        Map<Long, Arena> spots = INDEX.get(world);
        return spots == null ? null : spots.get(key(x, y, z));
    }

    /** 0.4.36: is this block part of an ice arena? */
    static boolean inArena(String world, int x, int y, int z) { return arenaAt(world, x, y, z) != null; }

    /** 0.4.36: does a landing on this arena block spread to the blocks around it? */
    static boolean spreadsAt(String world, int x, int y, int z) {
        Arena a = arenaAt(world, x, y, z);
        return a != null && a.spread;
    }

    /** 0.4.36: the team-coloured pogo a player rides while they're in a team game (null = their own look).
     *  Skins are off in team games so everyone can see who's on which team; back to normal when out or over. */
    static PogoSkinRegistry.Skin teamLook(UUID id) {
        if (id == null) return null;
        for (Arena a : arenas()) {
            if (!a.running || !a.teamGame || !a.alive.contains(id)) continue;
            Integer k = a.teamOf.get(id);
            if (k == null) continue;
            return TEAM_LOOKS.computeIfAbsent(teamColour(a, k), PogoIceArena::pogoColoursFor).appearance();
        }
        return null;
    }

    private static final Map<String, PogoColors> TEAM_LOOKS = new ConcurrentHashMap<>();

    /** 0.4.37: players whose nameplate has their team on it -> what it said before. */
    private static final Map<UUID, String> TAGGED = new ConcurrentHashMap<>();

    /** 0.4.37: the team name a player shows over their head in a team game (null = none). */
    static String teamTag(UUID id) {
        if (id == null) return null;
        for (Arena a : arenas()) {
            if (!a.running || !a.teamGame || !a.alive.contains(id)) continue;
            Integer k = a.teamOf.get(id);
            if (k != null) return teamName(a, k);
        }
        return null;
    }

    /** 0.4.37 (every player tick): "Name [Team]" over your head while you play in a team game, your
     *  plain name again when you're out or it's over. Nameplates are plain text (no colour). The game
     *  sets the nameplate fresh when you log in, so a tag can't get stuck. */
    private static void nameplateTag(ArchetypeChunk<EntityStore> chunk, int index, UUID id) {
        com.hypixel.hytale.server.core.entity.nameplate.Nameplate plate =
            chunk.getComponent(index, com.hypixel.hytale.server.core.entity.nameplate.Nameplate.getComponentType());
        if (plate == null) return;
        String team = teamTag(id);
        if (team != null) {
            String before = TAGGED.computeIfAbsent(id, k -> plate.getText() == null ? "" : plate.getText());
            plate.setText(before + " [" + team + "]");
        } else {
            String before = TAGGED.remove(id);
            if (before != null) plate.setText(before);
        }
    }
    /** Pogo body colours and roughly what they look like, to match a team colour to. */
    private static final Object[][] BODY_RGB = {
        { "Black", 0x222222 }, { "Blue", 0x3d6fd6 }, { "Brown", 0x7a4a2a }, { "Charcoal", 0x484848 }, { "Cream", 0xefe3c0 },
        { "Green", 0x3fa34d }, { "Grey", 0x8a8a8a }, { "Lime", 0x9be34a }, { "Orange", 0xf08a24 }, { "Pink", 0xf48fb1 },
        { "Purple", 0x8e44ad }, { "Red", 0xd33a3a }, { "Turquoise", 0x2ec4b6 }, { "White", 0xf2f2f2 }, { "Yellow", 0xf2d33a } };

    /** A team colour (hex) as a whole pogo: the nearest body colour, handle to match, light to match. */
    static PogoColors pogoColoursFor(String hex) {
        String body = switch (hex == null ? "" : hex.toLowerCase(Locale.ROOT)) {   // the mod's own team colours
            case "#ff5555" -> "Red"; case "#5599ff" -> "Blue"; case "#55dd55" -> "Green"; case "#ffdd44" -> "Yellow";
            case "#ff9933" -> "Orange"; case "#bb77ff" -> "Purple"; case "#ff77cc" -> "Pink"; case "#ffffff" -> "White";
            case "#aaaaaa" -> "Grey"; case "#55dddd" -> "Turquoise";
            default -> null;
        };
        if (body == null) {   // any other hex: the closest body colour
            int rgb;
            try { rgb = Integer.parseInt(hex.replace("#", ""), 16); } catch (RuntimeException ex) { rgb = 0x8a8a8a; }
            long best = Long.MAX_VALUE;
            for (Object[] c : BODY_RGB) {
                int v = (Integer) c[1];
                long dr = ((rgb >> 16) & 255) - ((v >> 16) & 255), dg = ((rgb >> 8) & 255) - ((v >> 8) & 255), db = (rgb & 255) - (v & 255);
                long d = dr * dr * 3 + dg * dg * 4 + db * db * 2;
                if (d < best) { best = d; body = (String) c[0]; }
            }
        }
        String handle = PogoColors.HANDLE.contains(body) ? body : switch (body) {
            case "Turquoise" -> "Blue"; case "Lime" -> "Green"; case "Brown", "Cream" -> "Orange";
            default -> "Grey";
        };
        String light = switch (body) {
            case "Red", "Pink" -> "Red"; case "Blue", "Turquoise" -> "Blue"; case "Green", "Lime" -> "Green";
            case "Purple" -> "Purple";
            default -> "Amber";
        };
        return new PogoColors(body, handle, light);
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
            world.execute(() -> PogoIce.unGold(world, g[0], g[1], g[2], true));   // 0.4.36: missed: red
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
            if (sameTeam(a, by, target)) return;   // 0.4.20: no points for stomping a teammate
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
                        case "spectator" -> { if (a != null) a.spectators[0] = doubles(p, 1); }
                        case "spectatorslot" -> { if (a != null) { int k = i(p[1]); if (k >= 0 && k < 4) a.spectators[k] = doubles(p, 2); } }
                        case "box" -> { if (a != null) a.box = new int[] { i(p[1]), i(p[2]), i(p[3]), i(p[4]), i(p[5]), i(p[6]) }; }
                        case "mode" -> { if (a != null) a.teamMode = p[1].equals("team"); }
                        case "spread" -> { if (a != null) a.spread = !p[1].equals("off"); }         // 0.4.36
                        case "autoreset" -> { if (a != null) a.autoReset = !p[1].equals("off"); }   // 0.4.36
                        case "teams" -> { if (a != null) a.teamCount = Math.max(2, Math.min(4, i(p[1]))); }
                        case "team" -> {
                            if (a != null) {
                                int k = i(p[1]);
                                if (k >= 0 && k < 4) {
                                    Team t = new Team();
                                    t.radius = Double.parseDouble(p[2]);
                                    t.spot = doubles(p, 3);
                                    t.name = p.length > 7 ? p[7] : TEAM_DEFAULTS[k];
                                    if (p.length > 8) t.colour = p[8];
                                    a.teams[k] = t;
                                }
                            }
                        }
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
            PogoLog.log("[PogoJump] ice arenas loaded: " + ARENAS.size() + ", default timers " + defaults);
        } catch (IOException | RuntimeException ex) {
            PogoLog.log("[PogoJump] could not read " + file + ": " + ex);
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
        PogoLog.log("[PogoJump] imported the 0.3.49 ice arena as \"arena\"");
    }

    private static int i(String s) { return Integer.parseInt(s); }
    private static double[] doubles(String[] p, int from) {
        double[] d = new double[4];
        for (int k = 0; k < 4 && from + k < p.length; k++) d[k] = Double.parseDouble(p[from + k]);
        return d;
    }
    private static String fmt(double[] d) { return String.format(Locale.ROOT, "%.2f %.2f %.2f %.3f", d[0], d[1], d[2], d[3]); }

    private static synchronized void save() {
        PogoArgs.refresh(ARENA, ARENA_OR_DEFAULT);   // 0.4.28: arena list changed: games fetch it again
        if (file == null) return;
        StringBuilder out = new StringBuilder();
        out.append("default ").append(defaults.repair()).append(' ').append(defaults.respawn()).append(' ').append(defaults.respawnStage()).append('\n');
        if (spectatorSpot != null) out.append("spectatorspot ").append(spectatorWorld).append(' ').append(fmt(spectatorSpot)).append('\n');
        for (Arena a : ARENAS.values()) {
            out.append("arena ").append(a.name).append('\n');
            out.append("world ").append(a.world).append('\n');
            out.append("centre ").append(a.cx).append(' ').append(a.cy).append(' ').append(a.cz).append(' ').append(a.radius).append('\n');
            if (a.loseY != null) out.append("losey ").append(a.loseY).append('\n');
            if (a.spectators[0] != null) out.append("spectator ").append(fmt(a.spectators[0])).append('\n');
            for (int k = 1; k < 4; k++) if (a.spectators[k] != null) out.append("spectatorslot ").append(k).append(' ').append(fmt(a.spectators[k])).append('\n');
            if (a.box != null) out.append("box ").append(a.box[0]).append(' ').append(a.box[1]).append(' ').append(a.box[2]).append(' ')
                .append(a.box[3]).append(' ').append(a.box[4]).append(' ').append(a.box[5]).append('\n');
            if (a.teamMode) out.append("mode team\n");
            if (!a.spread) out.append("spread off\n");          // 0.4.36
            if (!a.autoReset) out.append("autoreset off\n");    // 0.4.36
            if (a.teamCount != 2) out.append("teams ").append(a.teamCount).append('\n');
            for (int k = 0; k < 4; k++) {
                Team t = a.teams[k];
                if (t != null && t.spot != null) out.append("team ").append(k).append(' ').append(String.format(Locale.ROOT, "%.2f", t.radius)).append(' ').append(fmt(t.spot))
                    .append(' ').append(t.name).append(t.colour != null ? " " + t.colour : "").append('\n');
            }
            Settings s = a.settings;
            out.append("timers ").append(s.repair()).append(' ').append(s.respawn()).append(' ').append(s.respawnStage()).append('\n');
            for (int[] p : a.spots) out.append("ice ").append(p[0]).append(' ').append(p[1]).append(' ').append(p[2]).append('\n');
        }
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, out.toString(), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            PogoLog.log("[PogoJump] could not write " + file + ": " + ex);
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

    /** Where a knocked-out player goes: their team's pad in a team game, else a random one of the arena's
     *  own spots, else the server-wide one, else just off the arena's edge. */
    private static double[] spectatorFor(Arena a, UUID id) {
        Integer k = id == null || !a.teamGame ? null : a.teamOf.get(id);
        Team t = k == null ? null : a.teams[k];
        if (t != null && t.spot != null) return t.spot;
        List<double[]> own = new ArrayList<>();
        for (double[] d : a.spectators) if (d != null) own.add(d);
        if (!own.isEmpty()) return own.get(java.util.concurrent.ThreadLocalRandom.current().nextInt(own.size()));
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
    private static Scan scan(World world, int[] b) {
        SectionReader blocks = new SectionReader(world.getChunkStore());
        IntArrayList ice = new IntArrayList();
        for (int s = 0; s < PogoIce.STAGES.length; s++) ice.add(PogoIce.idOf(s));
        List<int[]> found = new ArrayList<>();
        int unloaded = 0, read = 0;
        int x0 = b[0], x1 = b[3], z0 = b[2], z1 = b[5];
        int y0 = Math.max(0, b[1]), y1 = Math.min(319, b[4]);
        for (int sx = Math.floorDiv(x0, 32); sx <= Math.floorDiv(x1, 32); sx++)
            for (int sz = Math.floorDiv(z0, 32); sz <= Math.floorDiv(z1, 32); sz++)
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
                    for (int x = Math.max(bx, x0); x <= Math.min(bx + 31, x1); x++)
                        for (int y = Math.max(by, y0); y <= Math.min(by + 31, y1); y++)
                            for (int z = Math.max(bz, z0); z <= Math.min(bz + 31, z1); z++)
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
        titleTo(a, title, sub, major, seconds, null);
    }

    private static void titleTo(Arena a, String title, String sub, boolean major, float seconds, String colour) {
        for (Ref<EntityStore> ref : a.players.values()) {
            PlayerRef p = refOf(ref);
            if (p == null) continue;
            try {
                Message head = Message.raw(title);
                if (colour != null) head = head.color(colour);
                EventTitleUtil.hideEventTitleFromPlayer(p, 0f);
                EventTitleUtil.showEventTitleToPlayer(p, head, Message.raw(sub), major ? com.hypixel.hytale.protocol.packets.interface_.EventTitleStyle.Major : com.hypixel.hytale.protocol.packets.interface_.EventTitleStyle.Default, null,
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

    /** 0.4.20: one chat line in a colour (team lines). */
    private static void tell(Arena a, String text, String colour) {
        for (Ref<EntityStore> ref : a.players.values()) {
            PlayerRef p = refOf(ref);
            if (p != null) p.sendMessage(Message.raw("[Ice Arena] " + text).color(colour));
        }
    }

    private static String name(Arena a, UUID id) { return a.names.getOrDefault(id, "?"); }

    /** "Name" or "Name (Red)" in a team game. */
    private static String tagged(Arena a, UUID id) {
        Integer k = a.teamGame ? a.teamOf.get(id) : null;
        return k == null ? name(a, id) : name(a, id) + " (" + teamName(a, k) + ")";
    }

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
        int[] gold = a.goldSpot;
        a.goldSpot = null;   // the reset 3 s later turns it back into ice
        if (gold != null && !a.autoReset && gold[0] != Integer.MIN_VALUE)   // 0.4.36: no reset coming: plain ice again
            world.execute(() -> PogoIce.unGold(world, gold[0], gold[1], gold[2], false));
        for (UUID id : a.alive) a.add(a.points, id, PTS_SURVIVE);
        if (a.teamGame) { endTeams(a, world, reason); return; }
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
        PogoLog.log("[PogoJump] ice arena " + a.name + " game over: " + title + " (" + reason + ")");
        resetAfterGame(a, world);   // 0.4.36: only if auto reset is on
    }

    /** 0.4.20: results for a team game (survival points already added). */
    private static void endTeams(Arena a, World world, String reason) {
        List<Integer> order = teamStandings(a);
        List<Integer> winners = new ArrayList<>();
        if (!order.isEmpty()) {
            int top = order.get(0);
            boolean topAlive = teamAlive(a, top) > 0;
            if (topAlive || a.teamsInPlay.size() > 1) {
                for (int k : order)
                    if ((teamAlive(a, k) > 0) == topAlive && teamPoints(a, k) == teamPoints(a, top)) winners.add(k);
            }
        }
        String title, sub, colour = null;
        if (winners.isEmpty()) { title = "NO WINNER"; sub = reason; }
        else if (winners.size() == 1) {
            int w = winners.get(0);
            title = teamName(a, w).toUpperCase(Locale.ROOT) + " WINS!";
            sub = teamPoints(a, w) + " points - " + reason;
            colour = teamColour(a, w);
        } else {
            List<String> names = new ArrayList<>();
            for (int k : winners) names.add(teamName(a, k));
            title = "TIE!";
            sub = String.join(" & ", names);
        }
        a.resultTitle = title;
        a.resultSub = sub;
        a.resultsUntil = System.nanoTime() + RESULTS_NANOS;
        titleTo(a, title, sub, true, 4.0f, colour);
        tell(a, "Game over (" + reason + ") - " + title);
        int rank = 1;
        for (int k : order)
            tell(a, rank++ + ". " + teamName(a, k) + " - " + teamPoints(a, k) + " pts (" + teamAlive(a, k) + "/" + teamSize(a, k)
                + " standing)", teamColour(a, k));
        for (UUID id : standings(a)) {
            if (!a.teamOf.containsKey(id)) continue;
            tell(a, "   " + tagged(a, id) + " - " + a.points.getOrDefault(id, 0) + " pts ("
                + (a.alive.contains(id) ? "survived" : "out") + ", " + a.kos.getOrDefault(id, 0) + " KO, "
                + a.stomps.getOrDefault(id, 0) + " stomps, " + a.iceBroken.getOrDefault(id, 0) + " ice, "
                + a.golds.getOrDefault(id, 0) + " gold)");
        }
        PogoLog.log("[PogoJump] ice arena " + a.name + " team game over: " + title + " (" + reason + ")");
        resetAfterGame(a, world);   // 0.4.36: only if auto reset is on
    }

    /** 0.4.36: perfect ice again 3 s after the game, unless the arena's auto reset is off. */
    private static void resetAfterGame(Arena a, World world) {
        if (!a.autoReset) { tell(a, "The ice stays as it is (auto reset is off)."); return; }
        tell(a, "Arena resets in 3 s.");
        new Thread(() -> {
            try { Thread.sleep(3000); } catch (InterruptedException ignored) { }
            try { world.execute(() -> resetNow(a, world)); } catch (RuntimeException ignored) { }
        }, "PogoJump-ice-reset").start();
    }

    private static int teamsLeft(Arena a) {
        int n = 0;
        for (int k : a.teamsInPlay) if (teamAlive(a, k) > 0) n++;
        return n;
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
        Integer team = a.teamGame ? a.teamOf.get(id) : null;
        String left = team == null ? a.alive.size() + " left." : teamName(a, team) + " has " + teamAlive(a, team) + " left.";
        if (team != null) who = tagged(a, id);
        if (hole != null && hole.by() != null && !hole.by().equals(id) && now - hole.at() < KO_CREDIT_NANOS
            && a.players.containsKey(hole.by()) && !sameTeam(a, hole.by(), id)) {
            a.add(a.kos, hole.by(), 1);
            a.add(a.points, hole.by(), PTS_KO);
            tell(a, tagged(a, hole.by()) + " knocked out " + who + "! (+" + PTS_KO + ") " + left);
        } else if (team != null) {
            tell(a, who + " " + how + "! " + left, teamColour(a, team));
        } else {
            tell(a, who + " " + how + "! " + left);
        }
        if (playerRef != null) {
            try {
                EventTitleUtil.hideEventTitleFromPlayer(playerRef, 0f);
                EventTitleUtil.showEventTitleToPlayer(playerRef, Message.raw("OUT!"),
                    Message.raw(subtitle), com.hypixel.hytale.protocol.packets.interface_.EventTitleStyle.Major, null, 2.0f, 0.05f, 0.3f);
            } catch (RuntimeException ignored) { }
        }
        PogoLog.log("[PogoJump] ice arena " + a.name + ": " + who + " out (" + a.alive.size() + " left)");
        if (a.teamGame) {
            if (a.alive.isEmpty() || (a.teamsInPlay.size() > 1 && teamsLeft(a) <= 1))
                end(a, world, a.alive.isEmpty() ? "everyone fell" : "last team standing");
        } else if (a.alive.isEmpty() || (a.startedWith > 1 && a.alive.size() <= 1))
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
                    Message.raw("Get back on your pogo!"), com.hypixel.hytale.protocol.packets.interface_.EventTitleStyle.Major, null, 0.75f, 0.05f, 0.15f);
            } catch (RuntimeException ignored) { }
        }
    }

    /** 0.4.38: players being put on a pogo at the start of a game -> until when we keep trying, and the
     *  pogo spawned for them (null until spawned). */
    private static final class AutoMount {
        final long until;
        Ref<EntityStore> pogo;
        long spawnedAt;
        AutoMount(long until) { this.until = until; }
    }
    private static final Map<UUID, AutoMount> AUTO_MOUNTS = new ConcurrentHashMap<>();
    /** 0.4.38: pogos spawned for an auto-mount (the start-of-game sweep leaves them alone). */
    private static final Set<Ref<EntityStore>> AUTO_POGOS = ConcurrentHashMap.newKeySet();

    /** 0.4.38 (player tick): on their pogo for the game. Uses a pogo from their inventory, or a free one
     *  if they have none. Team players wait until they've landed from the teleport onto the ice. */
    private static void autoMountTick(Arena a, UUID id, Ref<EntityStore> ref, TransformComponent t,
                                      ArchetypeChunk<EntityStore> chunk, int index, CommandBuffer<EntityStore> commands) {
        AutoMount m = AUTO_MOUNTS.get(id);
        if (m == null) return;
        long now = System.nanoTime();
        var rideType = PogoRide.RIDE_TYPE;
        boolean riding = rideType != null && PogoRide.riding(chunk.getComponent(index, rideType));
        if (riding || now > m.until || !a.running || !a.alive.contains(id)) {
            AUTO_MOUNTS.remove(id);
            if (m.pogo != null) AUTO_POGOS.remove(m.pogo);   // not ridden: the sweep takes it
            return;
        }
        if (now < a.entryGraceUntil || commands.getComponent(ref, Teleport.getComponentType()) != null) return;   // still landing
        if (m.pogo == null) {
            boolean had = SpawnPogoInteraction.takePogoItem(ref, commands);
            HeadRotation head = chunk.getComponent(index, HeadRotation.getComponentType());
            float yaw = head != null ? head.getRotation().yaw() : t.getRotation().yaw();
            m.pogo = SpawnPogoInteraction.spawnAt(commands, ref, new Vector3d(t.getPosition()), yaw);
            if (m.pogo == null) { AUTO_MOUNTS.remove(id); if (had) PogoRide.givePogo(ref, commands); return; }
            AUTO_POGOS.add(m.pogo);
            m.spawnedAt = now;
            PogoLog.log("[PogoJump] ice arena " + a.name + ": auto-mount " + id + (had ? " (their pogo)" : " (a free pogo)"));
            return;   // the pogo exists from the next tick
        }
        if (!m.pogo.isValid()) {
            if (now - m.spawnedAt > 1_000_000_000L) { AUTO_POGOS.remove(m.pogo); m.pogo = null; }   // it went missing: spawn another
            return;
        }
        if (PogoRide.autoMount(m.pogo, ref, commands)) {
            AUTO_MOUNTS.remove(id);
            AUTO_POGOS.remove(m.pogo);
        }
    }

    private static boolean autoMountsPending(Arena a) {
        for (UUID id : AUTO_MOUNTS.keySet()) if (a.alive.contains(id)) return true;
        return false;
    }

    /** 0.4.38: any running arena (countdown or live) whose wall this point is inside. */
    private static Arena runningArenaAround(String world, Vector3d p) {
        for (Arena a : arenas()) if (a.running && a.world.equals(world) && insideWall(a, p)) return a;
        return null;
    }

    private static boolean anyRunning() {
        for (Arena a : arenas()) if (a.running) return true;
        return false;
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
            if (!anyRunning()) {   // 0.4.38: from the countdown on (was: once live)
                if (!idleSince.isEmpty()) idleSince.clear();
                return;
            }
            if (chunk.getComponent(index, PlayerRef.getComponentType()) != null) return;
            var model = chunk.getComponent(index, com.hypixel.hytale.server.core.modules.entity.component.ModelComponent.getComponentType());
            if (model == null || model.getModel() == null || !PogoSkinRegistry.isPogoModel(model.getModel().getModelAssetId())) return;
            Ref<EntityStore> ref = chunk.getReferenceTo(index);
            TransformComponent t = chunk.getComponent(index, TransformComponent.getComponentType());
            World world = store.getExternalData().getWorld();
            Arena around = t == null ? null : runningArenaAround(world.getName(), t.getPosition());
            if (around == null) { idleSince.remove(ref); return; }
            var rideType = PogoRide.RIDE_TYPE;
            if (rideType != null && chunk.getComponent(index, rideType) != null) { idleSince.remove(ref); return; }   // being ridden
            if (AUTO_POGOS.contains(ref)) return;   // 0.4.38: spawned to auto-mount someone
            if (!around.live() && autoMountsPending(around)) return;   // 0.4.38: wait until everyone's on
            if (!around.live()) {   // 0.4.38: countdown: old pogos left in the arena go straight away
                idleSince.remove(ref);
                PogoBreakSystems.forgetCracks(ref);
                commands.removeEntity(ref, com.hypixel.hytale.component.RemoveReason.REMOVE);
                PogoLog.log("[PogoJump] ice arena " + around.name + ": removed a pogo left in the arena");
                return;
            }
            long now = System.nanoTime();
            Long since = idleSince.putIfAbsent(ref, now);
            if (since == null || now - since < OFF_POGO_NANOS + 1_000_000_000L) return;   // 1 s after the warning runs out
            idleSince.remove(ref);
            idleSince.keySet().removeIf(r -> !r.isValid());
            PogoBreakSystems.forgetCracks(ref);
            commands.removeEntity(ref, com.hypixel.hytale.component.RemoveReason.REMOVE);
            PogoLog.log("[PogoJump] ice arena: removed a pogo left unridden for 5 s");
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
                        double[] spot = spectatorFor(a, id);
                        commands.putComponent(ref, Teleport.getComponentType(), Teleport.createExact(
                            new Vector3d(spot[0], spot[1], spot[2]), new Rotation3f(0f, (float) spot[3], 0f)));
                    }
                } else if (a.running) {
                    // The wall: players keep in, everyone else keeps out.
                    boolean playing = a.alive.contains(id);
                    boolean inside = insideWall(a, p);
                    long tnow = System.nanoTime();
                    double[] start = playing && !inside && !a.live() ? a.startSpot.get(id) : null;
                    if (playing && !inside && tnow < a.entryGraceUntil) { /* 0.4.20: team teleport still landing */ }
                    else if (start != null) {   // countdown, still outside: back to their start spot
                        if (commands.getComponent(ref, Teleport.getComponentType()) == null)
                            commands.putComponent(ref, Teleport.getComponentType(), Teleport.createExact(
                                new Vector3d(start[0], start[1], start[2]), new Rotation3f(0f, (float) start[3], 0f)));
                    }
                    else if (playing && !inside) wallTeleport(ref, clampInside(a, p), t, chunk, index, commands);
                    else if (!playing && inside) wallTeleport(ref, pushOutside(a, p), t, chunk, index, commands);
                    shimmer(a, world, id, p);
                    if (playing) autoMountTick(a, id, ref, t, chunk, index, commands);   // 0.4.38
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
            if (id != null) nameplateTag(chunk, index, id);   // 0.4.37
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
                titleTo(a, left <= 10 ? Integer.toString(left) : left + " SECONDS",
                    a.teamGame ? teamsLeft(a) + " teams, " + a.alive.size() + " still standing" : a.alive.size() + " still standing", left <= 3,
                    left <= 10 ? 0.75f : 1.5f);
            }
        }
    }

    // ---------------------------------------------------------------- commands

    static AbstractCommandCollection command() {
        AbstractCommandCollection root = new AbstractCommandCollection("pogoice",
            "Pogo ice arenas: pos1, pos2, create, rescan, reset, losey, spread, autoreset, spectator, setgamemode, setnumberofteams, setteamspawn, repair, respawn, start, stop, info, list, delete") { };
        root.requireNoPermission();
        root.addSubCommand(new PosCommand(true));
        root.addSubCommand(new PosCommand(false));
        root.addSubCommand(new CreateCommand());
        root.addSubCommand(new RescanCommand());
        root.addSubCommand(new ResetCommand());
        root.addSubCommand(new LoseYCommand());
        root.addSubCommand(new OnOffCommand("spread", "Landings also crack the 8 blocks around (on by default)", true));       // 0.4.36
        root.addSubCommand(new OnOffCommand("autoreset", "Perfect ice again when a game ends and starts (on by default)", false)); // 0.4.36
        root.addSubCommand(new SpectatorCommand());
        root.addSubCommand(new GameModeCommand());
        root.addSubCommand(new TeamCountCommand());
        root.addSubCommand(new TeamSpawnCommand());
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

    abstract static class Sub extends AbstractPlayerCommand {
        Sub(String name, String desc) { super(name, desc); requireNoPermission(); }
    }

    private abstract static class Named extends Sub {
        final RequiredArg<String> arena;
        Named(String name, String desc) { this(name, desc, false); }
        /** withDefault: also suggest "default" (ice outside arenas). */
        Named(String name, String desc, boolean withDefault) {
            super(name, desc);
            arena = withRequiredArg("name of arena", "Arena name", withDefault ? ARENA_OR_DEFAULT : ARENA);
        }
    }

    // ---------------------------------------------------------------- 0.4.20 autofill suggestions

    /** 0.4.28: the arena names in the sender's world, shown in the game's Suggestions box. */
    private static java.util.Collection<String> arenaNames(com.hypixel.hytale.server.core.command.system.CommandSender sender, boolean withDefault) {
        String world = sender == null ? null : worldOf(sender);
        List<String> out = new ArrayList<>();
        synchronized (PogoIceArena.class) {
            for (Arena a : ARENAS.values()) if (world == null || world.equals(a.world)) out.add(a.name);
        }
        if (withDefault) out.add(DEFAULT_NAME);
        return out;
    }

    static final com.hypixel.hytale.server.core.command.system.arguments.types.SingleArgumentType<String> ARENA =
        PogoArgs.list(s -> arenaNames(s, false));
    static final com.hypixel.hytale.server.core.command.system.arguments.types.SingleArgumentType<String> ARENA_OR_DEFAULT =
        PogoArgs.list(s -> arenaNames(s, true));

    static String worldOf(com.hypixel.hytale.server.core.command.system.CommandSender sender) {
        try {
            if (sender instanceof PlayerRef p && p.getWorldUuid() != null) {
                World w = Universe.get().getWorld(p.getWorldUuid());
                return w == null ? null : w.getName();
            }
        } catch (RuntimeException ignored) { }
        return null;
    }

    static final String[] COLOUR_CHOICES = { "red", "blue", "green", "yellow", "orange", "purple", "pink", "aqua", "white", "grey" };
    /** The argument type (with its suggestion list) for each extra word of the usage variants, by name. */
    static final com.hypixel.hytale.server.core.command.system.arguments.types.SingleArgumentType<String>
        SPOT_TYPE = PogoArgs.choices("1", "2", "3", "4", "clear"),
        STAGE_TYPE = PogoArgs.choices("full", "green", "yellow", "red"),
        SECONDS_TYPE = PogoArgs.choices("60", "120", "180", "300"),
        TEAM_NUMBER_TYPE = PogoArgs.choices("1", "2", "3", "4"),
        TEAM_NAME_TYPE = PogoArgs.choices("Red", "Blue", "Green", "Yellow"),
        COLOUR_TYPE = PogoArgs.choices(COLOUR_CHOICES),
        MODE_TYPE = PogoArgs.choices("normal", "team"),
        ON_OFF_TYPE = PogoArgs.choices("on", "off"),
        TEAM_COUNT_TYPE = PogoArgs.choices("2", "3", "4");
    private static final Map<String, com.hypixel.hytale.server.core.command.system.arguments.types.SingleArgumentType<String>> EXTRA_CHOICES = Map.of(
        "spectator spot", SPOT_TYPE, "stage", STAGE_TYPE, "seconds", SECONDS_TYPE,
        "team number", TEAM_NUMBER_TYPE, "team name", TEAM_NAME_TYPE, "team colour", COLOUR_TYPE);

    /** 0.4.20: Hytale's optional args need --name=value, so commands with an extra word at the end
     *  (start <name> 120, spectator <name> 2, create <name> 30) get a usage variant with it required. */
    private interface Runner {
        void run(Store<EntityStore> store, Ref<EntityStore> ref, PlayerRef player, World world, String[] args);
    }

    private static final class Extra extends AbstractPlayerCommand {
        private final List<RequiredArg<String>> args = new ArrayList<>();
        private final Runner runner;
        /** names: arg name, description, arg name, description... (the arena name comes first). */
        Extra(String desc, Runner runner, String... names) { this(desc, false, runner, names); }
        Extra(String desc, boolean withDefault, Runner runner, String... names) {
            super(desc);
            requireNoPermission();
            this.runner = runner;
            args.add(withRequiredArg("name of arena", "Arena name", withDefault ? ARENA_OR_DEFAULT : ARENA));
            for (int i = 0; i + 1 < names.length; i += 2) {
                var type = EXTRA_CHOICES.get(names[i]);
                args.add(withRequiredArg(names[i], names[i + 1], type != null ? type : ArgTypes.STRING));
            }
        }
        @Override protected void execute(@Nonnull CommandContext context, @Nonnull Store<EntityStore> store,
            @Nonnull Ref<EntityStore> ref, @Nonnull PlayerRef player, @Nonnull World world) {
            String[] values = new String[args.size()];
            for (int i = 0; i < values.length; i++) values[i] = args.get(i).get(context);
            runner.run(store, ref, player, world, values);
        }
    }

    private static Integer number(PlayerRef player, String text, String what) {
        try { return Integer.parseInt(text.trim()); }
        catch (NumberFormatException ex) { say(player, what + " must be a whole number."); return null; }
    }

    private static double[] standingSpot(Store<EntityStore> store, Ref<EntityStore> ref) {
        TransformComponent t = store.getComponent(ref, TransformComponent.getComponentType());
        if (t == null) return null;
        Vector3d p = t.getPosition();
        Rotation3f r = t.getRotation();
        return new double[] { p.x, p.y, p.z, r == null ? 0 : r.yaw() };
    }

    /** 0.4.20: each admin's two selection corners (block they stand in), in memory only. */
    private static final Map<UUID, Object[]> POS1 = new ConcurrentHashMap<>(), POS2 = new ConcurrentHashMap<>();
    static final int MAX_SIDE = MAX_RADIUS * 2 + 1;

    static final class PosCommand extends Sub {
        private final boolean first;
        PosCommand(boolean first) {
            super(first ? "pos1" : "pos2", "Mark corner " + (first ? 1 : 2) + " of a box where you stand (then /pogoice create or /pogoplatforms create)");
            this.first = first;
        }
        @Override protected void execute(@Nonnull CommandContext context, @Nonnull Store<EntityStore> store,
            @Nonnull Ref<EntityStore> ref, @Nonnull PlayerRef player, @Nonnull World world) {
            if (!PogoAdmin.check(player)) return;
            TransformComponent t = store.getComponent(ref, TransformComponent.getComponentType());
            if (t == null) return;
            Vector3d p = t.getPosition();
            int[] at = { (int) Math.floor(p.x), (int) Math.floor(p.y), (int) Math.floor(p.z) };
            (first ? POS1 : POS2).put(player.getUuid(), new Object[] { world.getName(), at });
            String msg = "Corner " + (first ? 1 : 2) + " set to " + at[0] + " " + at[1] + " " + at[2] + ".";
            int[] box = selection(player.getUuid(), world.getName());
            if (box != null) msg += " Box: " + (box[3] - box[0] + 1) + " x " + (box[4] - box[1] + 1) + " x " + (box[5] - box[2] + 1)
                + " (includes 1 block below the lower corner). Now /pogoice create <name> or /pogoplatforms create <name>.";
            else msg += " Now stand at the opposite corner and /pogoice " + (first ? "pos2" : "pos1") + ".";
            say(player, msg);
        }
    }

    /** 0.4.20: the box a create command should use: this admin's pos1/pos2 if both are set in this world
     *  (call clearPos after a successful create), else the area picked with the game's own selection tool, else null.
     *  [6] = 1 for pos1/pos2, 2 for the selection tool. */
    static int[] pickedBox(Store<EntityStore> store, Ref<EntityStore> ref, PlayerRef player, World world) {
        int[] box = selection(player.getUuid(), world.getName());
        if (box != null) {
            return new int[] { box[0], box[1], box[2], box[3], box[4], box[5], 1 };
        }
        int[] tool = gameSelection(store, ref, player);
        return tool == null ? null : new int[] { tool[0], tool[1], tool[2], tool[3], tool[4], tool[5], 2 };
    }

    static void clearPos(UUID id) { POS1.remove(id); POS2.remove(id); }

    /** 0.4.20: the area selected with the game's builder selection tool (inclusive), or null. */
    static int[] gameSelection(Store<EntityStore> store, Ref<EntityStore> ref, PlayerRef player) {
        try {
            Player p = store.getComponent(ref, Player.getComponentType());
            if (p == null) return null;
            var state = com.hypixel.hytale.builtin.buildertools.BuilderToolsPlugin.getState(p, player);
            var sel = state == null ? null : state.getSelection();
            if (sel == null || !sel.hasSelectionBounds()) return null;
            var a = sel.getSelectionMin();
            var b = sel.getSelectionMax();
            return new int[] { Math.min(a.x, b.x), Math.max(0, Math.min(a.y, b.y)), Math.min(a.z, b.z),
                Math.max(a.x, b.x), Math.min(319, Math.max(a.y, b.y)), Math.max(a.z, b.z) };
        } catch (Throwable t) {   // builder tools off or changed: just no selection
            return null;
        }
    }

    /** The box between this admin's two corners (1 block extra below, for the ice you stand on), or null. */
    static int[] selection(UUID id, String world) {
        Object[] a = POS1.get(id), b = POS2.get(id);
        if (a == null || b == null || !world.equals(a[0]) || !world.equals(b[0])) return null;
        int[] p = (int[]) a[1], q = (int[]) b[1];
        return new int[] { Math.min(p[0], q[0]), Math.max(0, Math.min(p[1], q[1]) - 1), Math.min(p[2], q[2]),
            Math.max(p[0], q[0]), Math.min(319, Math.max(p[1], q[1])), Math.max(p[2], q[2]) };
    }

    private static final class CreateCommand extends Named {
        CreateCommand() {
            super("create", "Make an arena from your pos1/pos2 box (or add a radius to scan around you) and save every ice block");
            addUsageVariant(new Extra("Make an arena: scan this many blocks around you and save every ice block",
                (st, rf, pl, wo, v) -> run(st, rf, pl, wo, v[0], v[1]), "radius", "Blocks around you to scan for ice"));
        }
        @Override protected void execute(@Nonnull CommandContext context, @Nonnull Store<EntityStore> store,
            @Nonnull Ref<EntityStore> ref, @Nonnull PlayerRef player, @Nonnull World world) {
            run(store, ref, player, world, arena.get(context), null);
        }
        private static void run(Store<EntityStore> store, Ref<EntityStore> ref, PlayerRef player, World world, String rawName, String radiusText) {
            if (!PogoAdmin.check(player)) return;   // 0.4.17: admins only
            String name = rawName.toLowerCase(Locale.ROOT);
            if (name.equals(DEFAULT_NAME)) { say(player, "\"default\" is reserved for ice outside arenas. Pick another name."); return; }
            if (!name.matches("[a-z0-9_\\-]{1,32}")) { say(player, "Use letters, numbers, - or _ for the name."); return; }
            Arena old = find(name);
            if (old != null && old.running) { say(player, "\"" + name + "\" is mid-game. /pogoice stop " + name + " first."); return; }
            boolean fromTool = false;
            Integer given = null;
            if (radiusText != null) { given = number(player, radiusText, "Radius"); if (given == null) return; }
            Arena a = new Arena(name);
            a.world = world.getName();
            if (given == null || given <= 0) {
                int[] box = pickedBox(store, ref, player, world);
                if (box == null) { say(player, "Give a radius (/pogoice create " + name + " 30), select the area with the game's selection tool, or mark a box with /pogoice pos1 and /pogoice pos2."); return; }
                fromTool = box[6] == 2;
                box = java.util.Arrays.copyOf(box, 6);
                if (box[3] - box[0] + 1 > MAX_SIDE || box[5] - box[2] + 1 > MAX_SIDE) { say(player, "That box is too big (max " + MAX_SIDE + " blocks a side)."); return; }
                a.box = box;
                a.cx = (box[0] + box[3]) / 2; a.cy = (box[1] + box[4]) / 2; a.cz = (box[2] + box[5]) / 2;
                a.radius = Math.max(box[3] - box[0], box[5] - box[2]) / 2 + 1;
            } else {
                int r = Math.max(1, Math.min(MAX_RADIUS, given));
                TransformComponent t = store.getComponent(ref, TransformComponent.getComponentType());
                if (t == null) return;
                Vector3d p = t.getPosition();
                a.cx = (int) Math.floor(p.x); a.cy = (int) Math.floor(p.y); a.cz = (int) Math.floor(p.z); a.radius = r;
            }
            if (old != null) {
                a.loseY = old.loseY; a.settings = old.settings;
                System.arraycopy(old.spectators, 0, a.spectators, 0, 4);
                System.arraycopy(old.teams, 0, a.teams, 0, 4);
                a.teamMode = old.teamMode; a.teamCount = old.teamCount;
                a.spread = old.spread; a.autoReset = old.autoReset;   // 0.4.36
            }
            long started = System.nanoTime();
            Scan scan = scan(world, a.scanBox());
            a.spots.addAll(scan.found());
            a.bounds();
            synchronized (PogoIceArena.class) { ARENAS.put(name, a); }
            reindex();
            save();
            int restored = resetNow(a, world);
            long ms = (System.nanoTime() - started) / 1_000_000;
            if (a.box != null && !fromTool) clearPos(player.getUuid());   // used up, so the selection tool works next time
            say(player, (old != null ? "Replaced" : "Created") + " arena \"" + name + "\"" + (a.box != null ? (fromTool ? " from your selection" : " from your pos1/pos2 box") : "")
                + ": " + a.spots.size() + " ice blocks on " + layers(a)
                + ", all set to full (" + restored + "). Lose height: y " + a.loseHeight() + ". Scan took " + ms + " ms."
                + (scan.unloadedSections() > 0 ? " " + scan.unloadedSections() + " chunk sections weren't loaded - stand closer and /pogoice rescan " + name + "." : ""));
            PogoLog.log("[PogoJump] ice arena " + name + " created: " + a.spots.size() + " ice, " + scan.sectionsRead()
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
            Scan scan = scan(world, a.scanBox());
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

    /** 0.4.36: /pogoice spread <arena> on|off and /pogoice autoreset <arena> on|off. */
    private static final class OnOffCommand extends Named {
        private final RequiredArg<String> value = withRequiredArg("on or off", "on or off", ON_OFF_TYPE);
        private final boolean spread;
        OnOffCommand(String name, String desc, boolean spread) { super(name, desc); this.spread = spread; }
        @Override protected void execute(@Nonnull CommandContext context, @Nonnull Store<EntityStore> store,
            @Nonnull Ref<EntityStore> ref, @Nonnull PlayerRef player, @Nonnull World world) {
            if (!PogoAdmin.check(player)) return;
            Arena a = need(player, arena.get(context));
            if (a == null) return;
            String v = value.get(context).trim().toLowerCase(Locale.ROOT);
            boolean on;
            if (v.equals("on") || v.equals("true") || v.equals("yes")) on = true;
            else if (v.equals("off") || v.equals("false") || v.equals("no")) on = false;
            else { say(player, "Use on or off."); return; }
            if (spread) {
                a.spread = on;
                say(player, "\"" + a.name + "\": spreading " + (on ? "on. A landing also cracks the 8 blocks around it (one stage less), "
                    + "and a broken red block turns the blocks around it red." : "off. Only the block you land on cracks."));
            } else {
                a.autoReset = on;
                say(player, "\"" + a.name + "\": auto reset " + (on ? "on. Perfect ice when a game starts and 3 s after it ends."
                    : "off. The ice stays as it is between games: use /pogoice reset " + a.name + ", or repair and respawn timers."));
            }
            save();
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
        SpectatorCommand() {
            super("spectator", "Set this arena's knocked-out teleport spot 1 to where you stand (add 2-4 for more spots, or clear)");
            addUsageVariant(new Extra("Set one of this arena's knocked-out teleport spots (1-4) to where you stand, or clear them",
                (st, rf, pl, wo, v) -> run(st, rf, pl, wo, v[0], v[1]), "spectator spot", "Spot 1 to 4 (out players get a random one), or clear"));
        }
        @Override protected void execute(@Nonnull CommandContext context, @Nonnull Store<EntityStore> store,
            @Nonnull Ref<EntityStore> ref, @Nonnull PlayerRef player, @Nonnull World world) {
            run(store, ref, player, world, arena.get(context), "1");
        }
        private static void run(Store<EntityStore> store, Ref<EntityStore> ref, PlayerRef player, World world, String name, String slotText) {
            if (!PogoAdmin.check(player)) return;   // 0.4.17: admins only
            Arena a = need(player, name);
            if (a == null) return;
            String which = slotText.trim().toLowerCase(Locale.ROOT);
            if (which.equals("clear")) {
                java.util.Arrays.fill(a.spectators, null);
                save();
                say(player, "Cleared \"" + a.name + "\"'s spectator spots. Out players use the server-wide spot (/pogosetspectatorteleport) or the arena edge.");
                return;
            }
            int k;
            try { k = Integer.parseInt(which); } catch (NumberFormatException ex) { k = 0; }
            if (k < 1 || k > 4) { say(player, "Spot must be 1, 2, 3, 4 or clear."); return; }
            if (!a.world.equals(world.getName())) { say(player, "Stand in the arena's world (" + a.world + ")."); return; }
            double[] spot = standingSpot(store, ref);
            if (spot == null) return;
            a.spectators[k - 1] = spot;
            save();
            say(player, String.format(Locale.ROOT, "\"%s\" spectator spot %d set to %.1f %.1f %.1f. %d spot(s) set; knocked-out players get a random one%s.",
                a.name, k, spot[0], spot[1], spot[2], a.spectatorCount(), a.teamMode ? " (in team mode they go back to their team pad instead)" : ""));
        }
    }

    private static final class GameModeCommand extends Named {
        private final RequiredArg<String> mode = withRequiredArg("game mode", "normal or team", MODE_TYPE);
        GameModeCommand() { super("setgamemode", "Normal (everyone standing on the ice plays) or team mode (players pick a team pad)"); }
        @Override protected void execute(@Nonnull CommandContext context, @Nonnull Store<EntityStore> store,
            @Nonnull Ref<EntityStore> ref, @Nonnull PlayerRef player, @Nonnull World world) {
            if (!PogoAdmin.check(player)) return;
            Arena a = need(player, arena.get(context));
            if (a == null) return;
            String m = mode.get(context).trim().toLowerCase(Locale.ROOT);
            if (!m.equals("normal") && !m.equals("team") && !m.equals("teams")) { say(player, "Mode must be normal or team."); return; }
            if (a.running) { say(player, "Mid-game. /pogoice stop " + a.name + " first."); return; }
            a.teamMode = !m.equals("normal");
            save();
            if (!a.teamMode) { say(player, "\"" + a.name + "\" is in normal mode: everyone standing on the ice when you start plays."); return; }
            int set = 0;
            for (int k = 0; k < a.teamCount; k++) if (a.teams[k] != null && a.teams[k].spot != null) set++;
            say(player, "\"" + a.name + "\" is in team mode with " + a.teamCount + " teams (" + set + " pad(s) set). "
                + "/pogoice setnumberofteams " + a.name + " <2-4>, then /pogoice setteamspawn " + a.name + " <team> <name> <radius> for each.");
        }
    }

    private static final class TeamCountCommand extends Named {
        private final RequiredArg<String> count = withRequiredArg("number of teams", "2 to 4", TEAM_COUNT_TYPE);
        TeamCountCommand() { super("setnumberofteams", "How many teams an arena's team mode has (2 to 4)"); }
        @Override protected void execute(@Nonnull CommandContext context, @Nonnull Store<EntityStore> store,
            @Nonnull Ref<EntityStore> ref, @Nonnull PlayerRef player, @Nonnull World world) {
            if (!PogoAdmin.check(player)) return;
            Arena a = need(player, arena.get(context));
            if (a == null) return;
            Integer n = number(player, count.get(context), "Teams");
            if (n == null) return;
            if (n < 2 || n > 4) { say(player, "Teams must be 2, 3 or 4."); return; }
            if (a.running) { say(player, "Mid-game. /pogoice stop " + a.name + " first."); return; }
            a.teamCount = n;
            save();
            StringBuilder missing = new StringBuilder();
            for (int k = 0; k < n; k++) if (a.teams[k] == null || a.teams[k].spot == null) missing.append(missing.length() == 0 ? "" : ", ").append(k + 1);
            say(player, "\"" + a.name + "\" now has " + n + " teams." + (missing.length() > 0 ? " No pad yet for team " + missing
                + ": /pogoice setteamspawn " + a.name + " <team> <name> <radius>." : " All pads are set.")
                + (a.teamMode ? "" : " (Turn it on with /pogoice setgamemode " + a.name + " team.)"));
        }
    }

    private static final class TeamSpawnCommand extends Named {
        private final RequiredArg<String> team = withRequiredArg("team number", "Team number 1 to 4", TEAM_NUMBER_TYPE);
        private final RequiredArg<String> teamName = withRequiredArg("team name", "Team name, e.g. Red", TEAM_NAME_TYPE);
        private final RequiredArg<Double> radius = withRequiredArg("radius", "Half the pad's width from where you stand, e.g. 2.5 for a 5 x 5 pad", ArgTypes.DOUBLE);
        TeamSpawnCommand() {
            super("setteamspawn", "Set a team's pad where you stand: players on it at start play for that team, and come back here when out");
            addUsageVariant(new Extra("Set a team's pad where you stand, with a team colour",
                (st, rf, pl, wo, v) -> {
                    Integer k = number(pl, v[1], "Team");
                    double r;
                    try { r = Double.parseDouble(v[3].trim()); } catch (NumberFormatException ex) { say(pl, "Radius must be a number, e.g. 2.5."); return; }
                    if (k != null) run(st, rf, pl, wo, v[0], k, v[2], r, v[4]);
                },
                "team number", "Team number 1 to 4", "team name", "Team name, e.g. Red", "radius", "Half the pad's width, e.g. 2.5",
                "team colour", "red, blue, green, yellow, orange, purple, pink, aqua, white, grey or a hex code like #ff8800"));
        }
        @Override protected void execute(@Nonnull CommandContext context, @Nonnull Store<EntityStore> store,
            @Nonnull Ref<EntityStore> ref, @Nonnull PlayerRef player, @Nonnull World world) {
            Integer k = number(player, team.get(context), "Team");
            if (k != null) run(store, ref, player, world, arena.get(context), k, teamName.get(context), radius.get(context), null);
        }
        private static void run(Store<EntityStore> store, Ref<EntityStore> ref, PlayerRef player, World world,
            String arenaName, int k, String rawTeamName, double r, String colourText) {
            if (!PogoAdmin.check(player)) return;
            Arena a = need(player, arenaName);
            if (a == null) return;
            if (k < 1 || k > 4) { say(player, "Team must be 1 to 4."); return; }
            String n = rawTeamName.trim();
            String chosen = null;
            if (colourText != null) {
                chosen = parseColour(colourText);
                if (chosen == null) { say(player, "Colour must be red, blue, green, yellow, orange, purple, pink, aqua, white, grey or a hex code like #ff8800."); return; }
            }
            if (!n.matches("[A-Za-z0-9_\\-]{1,16}")) { say(player, "Use letters, numbers, - or _ for the team name (up to 16)."); return; }
            if (r < 0.5 || r > 16) { say(player, "Radius must be 0.5 to 16."); return; }
            if (!a.world.equals(world.getName())) { say(player, "Stand in the arena's world (" + a.world + ")."); return; }
            if (a.running) { say(player, "Mid-game. /pogoice stop " + a.name + " first."); return; }
            double[] spot = standingSpot(store, ref);
            if (spot == null) return;
            Team t = new Team();
            t.name = n; t.spot = spot; t.radius = r;
            String colourNote = "";
            Team old = a.teams[k - 1];
            if (chosen != null) {                          // given: always used, even if another team has it
                t.colour = chosen;
                colourNote = " Team colour: " + colourText.trim().toLowerCase(Locale.ROOT) + ".";
            } else if (namedColour(n) == null) {
                if (old != null && old.colour != null) t.colour = old.colour;   // keep the colour it had
                else {
                    String[] pick = pickColour(a, k - 1);
                    t.colour = pick[1];
                    colourNote = " " + n + " isn't a colour name, so it got " + pick[0]
                        + " (add a colour to the end of the command to choose one).";
                }
            }
            a.teams[k - 1] = t;
            save();
            double side = r * 2;
            say(player, String.format(Locale.ROOT, "Team %d \"%s\" pad for \"%s\": a %.1f x %.1f block square centred where you stand (%.0f %.0f %.0f). "
                + "Players standing on it at /pogoice start play for %s, and come back here when they're out.%s%s%s",
                k, n, a.name, side, side, Math.floor(spot[0]), Math.floor(spot[1]), Math.floor(spot[2]), n,
                k > a.teamCount ? " Note: only teams 1-" + a.teamCount + " play (/pogoice setnumberofteams " + a.name + " " + k + ")." : "",
                a.teamMode ? "" : " Turn team mode on with /pogoice setgamemode " + a.name + " team.", colourNote));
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
        RepairCommand() { super("repair", "Cracked ice heals 1 stage every N s nobody cracks it (\"default\" = ice outside arenas)", true); }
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
        RespawnCommand() {
            super("respawn", "Gone ice comes back full after N s (add green/yellow/red for another stage; \"default\" = ice outside arenas)", true);
            addUsageVariant(new Extra("Gone ice comes back after N s at a chosen stage", true,
                (st, rf, pl, wo, v) -> { Integer n = number(pl, v[1], "Seconds"); if (n != null) run(pl, v[0], n, v[2]); },
                "seconds", "Seconds until gone ice comes back (0 = never)", "stage", "full, green, yellow or red"));
        }
        @Override protected void execute(@Nonnull CommandContext context, @Nonnull Store<EntityStore> store,
            @Nonnull Ref<EntityStore> ref, @Nonnull PlayerRef player, @Nonnull World world) {
            run(player, arena.get(context), seconds.get(context), "full");
        }
        private static void run(PlayerRef player, String name, int secondsIn, String stageText) {
            if (!PogoAdmin.check(player)) return;   // 0.4.17: admins only
            int secs = Math.max(0, Math.min(36000, secondsIn));
            int st = PogoIce.parseStage(stageText);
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
        StartCommand() {
            super("start", "Reset an arena and start a " + DEFAULT_SECONDS + " s game (add a number for another length)");
            addUsageVariant(new Extra("Reset an arena and start a game this many seconds long",
                (st, rf, pl, wo, v) -> { Integer n = number(pl, v[1], "Seconds"); if (n != null) run(st, rf, pl, wo, v[0], n); },
                "seconds", "Game length in seconds"));
        }
        @Override protected void execute(@Nonnull CommandContext context, @Nonnull Store<EntityStore> store,
            @Nonnull Ref<EntityStore> ref, @Nonnull PlayerRef player, @Nonnull World world) {
            run(store, ref, player, world, arena.get(context), DEFAULT_SECONDS);
        }
        private static void run(Store<EntityStore> store, Ref<EntityStore> ref, PlayerRef player, World world, String name, int secondsIn) {
            if (!PogoAdmin.check(player)) return;   // 0.4.17: admins only
            Arena a = need(player, name);
            if (a == null) return;
            if (!a.world.equals(world.getName())) { say(player, "Run this in the arena's world (" + a.world + ")."); return; }
            if (a.spots.isEmpty()) { say(player, "\"" + a.name + "\" has no ice. Build it, then /pogoice rescan " + a.name + "."); return; }
            if (a.running) { say(player, "A game is already running (/pogoice stop " + a.name + ")."); return; }
            int secs = Math.max(10, Math.min(3600, secondsIn));
            if (a.autoReset) resetNow(a, world);   // 0.4.36: auto reset off: play on the ice as it is
            a.alive.clear(); a.players.clear(); a.names.clear(); a.points.clear(); a.kos.clear();
            a.iceBroken.clear(); a.stomps.clear(); a.lastHole.clear(); a.outTeleportAt.clear();
            a.outOrder.clear(); a.stompPaid.clear(); a.golds.clear(); a.goldSpot = null;
            a.offPogoSince.clear(); a.offPogoShown.clear(); a.lostPogo.clear();
            a.teamOf.clear(); a.teamsInPlay.clear(); a.startSpot.clear(); a.entryGraceUntil = 0;
            a.teamGame = a.teamMode;
            List<Integer> pads = new ArrayList<>();
            if (a.teamGame) {
                for (int k = 0; k < a.teamCount; k++) if (a.teams[k] != null && a.teams[k].spot != null) pads.add(k);
                if (pads.isEmpty()) {
                    say(player, "\"" + a.name + "\" is in team mode but has no team pads. /pogoice setteamspawn " + a.name
                        + " <team> <name> <radius>, or /pogoice setgamemode " + a.name + " normal.");
                    return;
                }
            }
            for (PlayerRef p : Universe.get().getPlayers()) {
                Ref<EntityStore> r = p.getReference();
                if (r == null || !r.isValid() || r.getStore() != store) continue;
                TransformComponent t = store.getComponent(r, TransformComponent.getComponentType());
                if (t == null) continue;
                if (isPlaying(p.getUuid())) continue;
                if (a.teamGame) {
                    Integer on = null;
                    for (int k : pads) if (a.teams[k].on(t.getPosition())) { on = k; break; }
                    if (on == null) continue;
                    a.teamOf.put(p.getUuid(), on);
                    if (!a.teamsInPlay.contains(on)) a.teamsInPlay.add(on);
                } else if (!a.contains(t.getPosition(), 0.5, 6)) continue;
                a.alive.add(p.getUuid());
                a.players.put(p.getUuid(), r);
                a.names.put(p.getUuid(), p.getUsername());
            }
            if (a.alive.isEmpty()) {
                say(player, a.teamGame ? "Nobody is standing on a team pad for \"" + a.name + "\"." : "Nobody is standing in \"" + a.name + "\".");
                a.teamGame = false;
                return;
            }
            if (a.teamGame) {
                java.util.Collections.sort(a.teamsInPlay);
                placeTeams(a, store, world);
            }
            if (!a.players.containsKey(player.getUuid())) {   // the host sees the titles and HUD too
                a.players.put(player.getUuid(), ref);
                a.names.put(player.getUuid(), player.getUsername());
            }
            a.startedWith = a.alive.size();
            long now = System.nanoTime();
            a.goAt = now + COUNTDOWN_NANOS;
            for (UUID id : a.alive) AUTO_MOUNTS.put(id, new AutoMount(a.goAt + 3_000_000_000L));   // 0.4.38: everyone on a pogo
            a.nextGoldAt = a.goAt + GOLD_EVERY_NANOS;
            a.endAt = a.goAt + secs * 1_000_000_000L;
            a.lastAnnounced = -1;
            a.lastCountdown = -1;
            a.resultsUntil = 0;
            a.running = true;
            if (a.teamGame) {
                StringBuilder line = new StringBuilder();
                for (int k : a.teamsInPlay) line.append(line.length() == 0 ? "" : ", ").append(teamName(a, k)).append(" (").append(teamSize(a, k)).append(')');
                tell(a, "Team ice arena! " + line + " - " + secs + " s. Get on your pogo; the ice can't break until GO.");
                for (Map.Entry<UUID, Integer> e : a.teamOf.entrySet()) {
                    PlayerRef p = refOf(a.players.get(e.getKey()));
                    if (p != null) p.sendMessage(Message.raw("[Ice Arena] You're on " + teamName(a, e.getValue()) + "!").color(teamColour(a, e.getValue())));
                }
            } else {
                tell(a, "Ice arena! " + a.startedWith + " player(s), " + secs + " s. The ice can't break until GO.");
            }
            PogoLog.log("[PogoJump] ice arena " + a.name + " starting: " + a.startedWith + " players" + (a.teamGame ? " in "
                + a.teamsInPlay.size() + " teams" : "") + ", " + secs + " s");
        }
    }

    /** 0.4.20: teleport each team onto standable ice (any height) in the part of the arena nearest its own pad,
     *  spread out, facing the middle. */
    private static void placeTeams(Arena a, Store<EntityStore> store, World world) {
        // Any ice you can stand on, at any height: nothing solid (ice or anything else) in the 2 blocks
        // above it. So players only ever land on ice, never in the air or inside a stack.
        Set<Long> ice = new HashSet<>();
        for (int[] s : a.spots) ice.add(key(s[0], s[1], s[2]));
        SectionReader blocks = world == null ? null : new SectionReader(world.getChunkStore());
        List<int[]> top = new ArrayList<>();
        for (int[] s : a.spots) {
            boolean clear = true;
            for (int up = 1; up <= 2 && clear; up++) {
                int y = s[1] + up;
                if (ice.contains(key(s[0], y, s[2]))) clear = false;
                else if (blocks != null && y < 320 && blocks.hasStorageInMemory(s[0], y, s[2])
                    && SpawnPogoInteraction.isSolid(blocks.getBlock(s[0], y, s[2]))) clear = false;
            }
            if (clear) top.add(s);
        }
        if (top.isEmpty()) top = new ArrayList<>(a.spots);
        double mx = (a.minX + a.maxX + 1) / 2.0, mz = (a.minZ + a.maxZ + 1) / 2.0;
        int teams = a.teamsInPlay.size();
        java.util.Random rnd = new java.util.Random();
        List<double[]> taken = new ArrayList<>();
        for (int ti = 0; ti < teams; ti++) {
            int k = a.teamsInPlay.get(ti);
            List<UUID> members = new ArrayList<>();
            for (Map.Entry<UUID, Integer> e : a.teamOf.entrySet()) if (e.getValue() == k) members.add(e.getKey());
            // Each team's share of the ice is the part closer to its own pad than to any other team's pad.
            List<int[]> slice = new ArrayList<>();
            for (int[] s : top) {
                int nearest = -1;
                double bestD = Double.MAX_VALUE;
                for (int other : a.teamsInPlay) {
                    double[] pad = a.teams[other].spot;
                    double d = Math.hypot(pad[0] - (s[0] + 0.5), pad[2] - (s[2] + 0.5));
                    if (d < bestD) { bestD = d; nearest = other; }
                }
                if (teams == 1 || nearest == k) slice.add(s);
            }
            if (slice.size() < members.size()) slice = new ArrayList<>(top);
            java.util.Collections.shuffle(slice, rnd);
            for (UUID id : members) {
                int[] pick = null;
                for (int pass = 0; pass < 3 && pick == null; pass++) {
                    for (int[] s : slice) {
                        boolean edge = s[0] == a.minX || s[0] == a.maxX || s[2] == a.minZ || s[2] == a.maxZ;
                        if (pass == 0 && edge) continue;
                        double need = pass == 2 ? 0 : 2.5;
                        boolean clear = true;
                        for (double[] t : taken) if (Math.hypot(t[0] - (s[0] + 0.5), t[2] - (s[2] + 0.5)) < need) { clear = false; break; }
                        if (clear) { pick = s; break; }
                    }
                }
                if (pick == null) pick = top.get(rnd.nextInt(top.size()));
                double x = pick[0] + 0.5, y = pick[1] + 1.05, z = pick[2] + 0.5;
                float yaw = (float) Math.atan2(-(mx - x), -(mz - z));   // yaw 0 looks toward -Z
                double[] spot = { x, y, z, yaw };
                taken.add(spot);
                a.startSpot.put(id, spot);
                Ref<EntityStore> r = a.players.get(id);
                if (r != null && r.isValid())
                    store.putComponent(r, Teleport.getComponentType(), Teleport.createExact(new Vector3d(x, y, z),
                        new Rotation3f(0f, yaw, 0f), new Rotation3f(0f, yaw, 0f)));
            }
        }
        a.entryGraceUntil = System.nanoTime() + 1_500_000_000L;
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
            double[] spot = spectatorFor(a, null);
            StringBuilder teamInfo = new StringBuilder();
            if (a.teamMode) {
                teamInfo.append(" | team mode, ").append(a.teamCount).append(" teams:");
                for (int k = 0; k < a.teamCount; k++) {
                    Team t = a.teams[k];
                    teamInfo.append(' ').append(k + 1).append('=').append(t == null || t.spot == null ? "(no pad)"
                        : t.name + String.format(Locale.ROOT, "@%.0f,%.0f,%.0f r%.1f", Math.floor(t.spot[0]), Math.floor(t.spot[1]), Math.floor(t.spot[2]), t.radius));
                }
            } else teamInfo.append(" | normal mode");
            int[] b = a.scanBox();
            say(player, "\"" + a.name + "\" in " + a.world + " | " + (a.box != null ? "box " + b[0] + " " + b[1] + " " + b[2] + " to " + b[3] + " " + b[4] + " " + b[5]
                : "centre " + a.cx + " " + a.cy + " " + a.cz + ", radius " + a.radius)
                + " | " + a.spots.size() + " ice on " + layers(a) + " | out below y " + a.loseHeight()
                + " | spectators to " + String.format(Locale.ROOT, "%.1f %.1f %.1f", spot[0], spot[1], spot[2])
                + (a.hasSpectator() ? " (one of the arena's " + a.spectatorCount() + ")" : spectatorSpot != null && a.world.equals(spectatorWorld) ? " (server-wide)" : " (arena edge)")
                + teamInfo
                + " | spreading " + (a.spread ? "on" : "off") + ", auto reset " + (a.autoReset ? "on" : "off")   // 0.4.36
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
