package dev.moxinat.pogojump;

import dev.moxinat.pogojump.input.PogoInputComponent;
import dev.moxinat.pogojump.input.PogoPacketDebug;
import dev.moxinat.pogojump.input.PogoInputSystem;
import dev.moxinat.pogojump.input.PogoPacketInput;
import dev.moxinat.pogojump.jump.PogoJumpSystem;
import com.hypixel.hytale.server.core.io.adapter.PacketAdapters;
import com.hypixel.hytale.server.core.io.adapter.PacketFilter;
import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.plugin.JavaPluginInit;
import javax.annotation.Nonnull;

public final class PogoJumpPlugin extends JavaPlugin {
    private final PogoPacketInput packetInput = new PogoPacketInput();
    private PacketFilter inboundFilter;
    private final PogoPacketDebug packetDebug = new PogoPacketDebug();
    private PacketFilter debugFilter;

    public PogoJumpPlugin(@Nonnull JavaPluginInit init) {
        super(init);
    }

    @Override
    protected void setup() {
        var inputType = getEntityStoreRegistry().registerComponent(
            PogoInputComponent.class, PogoInputComponent::new);
        getEntityStoreRegistry().registerSystem(new PogoInputSystem(inputType, packetInput));
        getEntityStoreRegistry().registerSystem(new PogoJumpSystem(inputType));
        inboundFilter = PacketAdapters.registerInbound(packetInput);
        debugFilter = PacketAdapters.registerInbound(packetDebug);
        getCommandRegistry().registerCommand(new PogoPacketDebug.ToggleCommand(packetDebug));
    }

    @Override
    protected void shutdown() {
        if (inboundFilter != null) {
            PacketAdapters.deregisterInbound(inboundFilter);
            inboundFilter = null;
        }
        if (debugFilter != null) {
            PacketAdapters.deregisterInbound(debugFilter);
            debugFilter = null;
        }
        packetDebug.clear();
        packetInput.clear();
    }
}
