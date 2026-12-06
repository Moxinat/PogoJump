package dev.moxinatdel.pogojump;

import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.universe.PlayerRef;

/** 0.4.17: who may use the pogo admin / test commands. */
final class PogoAdmin {
    private PogoAdmin() { }

    static final String PERMISSION = "pogojump.admin";

    /** Admins (the pogojump.admin permission; server operators have it) and the owner of a
     *  singleplayer world. */
    static boolean is(PlayerRef player) {
        if (player == null) return false;
        if (player.hasPermission(PERMISSION)) return true;
        try {
            return com.hypixel.hytale.server.core.modules.singleplayer.SingleplayerModule.isOwner(player);
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    /** True if allowed; otherwise tells the player and returns false. */
    static boolean check(PlayerRef player) {
        if (is(player)) return true;
        if (player != null) player.sendMessage(Message.raw("[PogoJump] Only admins (" + PERMISSION + ") can use that command."));
        return false;
    }
}
