package dev.moxinatdel.pogojump;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 0.4.41: the riding sounds you can buy and put in the four sound slots on the Customize tab.
 *
 * Slots (what plays when):
 *   BOUNCE - every take-off (the boing)
 *   BOOST  - on a boost, on top of the bounce
 *   EXTRA  - every take-off, the skin's add-on (jingle, crunch, snow...)
 *   SPRINT - every take-off in sprint mode (the sleigh bells)
 * Any owned sound can go in any slot, or the slot can be Disabled. A sound can be a bundle of
 * several sound events played together (the boosts). Coin, record, stomp, wipeout and ice sounds
 * are not in here: they never change.
 *
 * A sound is owned if it's free, bought, comes with a skin you own (that skin's default slots),
 * or comes with a trail you own (its matching sound).
 */
final class PogoSoundShop {
    private PogoSoundShop() { }

    /** 0.4.46: LAND - plays when you touch down (the Christmas Tree's hit); the others play as you take off. */
    enum Slot { BOUNCE, BOOST, EXTRA, SPRINT, LAND }
    static final int SLOTS = Slot.values().length;

    /** boostOnlyEveryMs > 0: only plays on a boost, and at most once per that long (the ho-ho-ho).
     *  0.4.42: randomEvent plays now and then as well, at most once per randomEveryMs (the reindeer's grunt).
     *  0.4.46: what plays on landing is now its own slot (LAND), so any sound can be a landing sound. */
    record Sound(String id, String name, int price, long boostOnlyEveryMs, String[] events,
                 String randomEvent, long randomEveryMs) {
        Sound(String id, String name, int price, long boostOnlyEveryMs, String... events) {
            this(id, name, price, boostOnlyEveryMs, events, null, 0);
        }
        Sound sometimes(String event, long everyMs) { return new Sound(id, name, price, boostOnlyEveryMs, events, event, everyMs); }
    }

    /** 0.4.42: chance per take-off that a waiting random sound plays (once its cooldown is over). */
    static final double RANDOM_CHANCE = 0.2;

    static final String OFF = "off";

    static final List<Sound> ALL = List.of(
        // the pogo's own sounds
        new Sound("boing", "Boing", 0, 0, PogoSounds.JUMP),
        new Sound("classic_boost", "Classic Boost", 0, 0, PogoSounds.BOOST_SPRING, PogoSounds.BOOST_JUMP, PogoSounds.BOOST_WOOSH),
        new Sound("festive_boost", "Festive Boost", 100, 0, PogoSounds.BOOST_SPRING, PogoSounds.BOOST_JUMP, PogoSounds.FESTIVE_WOOSH),
        // the festive skins' sounds (free with the skin)
        new Sound("jingle", "Jingle Bell", 60, 0, PogoSounds.CANDY_CANE_BOUNCE),
        new Sound("sleigh", "Sleigh Bells", 80, 0, PogoSounds.CANDY_CANE_SPRINT),
        new Sound("crunch", "Gingerbread Crunch", 80, 0, PogoSounds.GINGERBREAD_BOUNCE),
        new Sound("snow_crunch", "Snow Crunch", 80, 0, PogoSounds.SNOWMAN_BOUNCE),
        new Sound("elf_bell", "Elf Bell", 120, 0, "SFX_PogoJump_ElfBell"),
        new Sound("hohoho", "Ho Ho Ho", 150, 60_000, "SFX_PogoJump_HoHoHo"),
        // 0.4.42: DEL's own sounds for the Reindeer, Christmas Tree and Present pogos
        new Sound("hooves", "Reindeer Hooves", 120, 0, "SFX_PogoJump_Reindeer_Clop")
            .sometimes("SFX_PogoJump_Reindeer_Call", 60_000),                     // a grunt, once a minute at most (0.4.45: no snort)
        new Sound("tree_sounds", "Tree Rustle", 120, 0, "SFX_PogoJump_Tree_Rustle")   // 0.4.46: leaves only (+ the crack)
            .sometimes("SFX_PogoJump_Tree_Crack", 120_000),                       // a branch crack, once every 2 minutes at most
        new Sound("tree_hit", "Tree Hit", 100, 0, "SFX_PogoJump_Tree_Hit"),    // 0.4.46: the Tree's Landing sound
        new Sound("gift_box", "Gift Box", 120, 0, "SFX_PogoJump_Present_Box"),
        new Sound("gift_boost", "Gift Boost", 120, 0, PogoSounds.BOOST_SPRING, PogoSounds.BOOST_JUMP,
            PogoSounds.FESTIVE_WOOSH, "SFX_PogoJump_Present_Chime"),
        // the trails' sounds (free with the trail)
        new Sound("twinkle", "Twinkle", 60, 0, "SFX_PogoJump_Trail_Twinkle"),
        new Sound("fire", "Fire Crackle", 60, 0, "SFX_PogoJump_Trail_Fire"),
        new Sound("splash", "Water Splash", 60, 0, "SFX_PogoJump_Trail_Splash"),
        new Sound("sparkle", "Sparkle", 60, 0, "SFX_PogoJump_Trail_Sparkle"),
        new Sound("rustle", "Leaf Rustle", 60, 0, "SFX_PogoJump_Trail_Rustle"),
        new Sound("zap", "Spark Zap", 60, 0, "SFX_PogoJump_Trail_Zap"),
        new Sound("pop", "Bubble Pop", 60, 0, "SFX_PogoJump_Trail_Pop"),
        new Sound("tinkle", "Ice Tinkle", 60, 0, "SFX_PogoJump_Trail_Tinkle"),
        new Sound("slime", "Slime Splat", 60, 0, "SFX_PogoJump_Trail_Slime"),
        new Sound("void", "Void Hum", 60, 0, "SFX_PogoJump_Trail_Void"),
        new Sound("party", "Party Pop", 60, 0, "SFX_PogoJump_Trail_Party"),
        new Sound("squeak", "Squeak", 60, 0, "SFX_PogoJump_Trail_Squeak"),
        new Sound("rainbow", "Rainbow Hit", 60, 0, "SFX_PogoJump_Trail_Rainbow"),
        new Sound("flutter", "Flutter", 60, 0, "SFX_PogoJump_Trail_Flutter"),
        new Sound("surprise", "Surprise", 100, 0, "SFX_PogoJump_Surprise"),   // 0.4.42
        new Sound("snort", "Deer Snort", 80, 0, "SFX_PogoJump_Reindeer_Snort"),   // 0.4.45: shop only
        new Sound("coin_drop", "Coin Drop", 60, 0, "SFX_PogoJump_Drop_Bits"),     // 0.4.45: shop only
        new Sound("glass_ping", "Glass Ping", 80, 0, "SFX_PogoJump_GlassPing"));  // 0.4.49: shop only

