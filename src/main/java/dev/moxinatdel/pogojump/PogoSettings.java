package dev.moxinatdel.pogojump;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** 0.4.29: server-wide settings admins change with commands, saved in the PogoJump data folder. */
final class PogoSettings {
    private PogoSettings() { }

    /** Boost (perfect bounce) timing window, in percent of normal: 0 = no boosts, 100 = normal, 400 = 4x as long. */
    static volatile int boostTiming = 100;
    static final int BOOST_TIMING_MAX = 400;

    private static Path file;

    static synchronized void init(Path dataDirectory) {
        if (dataDirectory == null) return;
        file = dataDirectory.resolve("settings.txt");
        try {
            if (Files.exists(file)) {
                for (String raw : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                    String[] p = raw.trim().split("\\s*=\\s*");
                    if (p.length == 2 && p[0].equals("boost_timing")) {
                        try { boostTiming = Math.max(0, Math.min(BOOST_TIMING_MAX, Integer.parseInt(p[1]))); }
                        catch (NumberFormatException ignored) { }
                    }
                }
            }
        } catch (IOException e) {
            PogoLog.log("[PogoJump] couldn't read " + file + ": " + e);
        }
        PogoLog.log("[PogoJump] settings loaded: boost timing " + boostTiming + "%");
    }

    static synchronized void setBoostTiming(int percent) {
        boostTiming = Math.max(0, Math.min(BOOST_TIMING_MAX, percent));
        if (file == null) return;
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, "# PogoJump server settings\nboost_timing = " + boostTiming + "\n", StandardCharsets.UTF_8);
        } catch (IOException e) {
            PogoLog.log("[PogoJump] couldn't save " + file + ": " + e);
        }
    }

    /** The boost window multiplier (1.0 = normal). */
    static double boostScale() { return boostTiming / 100.0; }
}
