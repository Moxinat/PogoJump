package dev.moxinatdel.pogojump;

import com.hypixel.hytale.protocol.ToServerPacket;
import com.hypixel.hytale.protocol.packets.interaction.SyncInteractionChains;
import com.hypixel.hytale.protocol.packets.player.ClientMovement;
import com.hypixel.hytale.server.core.io.PacketHandler;
import com.hypixel.hytale.server.core.io.handlers.GenericPacketHandler;
import com.hypixel.hytale.server.core.io.handlers.game.GamePacketHandler;
import com.hypixel.hytale.server.core.universe.PlayerRef;

import java.lang.reflect.Field;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Consumer;

/**
 * Input bridge that works on every transport.
 *
 * Server 0.7.7 receives game packets over the native Quiche QUIC transport, which hands them
 * straight to the player's packet handler. Only the old netty path calls PacketAdapters, so
 * PacketAdapters.registerInbound filters never see ClientMovement or SyncInteractionChains.
 *
 * This wraps each per-packet consumer on the rider's own GenericPacketHandler (via the public
 * registerHandler) so InputTrace sees every inbound packet first, exactly like a filter would.
 * Wrappers do nothing for players without an active pogo session.
 */
final class PogoPacketHook {
    private static final Field HANDLERS = findHandlersField();
    private static final Set<PacketHandler> INSTALLED =
        Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));

    private PogoPacketHook() {}

    private static Field findHandlersField() {
        try {
            Field f = GenericPacketHandler.class.getDeclaredField("handlers");
            f.setAccessible(true);
            return f;
        } catch (Throwable t) {
            System.out.println("[PogoJump] input hook unavailable (cannot read packet handlers): " + t);
            return null;
        }
    }

    /** Wrap the rider's packet handlers once per connection. Safe to call on every mount. */
    @SuppressWarnings("unchecked")
    static void install(PlayerRef player, PogoRide.InputTrace trace) {
        if (player == null || trace == null) return;
        PacketHandler handler = player.getPacketHandler();
        if (!(handler instanceof GenericPacketHandler generic)) {
            System.out.println("[PogoJump] input hook: packet handler is "
                + (handler == null ? "null" : handler.getClass().getName()) + ", not hooking");
            return;
        }
        if (!INSTALLED.add(handler)) return;
        if (HANDLERS == null) {
            installFallback(generic, player, trace);
            return;
        }
        try {
            Consumer<ToServerPacket>[] current = (Consumer<ToServerPacket>[]) HANDLERS.get(generic);
            if (current == null) return;
            int wrapped = 0;
            for (int id = 0; id < current.length; id++) {
                Consumer<ToServerPacket> original = current[id];
                if (original == null || original instanceof Wrapper) continue;
                generic.registerHandler(id, new Wrapper(original, player, trace));
                wrapped++;
            }
            System.out.println("[PogoJump] input hook installed for " + player.getUuid()
                + " (" + wrapped + " packet types)");
        } catch (Throwable t) {
            System.out.println("[PogoJump] input hook failed, using fallback: " + t);
            installFallback(generic, player, trace);
        }
    }

    /** Without reflection: re-register just the two packets the pogo needs, calling the public handlers. */
    private static void installFallback(GenericPacketHandler generic, PlayerRef player,
                                        PogoRide.InputTrace trace) {
        if (!(generic instanceof GamePacketHandler game)) return;
        generic.registerHandler(ClientMovement.PACKET_ID,
            new Wrapper(p -> game.handle((ClientMovement) p), player, trace));
        generic.registerHandler(SyncInteractionChains.PACKET_ID,
            new Wrapper(p -> game.handle((SyncInteractionChains) p), player, trace));
        System.out.println("[PogoJump] input hook installed for " + player.getUuid() + " (fallback, 2 packet types)");
    }

    private static final class Wrapper implements Consumer<ToServerPacket> {
        private final Consumer<ToServerPacket> original;
        private final PlayerRef player;
        private final PogoRide.InputTrace trace;

        Wrapper(Consumer<ToServerPacket> original, PlayerRef player, PogoRide.InputTrace trace) {
            this.original = original;
            this.player = player;
            this.trace = trace;
        }

        @Override public void accept(ToServerPacket packet) {
            boolean drop = false;
            if (trace.hasSession(player.getUuid())) {
                try {
                    drop = trace.observe(player, packet);
                } catch (Throwable t) {
                    System.out.println("[PogoJump] input hook error: " + t);
                }
            }
            if (!drop) original.accept(packet);
        }
    }
}