    /** Trail id -> the sound that comes with it. */
    static final Map<String, String> TRAIL_SOUNDS = Map.ofEntries(
        Map.entry("fireflies", "twinkle"), Map.entry("flames", "fire"), Map.entry("water", "splash"),
        Map.entry("aurora", "sparkle"), Map.entry("leaves", "rustle"), Map.entry("lightning", "zap"),
        Map.entry("bubbles", "pop"), Map.entry("blossom", "rustle"), Map.entry("frost", "tinkle"),
        Map.entry("slime", "slime"), Map.entry("void", "void"), Map.entry("confetti", "party"),
        Map.entry("hearts", "squeak"), Map.entry("rainbow", "rainbow"), Map.entry("butterflies", "flutter"));

    static Optional<Sound> get(String id) {
        return ALL.stream().filter(s -> s.id().equals(id)).findFirst();
    }

    /** A skin theme's sounds, in slot order (bounce, boost, extra, sprint, land); OFF = nothing.
     *  These are exactly what each skin played before 0.4.41, plus Santa's ho-ho-ho and the Elf's bell. */
    static String[] defaults(PogoSounds.Theme theme) {
        if (theme == null) theme = PogoSounds.Theme.CLASSIC;
        return switch (theme) {
            case CLASSIC -> new String[] { "boing", "classic_boost", OFF, OFF, OFF };
            case GINGERBREAD -> new String[] { "boing", "festive_boost", "crunch", OFF, OFF };
            case SNOWMAN -> new String[] { "boing", "festive_boost", "snow_crunch", OFF, OFF };
            case SANTA -> new String[] { "boing", "festive_boost", "hohoho", "sleigh", OFF };
            case ELF -> new String[] { "boing", "festive_boost", "elf_bell", "sleigh", OFF };
            case REINDEER -> new String[] { "boing", "festive_boost", "hooves", "sleigh", OFF };        // 0.4.42
            case TREE -> new String[] { "boing", "festive_boost", "tree_sounds", "sleigh", "tree_hit" }; // 0.4.46
            case PRESENT -> new String[] { "boing", "gift_boost", "gift_box", "sleigh", OFF };          // 0.4.42
            default -> new String[] { "boing", "festive_boost", "jingle", "sleigh", OFF };   // candy cane
        };
    }

    /** True if this skin theme comes with this sound. */
    static boolean comesWith(PogoSounds.Theme theme, String soundId) {
        for (String s : defaults(theme)) if (s.equals(soundId)) return true;
        return false;
    }
}
