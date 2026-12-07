package dev.moxinatdel.pogojump;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 0.4.39: drops - what your pogo leaves on the ground when you bounce. Picked on the Customize tab
 * next to trails (bought with coins), so any skin, colours and trail can have any drop. Before this
 * the drops came only with the festive skins; those skins still come with theirs for free and switch
 * to it when you equip them, like their trails.
 *
 * Arena rules are unchanged: in an ice arena the snow patches and the big presents never appear
 * (they could hide a block's colour), so only the small ones do (PogoPresents / PogoSnow).
 */
final class PogoDrops {
    private PogoDrops() { }

    enum Kind { NONE, SNOW, PRESENTS, HOLIDAY, BAUBLES, TREE }

    record Drop(String id, String name, Kind kind, int price) {}

    static final String DEFAULT = "none";
    static final List<Drop> ALL = List.of(
        new Drop(DEFAULT, "None", Kind.NONE, 0),
        new Drop("presents", "Presents", Kind.PRESENTS, 300),     // Santa, Elf: the small Christmas chests
        new Drop("holiday", "Holiday Bits", Kind.HOLIDAY, 300),   // Present: candy canes, winter rolls, stockings
        new Drop("baubles", "Baubles", Kind.BAUBLES, 300),        // just the baubles
        new Drop("tree", "Tree Gifts", Kind.TREE, 300),           // Tree: baubles and presents, half and half
        new Drop("snow", "Snow Patches", Kind.SNOW, 300));        // Snowman

    /** The drop a festive skin comes with (and switches to when equipped), or null for none. */
    static String forTheme(PogoSounds.Theme theme) {
        if (theme == null) return null;
        return switch (theme) {
            case SNOWMAN -> "snow";
            case SANTA, ELF -> "presents";
            case PRESENT -> "holiday";
            case TREE -> "tree";
            default -> null;
        };
    }

    static Optional<Drop> get(String id) {
        return ALL.stream().filter(d -> d.id().equals(id)).findFirst();
    }

    /** Each rider's chosen drop id (set on mount and when changed in the menu). */
    private static final Map<UUID, String> CHOSEN = new ConcurrentHashMap<>();

    static void set(UUID player, String dropId) {
        if (player != null) CHOSEN.put(player, dropId == null || get(dropId).isEmpty() ? DEFAULT : dropId);
    }

    static Kind kindFor(UUID player) {
        if (player == null) return Kind.NONE;
        return get(CHOSEN.getOrDefault(player, DEFAULT)).map(Drop::kind).orElse(Kind.NONE);
    }
}
