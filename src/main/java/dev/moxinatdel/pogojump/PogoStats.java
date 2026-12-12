package dev.moxinatdel.pogojump;

import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 0.3.73: the server's pogo records, kept for every player who has ever ridden (online or not),
 * by UUID with their last known name for display. Saved to stats.txt in the plugin data folder.
 *
 * Six boards: Score (best series), Height (best bounce), Kills (hostile mobs stomped to death),
 * Distance (blocks travelled on a pogo), Streak (best run of perfect bounces) and Launches (players
 * and friendly mobs stomped into the air). Ties go to whoever got there first. Players banned with
 * Hytale's /ban are hidden (not deleted), and leaderboard.properties sets the minimum to show up.
 */
final class PogoStats {
    private PogoStats() { }

    enum Stat {
        // 0.3.75: renamed boards (ids unchanged so saved stats carry over) and a Coins Earned board.
        SCORE("score", "Best Run", "pts", true,
            "Your best single ride: highest point reached + 10 for every flip."),
        HEIGHT("height", "Jump Height", "blocks", true,
            "The highest single jump, in blocks."),
        KILLS("kills", "Pogo Kills", "kills", false,
            "Mobs and players finished off by landing on them."),
        DISTANCE("distance", "Distance Traversed", "blocks", false,
            "Total ground covered while bouncing."),
        STREAK("streak", "Boost Streak", "perfect", true,
            "Most perfect (boosted) bounces in a row."),
        LAUNCHES("launches", "Friendly Launches", "launches", false,
            "Times you sent a friendly player or mob flying."),
        COINS("coins", "Coins Earned", "coins", false,
            "Every coin earned on a pogo. Spending them doesn't lower it.");

        final String id, label, unit, desc;
        /** true = a best-ever value (a new record each time it's beaten); false = a running total. */
        final boolean best;
        Stat(String id, String label, String unit, boolean best, String desc) {
            this.id = id; this.label = label; this.unit = unit; this.best = best; this.desc = desc;
        }

        static Stat of(String s) {
            if (s == null) return null;
            for (Stat st : values()) if (st.id.equalsIgnoreCase(s.trim())) return st;
            return null;
        }
    }

    static final class Entry {
        volatile String name;
        final long[] value = new long[Stat.values().length];
        final long[] setAt = new long[Stat.values().length];   // epoch ms the value was reached (ties)
        Entry(String name) { this.name = name; }
    }

    record Row(UUID id, String name, long value, int rank) {}

    private static final Map<UUID, Entry> ENTRIES = new ConcurrentHashMap<>();
    static int playerCount() { return ENTRIES.size(); }   // 0.4.50: start-up line
    private static final Map<Stat, Long> MIN = new EnumMap<>(Stat.class);
    private static final Map<Stat, UUID> HOLDER = new EnumMap<>(Stat.class);
    private static volatile boolean dirty;
    private static Path dir, file;

    // ------------------------------------------------------------ files

