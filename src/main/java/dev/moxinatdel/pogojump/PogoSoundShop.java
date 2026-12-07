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

    enum Slot { BOUNCE, BOOST, EXTRA, SPRINT }

    /** boostOnlyEveryMs > 0: only plays on a boost, and at most once per that long (the ho-ho-ho). */
    record Sound(String id, String name, int price, long boostOnlyEveryMs, String... events) {}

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
        new Sound("flutter", "Flutter", 60, 0, "SFX_PogoJump_Trail_Flutter"));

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

    /** A skin theme's sounds, in slot order (bounce, boost, extra, sprint); OFF = nothing.
     *  These are exactly what each skin played before 0.4.41, plus Santa's ho-ho-ho and the Elf's bell. */
    static String[] defaults(PogoSounds.Theme theme) {
        if (theme == null) theme = PogoSounds.Theme.CLASSIC;
        return switch (theme) {
            case CLASSIC -> new String[] { "boing", "classic_boost", OFF, OFF };
            case GINGERBREAD -> new String[] { "boing", "festive_boost", "crunch", OFF };
            case SNOWMAN -> new String[] { "boing", "festive_boost", "snow_crunch", OFF };
            case SANTA -> new String[] { "boing", "festive_boost", "hohoho", "sleigh" };
            case ELF -> new String[] { "boing", "festive_boost", "elf_bell", "sleigh" };
            default -> new String[] { "boing", "festive_boost", "jingle", "sleigh" };   // candy cane, reindeer, present, tree
        };
    }

    /** True if this skin theme comes with this sound. */
    static boolean comesWith(PogoSounds.Theme theme, String soundId) {
        for (String s : defaults(theme)) if (s.equals(soundId)) return true;
        return false;
    }
}
