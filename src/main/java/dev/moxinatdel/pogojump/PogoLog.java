package dev.moxinatdel.pogojump;

import java.util.Locale;

/**
 * 0.4.23: one place for the mod's log lines. By default only the important ones are printed (loading,
 * errors, arena games, resets, records); the chatty per-bounce / per-input lines only appear while an
 * admin has turned debug logging on with /pogo debuglog (it's off again after a restart).
 */
final class PogoLog {
    private PogoLog() { }

    static volatile boolean verbose = false;

    /** Lines containing any of these are always printed. */
    private static final String[] IMPORTANT = {
        "loaded", "could not", "couldn't", "failed", "error", "not found", "missing", "unavailable",
        "ice arena ", "ice arena:", "platform area ", " reset ", "record:", "imported", "shutdown",
        "removed leftover", "leftover pogo controller", "pending pogo returns", "returned after logout",
        "entity was lost", "left the world while riding", "ridden pogo entity removed", "debug logging", "boost timing"
    };

    static void log(Object message) {
        String text = String.valueOf(message);
        if (verbose || important(text)) System.out.println(text);
    }

    static boolean important(String text) {
        String t = text.toLowerCase(Locale.ROOT);
        for (String k : IMPORTANT) if (t.contains(k)) return true;
        return false;
    }
}
