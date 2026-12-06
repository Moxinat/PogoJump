package dev.moxinatdel.pogojump;

import com.hypixel.hytale.protocol.ClientCameraView;
import com.hypixel.hytale.protocol.packets.camera.SetServerCamera;
import com.hypixel.hytale.server.core.universe.PlayerRef;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 0.4.15: the riding camera. Getting on a pogo puts you in third person, locked, for the whole ride
 * (the server tells your game to; it's the same SetServerCamera packet the game uses for game modes
 * with a locked view). Getting off hands the camera back exactly as the game's CameraManager.resetCamera
 * does, so you're back in whatever view you had before.
 *
 * (0.4.1-0.4.14 tried first-person riding views - Pogo Cam, an eye entity, a headless body, a body
 * double and guessing your view from your aim. The game never tells the server which view you're in
 * and can't draw your own body in its normal first person, so none of them held up.)
 */
final class PogoCam {
    private PogoCam() { }

    /** Kept for old saved player data ("RideCamera"); the setting no longer exists. */
    static final int AUTO = 0, THIRD = 1;

    /** Riders whose camera we've locked. */
    private static final Set<UUID> LOCKED = ConcurrentHashMap.newKeySet();

    /** Every ride tick: lock third person once (cheap after that). */
    static void update(PlayerRef player) {
        if (player == null || !LOCKED.add(player.getUuid())) return;
        try {
            player.getPacketHandler().writeNoCache(new SetServerCamera(ClientCameraView.ThirdPerson, true, null));
        } catch (RuntimeException e) {
            LOCKED.remove(player.getUuid());
            System.out.println("[PogoJump] riding camera failed: " + e);
        }
    }

    /** Getting on: forget any old lock (e.g. you logged out mid-ride) so this ride locks again. */
    static void mounted(UUID id) {
        if (id != null) LOCKED.remove(id);
    }

    /** Getting off: hand the camera back. */
    static void stop(PlayerRef player) {
        if (player == null || !LOCKED.remove(player.getUuid())) return;
        try {
            player.getPacketHandler().writeNoCache(new SetServerCamera(ClientCameraView.Custom, false, null));
        } catch (RuntimeException ignored) { }
    }
}
