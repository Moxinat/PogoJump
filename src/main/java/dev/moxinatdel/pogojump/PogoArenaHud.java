package dev.moxinatdel.pogojump;

import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.entity.entities.player.hud.CustomUIHud;
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder;
import com.hypixel.hytale.server.core.universe.PlayerRef;

import javax.annotation.Nonnull;
import java.util.List;
import java.util.UUID;

/** 0.3.64: the ice arena scoreboard (top left) for everyone in a game, and for 10 s after it. */
final class PogoArenaHud extends CustomUIHud {
    private static final String KEY = "PogoJump_Arena";
    private static final long UPDATE_INTERVAL = 200_000_000L;

    private final PogoIceArena.Arena arena;
    private long lastUpdate;
    private String lastView = "";

    private PogoArenaHud(PlayerRef player, PogoIceArena.Arena arena) {
        super(player, KEY);
        this.arena = arena;
    }

    @Override protected void build(@Nonnull UICommandBuilder cmd) {
        cmd.append("PogoJump/ArenaHud.ui");
    }

    /** Every tick from PogoIceArena.Tick: show / refresh / remove this player's arena HUD. */
    static void show(Player player, PlayerRef playerRef, PogoIceArena.Arena arena, UUID viewer) {
        var manager = player.getHudManager();
        var existing = manager.getCustomHud(KEY);
        if (arena == null) {
            if (existing instanceof PogoArenaHud) manager.removeCustomHud(playerRef, KEY);
            return;
        }
        PogoArenaHud hud;
        if (existing instanceof PogoArenaHud current && current.arena == arena) {
            hud = current;
        } else {
            hud = new PogoArenaHud(playerRef, arena);
            manager.addCustomHud(playerRef, hud);
        }
        hud.refresh(viewer);
    }

    private void refresh(UUID viewer) {
        long now = System.nanoTime();
        if (now - lastUpdate < UPDATE_INTERVAL) return;
        lastUpdate = now;
        PogoIceArena.Arena a = arena;
        String time, status;
        if (!a.running) {
            time = a.resultTitle;
            status = a.resultSub;
        } else if (now < a.goAt) {
            time = "GET READY  " + (int) Math.ceil((a.goAt - now) / 1e9);
            status = a.alive.size() + " PLAYERS";
        } else {
            int left = Math.max(0, (int) Math.ceil((a.endAt - now) / 1e9));
            time = left / 60 + ":" + String.format("%02d", left % 60);
            status = a.alive.size() + " STANDING";
        }
        List<UUID> order = PogoIceArena.standings(a);
        StringBuilder board = new StringBuilder();
        for (int i = 0; i < Math.min(5, order.size()); i++) {
            UUID id = order.get(i);
            if (i > 0) board.append('\n');
            board.append(i + 1).append(". ").append(a.names.getOrDefault(id, "?"))
                .append("  ").append(a.points.getOrDefault(id, 0))
                .append(a.alive.contains(id) ? "" : "  (out)");
        }
        String you = viewer == null ? "" : "YOU  " + a.points.getOrDefault(viewer, 0) + " pts  -  "
            + a.kos.getOrDefault(viewer, 0) + " KO  " + a.stomps.getOrDefault(viewer, 0) + " stomps  "
            + a.iceBroken.getOrDefault(viewer, 0) + " ice  " + a.golds.getOrDefault(viewer, 0) + " gold";
        String view = time + "|" + status + "|" + board + "|" + you;
        if (view.equals(lastView)) return;
        lastView = view;
        UICommandBuilder cmd = new UICommandBuilder();
        cmd.set("#ArenaTime.Text", time);
        cmd.set("#ArenaStatus.Text", status);
        cmd.set("#ArenaBoard.Text", board.toString());
        cmd.set("#ArenaYou.Text", you);
        update(false, cmd);
    }
}
