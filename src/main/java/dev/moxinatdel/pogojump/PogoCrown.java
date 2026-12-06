package dev.moxinatdel.pogojump;

import com.hypixel.hytale.server.core.asset.type.model.config.ModelAttachment;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Record holders wear the game's King's Crown on their head while riding, its cloth tinted by the
 * record they hold (Best Run red, Jump Height blue, ...).
 *
 * 0.3.95: back to a plain ATTACHMENT on the rider's own model (like 0.3.81): rigid, sitting on top of
 * the head, moving exactly with the Head bone through bounces, leans and flips. No spin, no bob.
 * (0.3.83-0.3.94 tried a separate mounted crown entity with a server-driven spin, bob and lean; DEL
 * preferred it rigid on the head.)
 */
final class PogoCrown {
    private PogoCrown() { }

    /** The game's King's Crown, moved so it sits on the Head bone (tools/make_crown_model.py, SIT = 14,
     *  the height DEL picked in game). */
    static final String CROWN_MODEL = "Items/PogoJump/PogoKingsCrown_Attachment.blockymodel";
    static final String CROWN_TEXTURE = "Cosmetics/Head/KingsCrown_Red.png";
    static final String GRADIENT_SET = "Fantasy_Cotton";

    /** Each record has its own cloth colour (the first board you're #1 on, in board order). */
    static String colourFor(PogoStats.Stat s) {
        if (s == null) return null;
        return switch (s) {
            case SCORE -> "Red";        // Best Run
            case HEIGHT -> "Blue";      // Jump Height
            case KILLS -> "Black";      // Pogo Kills
            case DISTANCE -> "Green";   // Distance Traversed
            case STREAK -> "Purple";    // Boost Streak
            case LAUNCHES -> "Pink";    // Friendly Launches
            case COINS -> "Yellow";     // Coins Earned
        };
    }

    /** 0.3.82: riders who switched their crown off (Customize tab), so nobody sees it on them. */
    private static final Set<UUID> HIDDEN = ConcurrentHashMap.newKeySet();
    static void setShown(UUID rider, boolean shown) { if (rider == null) return; if (shown) HIDDEN.remove(rider); else HIDDEN.add(rider); }

    /** The crown colour this rider should wear right now, or null for no crown. */
    static String crownFor(UUID rider) {
        if (rider == null || HIDDEN.contains(rider)) return null;
        return colourFor(PogoStats.recordStat(rider));
    }

    /** What the ride model was built with; a change (new record colour, crown on/off) rebuilds it. */
    static String key(UUID rider) { return crownFor(rider); }

    static ModelAttachment attachment(String colour) {
        return new ModelAttachment(CROWN_MODEL, CROWN_TEXTURE, GRADIENT_SET, colour == null ? "Red" : colour, 1.0);
    }
}
