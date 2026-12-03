package dev.moxinat.pogojump;

import com.hypixel.hytale.server.core.io.adapter.PacketAdapters;
import com.hypixel.hytale.server.core.io.adapter.PacketFilter;
import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.plugin.JavaPluginInit;
import javax.annotation.Nonnull;

public final class PogoJumpPlugin extends JavaPlugin {
    private final PogoAttachmentTest.InputTrace inputTrace = new PogoAttachmentTest.InputTrace();
    private PacketFilter inputFilter;
    public PogoJumpPlugin(@Nonnull JavaPluginInit init) {
        super(init);
    }

    @Override
    protected void setup() {
        getCodecRegistry(com.hypixel.hytale.server.core.modules.interaction.interaction.config.Interaction.CODEC)
            .register("PogoJump_SpawnEntity", SpawnPogoInteraction.class, SpawnPogoInteraction.CODEC);
        var playerDataType = getEntityStoreRegistry().registerComponent(
            PogoPlayerData.class, "PogoJump_PlayerData", PogoPlayerData.CODEC);
        PogoPlayerData.setComponentType(playerDataType);
        getEntityStoreRegistry().registerSystem(new PogoPlayerData.EnsurePlayerData(playerDataType));
        var type = getEntityStoreRegistry().registerComponent(
            PogoAttachmentTest.class, PogoAttachmentTest::new);
        getEntityStoreRegistry().registerSystem(new PogoAttachmentTest.UseSystem(type, inputTrace));
        getEntityStoreRegistry().registerSystem(new PogoAttachmentTest.FallDamageFilter(type));
        getEntityStoreRegistry().registerSystem(new PogoAttachmentTest.HideOccupiedPropSystem(type));
        getEntityStoreRegistry().registerSystem(new PogoBreakSystems.EnsurePogoInteractions(type));
        getEntityStoreRegistry().registerSystem(new PogoBreakSystems.OnPogoHit(type));
        getEntityStoreRegistry().registerSystem(new PogoAttachmentTest.ControllerSweep(type));
        getCommandRegistry().registerCommand(new PogoAttachmentTest.DetachCommand(type, inputTrace));
        getCommandRegistry().registerCommand(new PogoScoresCommand(type));
        getCommandRegistry().registerCommand(new PogoAttachmentTest.RotationModeCommand(type));
        getCommandRegistry().registerCommand(new PogoAttachmentTest.LaunchCommand(type));
        inputFilter = PacketAdapters.registerInbound(inputTrace);
        System.out.println("[PogoTilt] WASD input diagnostics build 1: inbound filter registered");
        var tiltType = getEntityStoreRegistry().registerComponent(
            PogoTiltTest.class, PogoTiltTest::new);
        getEntityStoreRegistry().registerSystem(new PogoTiltTest.TickSystem(tiltType, type));
        getEntityStoreRegistry().registerSystem(new PogoAttachmentTest.FollowSystem(type, inputTrace));
        getEntityStoreRegistry().registerSystem(new PogoScoreHud.TickSystem(type));
        getCommandRegistry().registerCommand(new PogoTiltTest.TiltCommand(
            "pogotilt", tiltType, type, 45, 0, 0, 0, false));
        getCommandRegistry().registerCommand(new PogoTiltTest.TiltCommand(
            "pogotiltright", tiltType, type, 0, 45, 0, 0, false));
        getCommandRegistry().registerCommand(new PogoTiltTest.TiltCommand(
            "pogotilthead", tiltType, type, 0, 0, 0, 45, false));
        getCommandRegistry().registerCommand(new PogoTiltTest.TiltCommand(
            "pogotiltcontrol", tiltType, type, 0, 0, 0, 45, true));
        getCommandRegistry().registerCommand(new PogoTiltTest.TiltCommand(
            "pogotiltreset", tiltType, type, 0, 0, 0, 0, false));
        getCommandRegistry().registerCommand(new PogoTiltTest.SmoothCommand(
            "pogotiltsmooth", tiltType, false));
        getCommandRegistry().registerCommand(new PogoTiltTest.SmoothCommand(
            "pogotiltsmoothroll", tiltType, true));
    }
    @Override protected void shutdown() {
        if (inputFilter != null) PacketAdapters.deregisterInbound(inputFilter);
        inputTrace.clear();
    }
}