    static synchronized void init(Path dataDirectory) {
        if (dataDirectory == null) return;
        dir = dataDirectory;
        file = dataDirectory.resolve("stats.txt");
        loadConfig();
        ENTRIES.clear();
        try {
            if (Files.exists(file)) {
                for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                    String[] p = line.split("\t");
                    if (p.length < 2 || line.startsWith("#")) continue;
                    try {
                        Entry e = new Entry(p[1]);
                        for (int i = 0; i < Stat.values().length && 2 + i < p.length; i++) {
                            String[] vt = p[2 + i].split(",");
                            e.value[i] = Long.parseLong(vt[0]);
                            e.setAt[i] = vt.length > 1 ? Long.parseLong(vt[1]) : 0;
                        }
                        ENTRIES.put(UUID.fromString(p[0]), e);
                    } catch (RuntimeException bad) { /* skip a broken line */ }
                }
            }
            PogoLog.log("[PogoJump] pogo stats loaded: " + ENTRIES.size() + " players");
        } catch (IOException ex) {
            PogoLog.log("[PogoJump] could not read " + file + ": " + ex);
        }
        for (Stat s : Stat.values()) HOLDER.put(s, computeHolder(s));
        Thread saver = new Thread(() -> {
            while (true) {
                try { Thread.sleep(30_000); } catch (InterruptedException e) { return; }
                if (dirty) save();
            }
        }, "PogoJump-stats-save");
        saver.setDaemon(true);
        saver.start();
    }

    private static void loadConfig() {
        Path cfg = dir.resolve("leaderboard.properties");
        Properties p = new Properties();
        // Defaults: one completed point/kill/launch, 5 blocks high, 50 blocks travelled, a streak of 2.
        long[] def = { 1, 5, 1, 50, 2, 1, 1 };
        for (Stat s : Stat.values()) p.setProperty("min." + s.id, Long.toString(def[s.ordinal()]));
        try {
            if (Files.exists(cfg)) try (var in = Files.newBufferedReader(cfg, StandardCharsets.UTF_8)) { p.load(in); }
            else {
                Files.createDirectories(dir);
                try (var out = Files.newBufferedWriter(cfg, StandardCharsets.UTF_8)) {
                    p.store(out, "PogoJump leaderboard: the minimum a player needs on each board to be listed");
                }
            }
        } catch (IOException ex) {
            PogoLog.log("[PogoJump] could not read leaderboard.properties: " + ex);
        }
        for (Stat s : Stat.values()) {
            try { MIN.put(s, Long.parseLong(p.getProperty("min." + s.id).trim())); }
            catch (RuntimeException ex) { MIN.put(s, def[s.ordinal()]); }
        }
    }

    static synchronized void save() {
        if (file == null) return;
        dirty = false;
        StringBuilder out = new StringBuilder("# uuid\tname\tscore\theight\tkills\tdistance\tstreak\tlaunches (value,epochMs)\n");
        for (var e : ENTRIES.entrySet()) {
            out.append(e.getKey()).append('\t').append(e.getValue().name.replace('\t', ' '));
            for (int i = 0; i < Stat.values().length; i++)
                out.append('\t').append(e.getValue().value[i]).append(',').append(e.getValue().setAt[i]);
            out.append('\n');
        }
        try {
            Files.createDirectories(file.getParent());
            Path tmp = file.resolveSibling("stats.txt.tmp");
            Files.writeString(tmp, out.toString(), StandardCharsets.UTF_8);
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException ex) {
            dirty = true;
            PogoLog.log("[PogoJump] could not write " + file + ": " + ex);
        }
    }

    /** A copy of stats.txt as stats_backup_<date>.txt before a wipe. Returns the backup's name. */
    private static synchronized String backup() {
        save();
        if (file == null || !Files.exists(file)) return null;
        String name = "stats_backup_" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss")) + ".txt";
        try {
            Files.copy(file, file.resolveSibling(name), StandardCopyOption.REPLACE_EXISTING);
            return name;
        } catch (IOException ex) {
            PogoLog.log("[PogoJump] could not back up stats: " + ex);
            return null;
        }
    }

    // ------------------------------------------------------------ recording

    private static Entry entry(UUID id, String name) {
        Entry e = ENTRIES.computeIfAbsent(id, k -> new Entry(name == null ? "?" : name));
        if (name != null && !name.equals(e.name)) e.name = name;
        return e;
    }

    /** A best-ever stat (score, height, streak): kept if higher. quiet = no announcement (seeding). */
    static void best(UUID id, String name, Stat s, long v, boolean quiet) {
        if (id == null || v <= 0) return;
        Entry e = entry(id, name);
        synchronized (e) {
            if (v <= e.value[s.ordinal()]) return;
            e.value[s.ordinal()] = v;
            e.setAt[s.ordinal()] = System.currentTimeMillis();
        }
        dirty = true;
        recheck(s, id, quiet);
    }

    /** A running total (kills, distance, launches). */
    static void add(UUID id, String name, Stat s, long delta) {
        if (id == null || delta <= 0) return;
        Entry e = entry(id, name);
        synchronized (e) {
            e.value[s.ordinal()] += delta;
            e.setAt[s.ordinal()] = System.currentTimeMillis();
        }
        dirty = true;
        recheck(s, id, false);
    }

    static long get(UUID id, Stat s) {
        Entry e = id == null ? null : ENTRIES.get(id);
        return e == null ? 0 : e.value[s.ordinal()];
    }

    // ------------------------------------------------------------ ranking

    static boolean banned(UUID id) {
        try {
            var acm = com.hypixel.hytale.server.core.modules.accesscontrol.AccessControlModule.get();
            return acm != null && acm.isBanned(id);
        } catch (RuntimeException | LinkageError ex) {
            return false;   // no ban module (or another plugin replaced it): show everyone
        }
    }

    /** Everyone who qualifies for this board, best first (ties: earliest first), banned players hidden. */
    static List<Row> ranking(Stat s) {
        int i = s.ordinal();
        long min = MIN.getOrDefault(s, 1L);
        List<Map.Entry<UUID, Entry>> list = new ArrayList<>();
        for (var e : ENTRIES.entrySet()) {
            if (e.getValue().value[i] >= Math.max(1, min) && !banned(e.getKey())) list.add(e);
        }
        list.sort(Comparator.<Map.Entry<UUID, Entry>>comparingLong(e -> -e.getValue().value[i])
            .thenComparingLong(e -> e.getValue().setAt[i]));
        List<Row> rows = new ArrayList<>(list.size());
        for (int r = 0; r < list.size(); r++) {
            var e = list.get(r);
            rows.add(new Row(e.getKey(), e.getValue().name, e.getValue().value[i], r + 1));
        }
        return rows;
    }

    static long min(Stat s) { return MIN.getOrDefault(s, 1L); }

    private static UUID computeHolder(Stat s) {
        List<Row> r = ranking(s);
        return r.isEmpty() ? null : r.get(0).id();
    }

    /** True if this player is #1 on any board (they wear the crown while riding). */
    /** 0.3.81: the first board (in board order) this player is #1 on, or null. */
    static Stat recordStat(UUID id) {
        if (id == null) return null;
        synchronized (HOLDER) {
            for (Stat s : Stat.values()) if (id.equals(HOLDER.get(s))) return s;
        }
        return null;
    }

    static boolean holdsRecord(UUID id) {
        if (id == null) return false;
        synchronized (HOLDER) { return HOLDER.containsValue(id); }
    }

    /** After a change: did the #1 spot move (or a best-ever record go up)? Tell everyone on a pogo. */
    private static void recheck(Stat s, UUID changed, boolean quiet) {
        UUID before, after;
        synchronized (HOLDER) {
            before = HOLDER.get(s);
            after = computeHolder(s);
            HOLDER.put(s, after);
        }
        if (quiet || after == null || !after.equals(changed)) return;
        boolean newHolder = !after.equals(before);
        if (!newHolder && !s.best) return;   // a running total only announces when someone takes #1
        Entry e = ENTRIES.get(after);
        if (e == null) return;
        long v = e.value[s.ordinal()];
        String what = switch (s) {
            case SCORE -> "Best Run record: " + v + " points";
            case HEIGHT -> "Jump Height record: " + v + " blocks";
            case STREAK -> "Boost Streak record: " + v + " in a row";
            case KILLS -> "the lead in Pogo Kills (" + v + ")";
            case DISTANCE -> "the lead in Distance Traversed (" + String.format(Locale.ROOT, "%,d", v) + " blocks)";
            case LAUNCHES -> "the lead in Friendly Launches (" + v + ")";
            case COINS -> "the lead in Coins Earned (" + v + ")";
        };
        String text = e.name + (s.best ? " just set a new " : " just took ") + what + "!";
        String title = s.best ? "NEW RECORD!" : "NEW LEADER!";
        String sub = e.name + "  -  " + s.label + ": " + unitText(s, v);
        // A height or streak record climbs block by block / bounce by bounce: wait until it has
        // stopped changing for a moment and announce only the final value.
        Object token = new Object();
        PENDING.put(s, token);
        PENDING_TEXT.put(s, new String[] { text, title, sub });
        SCHEDULER.schedule(() -> {
            if (PENDING.remove(s, token)) {
                String[] t = PENDING_TEXT.remove(s);
                if (t != null) announce(t[0], t[1], t[2]);
            }
        }, ANNOUNCE_SETTLE_MS, java.util.concurrent.TimeUnit.MILLISECONDS);
    }

    private static final long ANNOUNCE_SETTLE_MS = 3000;
    private static final Map<Stat, Object> PENDING = new ConcurrentHashMap<>();
    private static final Map<Stat, String[]> PENDING_TEXT = new ConcurrentHashMap<>();
    private static final java.util.concurrent.ScheduledExecutorService SCHEDULER =
        java.util.concurrent.Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "PogoJump-announce");
            t.setDaemon(true);
            return t;
        });

    /** Only players currently on a pogo see record announcements. */
    /** 0.3.75: a small title card too (not for players in a live ice arena game, so it never
     *  covers the countdown or OUT! titles). */
    static void announce(String text, String title, String sub) {
        PogoLog.log("[PogoJump] record: " + text);
        for (PlayerRef p : Universe.get().getPlayers()) {
            if (!PogoRide.isRidingNow(p.getUuid())) continue;
            p.sendMessage(Message.raw("[PogoJump] " + text));
            if (title == null || PogoIceArena.isPlaying(p.getUuid())) continue;
            try {
                com.hypixel.hytale.server.core.util.EventTitleUtil.hideEventTitleFromPlayer(p, 0f);
                com.hypixel.hytale.server.core.util.EventTitleUtil.showEventTitleToPlayer(p, Message.raw(title),
                    Message.raw(sub), com.hypixel.hytale.protocol.packets.interface_.EventTitleStyle.Default, null, 2.5f, 0.15f, 0.5f);
            } catch (RuntimeException ignored) { }
        }
    }

    // ------------------------------------------------------------ resets

    /** Remove one player's leaderboard entries. */
    static void resetPlayer(UUID id) {
        if (ENTRIES.remove(id) != null) {
            dirty = true;
            synchronized (HOLDER) { for (Stat s : Stat.values()) HOLDER.put(s, computeHolder(s)); }
        }
    }

    /** Wipe every board. Returns the backup file name (or null). */
    static String resetAll() {
        String b = backup();
        ENTRIES.clear();
        dirty = true;
        synchronized (HOLDER) { HOLDER.clear(); }
        save();
        return b;
    }

    // ------------------------------------------------------------ 0.3.76 test dummies

    private static final String[] DUMMY_NAMES = { "Test Dummy Gold", "Test Dummy Silver", "Test Dummy Bronze", "Test Dummy Four", "Test Dummy Five" };
    /** Multiples of your own value: three above you, two below, so you land 4th. */
    private static final double[] DUMMY_SCALE = { 1.6, 1.3, 1.1, 0.7, 0.4 };
    private static final long[] DUMMY_FALLBACK = { 200, 120, 6, 1500, 8, 6, 150 };   // when your own value is 0

    private static UUID dummyId(int i) { return UUID.nameUUIDFromBytes(("pogojump-test-dummy-" + i).getBytes(StandardCharsets.UTF_8)); }

    /** Adds the 5 dummies (true) or removes them if they're already there (false). No announcements. */
    static boolean toggleDummies(UUID around) {
        boolean present = ENTRIES.containsKey(dummyId(0));
        if (present) {
            for (int i = 0; i < DUMMY_NAMES.length; i++) ENTRIES.remove(dummyId(i));
        } else {
            long now = System.currentTimeMillis();
            Entry me = ENTRIES.get(around);
            for (int i = 0; i < DUMMY_NAMES.length; i++) {
                Entry e = new Entry(DUMMY_NAMES[i]);
                for (Stat st : Stat.values()) {
                    long mine = me == null ? 0 : me.value[st.ordinal()];
                    long base = mine > 0 ? mine : DUMMY_FALLBACK[st.ordinal()];
                    e.value[st.ordinal()] = Math.max(min(st), Math.round(base * DUMMY_SCALE[i]));
                    e.setAt[st.ordinal()] = now;
                }
                ENTRIES.put(dummyId(i), e);
            }
        }
        dirty = true;
        synchronized (HOLDER) { for (Stat st : Stat.values()) HOLDER.put(st, computeHolder(st)); }
        save();
        return !present;
    }

    /** Clear one board. Returns the backup file name (or null). */
    static String resetStat(Stat s) {
        String b = backup();
        for (Entry e : ENTRIES.values()) synchronized (e) { e.value[s.ordinal()] = 0; e.setAt[s.ordinal()] = 0; }
        dirty = true;
        synchronized (HOLDER) { HOLDER.put(s, null); }
        save();
        return b;
    }

    static String unitText(Stat s, long v) {
        return switch (s) {
            case SCORE -> v + " pts";
            case HEIGHT -> v + " blocks";
            case KILLS -> v + (v == 1 ? " kill" : " kills");
            case DISTANCE -> String.format(Locale.ROOT, "%,d blocks", v);
            case STREAK -> v + " in a row";
            case LAUNCHES -> v + (v == 1 ? " launch" : " launches");
            case COINS -> String.format(Locale.ROOT, "%,d", v) + (v == 1 ? " coin" : " coins");
        };
    }
}
