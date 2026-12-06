package dev.moxinatdel.pogojump;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

/**
 * 0.3.1: riders who logged out while on a pogo. Their pogo prop is removed at logout and the
 * PogoStick item is given back the next time they are in the world. Kept in a small text file
 * in the plugin's data folder so it survives the server stopping (singleplayer logout).
 */
final class PogoReturns {
    private static Path file;
    private static final Set<UUID> PENDING = new LinkedHashSet<>();

    private PogoReturns() {}

    static synchronized void init(Path dataDirectory) {
        if (dataDirectory == null) return;
        file = dataDirectory.resolve("pending_pogo_returns.txt");
        PENDING.clear();
        try {
            if (Files.exists(file)) {
                for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                    line = line.trim();
                    if (line.isEmpty()) continue;
                    try { PENDING.add(UUID.fromString(line)); } catch (IllegalArgumentException ignored) { }
                }
            }
            System.out.println("[PogoJump] pending pogo returns: " + PENDING.size());
        } catch (IOException ex) {
            System.out.println("[PogoJump] could not read " + file + ": " + ex);
        }
    }

    static synchronized void add(UUID player) {
        if (player != null && PENDING.add(player)) save();
    }

    static synchronized boolean isPending(UUID player) {
        return player != null && PENDING.contains(player);
    }

    static synchronized void done(UUID player) {
        if (player != null && PENDING.remove(player)) save();
    }

    private static void save() {
        if (file == null) return;
        try {
            Files.createDirectories(file.getParent());
            StringBuilder out = new StringBuilder();
            for (UUID id : PENDING) out.append(id).append('\n');
            Files.writeString(file, out.toString(), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            System.out.println("[PogoJump] could not write " + file + ": " + ex);
        }
    }
}
