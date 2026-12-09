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

    /** Lines containing any of these are always printed.
     *  0.4.50: trimmed so a normal server start is one line ("[PogoJump] ready ...") and normal play
     *  prints nothing; the per-file "loaded" lines, leftover clean-ups and returns are debug-only now. */
    private static final String[] IMPORTANT = {
        "could not", "couldn't", "failed", "error", "not found", "missing", "unavailable",
        "ice arena ", "ice arena:", "platform area ", " reset ", "record:", "imported",
        "entity was lost", "left the world while riding", "debug logging", "set boost timing"
    };

    /** 0.4.50: always printed (the one start-up line). */
    static void always(Object message) { System.out.println(message); }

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
