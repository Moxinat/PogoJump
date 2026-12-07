package dev.moxinatdel.pogojump;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 0.3.75: pogo trails you can pick on the Customize tab (bought with coins), separate from the skin.
 * 0.3.76: None is first and everyone's default; Xmas is a mixed trail (flakes, gumdrops, stars) for any pogo.
 */
final class PogoTrails {
    private PogoTrails() { }

    record Trail(String id, String name, String system, int price) {}

    static final String DEFAULT = "none";
    static final List<Trail> ALL = List.of(
        new Trail(DEFAULT, "None", null, 0),
        new Trail("xmas", "Xmas", "PogoJump_Trail_Xmas", 0),
        new Trail("candy_cane", "Snowflakes", "PogoJump_Trail_CandyCane", 40),
        new Trail("stars", "Starlight", "PogoJump_Trail_Stars", 60),
        new Trail("gingerbread", "Gumdrops", "PogoJump_Trail_Gingerbread", 90),
        new Trail("snowman", "Snowfall", "PogoJump_Trail_Snow", 120),
        new Trail("reindeer", "Sleigh Dust", "PogoJump_Trail_Sleigh", 100),   // 0.4.24: the game's treasure sparkle in gold
        new Trail("santa", "Santa Sparkle", "PogoJump_Trail_Santa", 150),     // 0.4.25: red, white and gold sparkles
        new Trail("elf", "Elf Magic", "PogoJump_Trail_Elf", 120),             // 0.4.27: green and gold sparkles, red and green gumdrops
        new Trail("present", "Gift Wrap", "PogoJump_Trail_Present", 120),     // 0.4.30: gold and white ribbon sparkles, green twinkles
        new Trail("tree", "Tinsel", "PogoJump_Trail_Tree", 120),              // 0.4.31: red, gold and green tinsel sparkles
        // 0.4.39: 15 more, made from the game's own particle textures (tools/make_trails.py).
        new Trail("fireflies", "Fireflies", "PogoJump_Trail_Fireflies", 140),
        new Trail("flames", "Flames", "PogoJump_Trail_Flames", 180),
        new Trail("water", "Water Splash", "PogoJump_Trail_Water", 130),
        new Trail("aurora", "Northern Lights", "PogoJump_Trail_Aurora", 240),
        new Trail("leaves", "Autumn Leaves", "PogoJump_Trail_Leaves", 110),
        new Trail("lightning", "Lightning", "PogoJump_Trail_Lightning", 210),
        new Trail("bubbles", "Bubbles", "PogoJump_Trail_Bubbles", 80),
        new Trail("blossom", "Cherry Blossom", "PogoJump_Trail_Blossom", 150),
        new Trail("frost", "Frost Shards", "PogoJump_Trail_Frost", 160),
        new Trail("slime", "Toxic Slime", "PogoJump_Trail_Slime", 120),
        new Trail("void", "Void", "PogoJump_Trail_Void", 190),
        new Trail("confetti", "Confetti", "PogoJump_Trail_Confetti", 100),
        new Trail("hearts", "Hearts", "PogoJump_Trail_Hearts", 90),
        new Trail("rainbow", "Rainbow", "PogoJump_Trail_Rainbow", 260),
        new Trail("butterflies", "Butterflies", "PogoJump_Trail_Butterflies", 170));

    /** 0.3.78: the trail a festive skin switches to when you equip it (null = leave the trail alone). */
    static String forTheme(PogoSounds.Theme theme) {
        if (theme == null) return null;
        return switch (theme) {
            case GINGERBREAD -> "gingerbread";
            case SNOWMAN -> "snowman";
            case CANDY_CANE -> "candy_cane";
            case REINDEER -> "reindeer";
            case SANTA -> "santa";
            case ELF -> "elf";
            case PRESENT -> "present";
            case TREE -> "tree";
            default -> null;
        };
    }

    static Optional<Trail> get(String id) {
        return ALL.stream().filter(t -> t.id().equals(id)).findFirst();
    }

    /** Each rider's chosen trail id (set on mount and when changed in the menu). */
    private static final Map<UUID, String> CHOSEN = new ConcurrentHashMap<>();

    static void set(UUID player, String trailId) {
        if (player != null) CHOSEN.put(player, trailId == null || get(trailId).isEmpty() ? DEFAULT : trailId);
    }

    static String chosen(UUID player) { return player == null ? DEFAULT : CHOSEN.getOrDefault(player, DEFAULT); }

    /** The particle system to put on the ride model, or null for none. */
    static String systemFor(UUID player) {
        String id = chosen(player);
        return get(id).map(Trail::system).orElse(null);
    }
}
