package dev.moxinatdel.pogojump;

import java.util.List;
import java.util.Optional;

/**
 * 0.4.52: addons - gameplay helpers sold in the ADDONS section of the Customize tab. Bought once
 * with coins, then switched on or off on their card. Saved in PogoPlayerData (OwnedAddons, AddonsOn).
 */
final class PogoAddons {
    private PogoAddons() { }

    record Addon(String id, String name, int price) {}

    /** A pogo you rode and got off comes back to you (PogoReturnToSender). */
    static final String RETURN_TO_SENDER = "return_to_sender";

    /** Double tap Space in the air: off the pogo and onto your glider (PogoGlider). */
    static final String POGO_GLIDER = "pogo_glider";

    static final List<Addon> ALL = List.of(
        new Addon(RETURN_TO_SENDER, "Return to Sender", 200),
        new Addon(POGO_GLIDER, "Pogo > Glider", 300));

    static Optional<Addon> get(String id) {
        return ALL.stream().filter(a -> a.id().equals(id)).findFirst();
    }
}
