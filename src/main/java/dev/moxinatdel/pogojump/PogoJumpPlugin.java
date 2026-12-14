package dev.moxinatdel.pogojump;

import com.hypixel.hytale.server.core.io.adapter.PacketAdapters;
import com.hypixel.hytale.server.core.io.adapter.PacketFilter;
import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.plugin.JavaPluginInit;
import javax.annotation.Nonnull;

public final class PogoJumpPlugin extends JavaPlugin {
    private final PogoRide.InputTrace inputTrace = new PogoRide.InputTrace();
    private PacketFilter inputFilter;
    public PogoJumpPlugin(@Nonnull JavaPluginInit init) {
        super(init);
    }

    @Override
    protected void setup() {
        getCodecRegistry(com.hypixel.hytale.server.core.modules.interaction.interaction.config.Interaction.CODEC)
            .register("PogoJump_SpawnEntity", SpawnPogoInteraction.class, SpawnPogoInteraction.CODEC);
        // 0.3.47 (Mox): saved per-player best score, equipped skin and custom colours.
        var playerDataType = getEntityStoreRegistry().registerComponent(
            PogoPlayerData.class, "PogoJump_PlayerData", PogoPlayerData.CODEC);
        PogoPlayerData.setComponentType(playerDataType);
        getEntityStoreRegistry().registerSystem(new PogoPlayerData.EnsurePlayerData(playerDataType));
        var type = getEntityStoreRegistry().registerComponent(
            PogoRide.class, PogoRide::new);
        getEntityStoreRegistry().registerSystem(new PogoRide.UseSystem(type, inputTrace));
        getEntityStoreRegistry().registerSystem(new PogoRide.FallDamageFilter(type));
        getEntityStoreRegistry().registerSystem(new PogoRide.HideOccupiedPropSystem(type));
        // 0.2.6: placed pogos can be broken by hitting them (drops the item outside creative).
        getEntityStoreRegistry().registerSystem(new PogoBreakSystems.EnsureHittable());
        getEntityStoreRegistry().registerSystem(new PogoBreakSystems.OnPogoHit(type));
        getEntityStoreRegistry().registerSystem(new PogoBreakSystems.Solidify(type));
        getEntityStoreRegistry().registerSystem(new PogoBreakSystems.HealCracks());   // 0.3.42
        getEntityStoreRegistry().registerSystem(new PogoRide.ControllerSweep(type));
        getEntityStoreRegistry().registerSystem(new PogoRide.CrashRecovery());
        getEntityStoreRegistry().registerSystem(new PogoRide.PropFall());   // 0.3.32
        getEntityStoreRegistry().registerSystem(new PogoSoundCarrier.Tick());   // 0.3.36
        getEntityStoreRegistry().registerSystem(new PogoLight.Tick());   // 0.3.45 headlight
        getEntityStoreRegistry().registerSystem(new PogoRide.RiderLeave(type, inputTrace));
        getEntityStoreRegistry().registerSystem(new PogoRide.PropLeave(type));   // 0.3.20
        PogoReturns.init(getDataDirectory());
        PogoReturnToSender.init(getDataDirectory());   // 0.4.52: Return to Sender addon
        getEntityStoreRegistry().registerSystem(new PogoReturnToSender.PropRefs());
        getEntityStoreRegistry().registerSystem(new PogoReturnToSender.Check());
        getEntityStoreRegistry().registerSystem(new PogoGlider.Open());   // 0.4.52: Pogo > Glider addon
        getCommandRegistry().registerCommand(new PogoRide.FlipStyleCommand());   // 0.3.25
        // 0.3.33 test: skin sounds until the skin UI exists.
        getCommandRegistry().registerCommand(new PogoRide.SkinCommand("pogocandycane", PogoSkinRegistry.CANDY_CANE_SKIN_ID, "Candy cane"));
        getCommandRegistry().registerCommand(new PogoRide.SkinCommand("pogogingerbread", "gingerbread", "Gingerbread"));
        getCommandRegistry().registerCommand(new PogoRide.SkinCommand("pogosnowman", "snowman", "Snowman"));
        getCommandRegistry().registerCommand(new PogoRide.SkinCommand("pogoreindeer", "reindeer", "Reindeer"));   // 0.4.24
        getCommandRegistry().registerCommand(new PogoRide.SkinCommand("pogosanta", "santa", "Santa"));   // 0.4.25
        getCommandRegistry().registerCommand(new PogoRide.SkinCommand("pogoelf", "elf", "Elf"));   // 0.4.27
        getCommandRegistry().registerCommand(new PogoRide.SkinCommand("pogopresent", "present", "Present"));   // 0.4.30
        getCommandRegistry().registerCommand(new PogoRide.SkinCommand("pogotree", "tree", "Christmas Tree"));   // 0.4.31
        getCommandRegistry().registerCommand(new PogoRide.UnlockAllCommand());   // 0.3.47
        getCommandRegistry().registerCommand(PogoRide.pogoCommand());   // 0.3.64: /pogo player reset
        // 0.3.49: ice blocks and the ice arena.
        PogoIceArena.init(getDataDirectory());
        PogoPlatforms.init(getDataDirectory());   // 0.4.20 platform areas
        PogoSettings.init(getDataDirectory());    // 0.4.29 server settings (boost timing)
        PogoStats.init(getDataDirectory());   // 0.3.73 leaderboard
        getCommandRegistry().registerCommand(PogoIceArena.command());
        getCommandRegistry().registerCommand(PogoPlatforms.command());   // 0.4.20
        getCommandRegistry().registerCommand(PogoIceArena.spectatorTeleportCommand());   // 0.3.50
        getEntityStoreRegistry().registerSystem(new PogoIce.StandTick());
        getEntityStoreRegistry().registerSystem(new PogoIce.NoMining());      // 0.3.50
        getEntityStoreRegistry().registerSystem(new PogoIce.NoBreaking());    // 0.3.50
        getEntityStoreRegistry().registerSystem(new PogoIceArena.Tick());
        getEntityStoreRegistry().registerSystem(new PogoIceArena.PropSweep());   // 0.3.71
        getCommandRegistry().registerCommand(new PogoScoresCommand(type));   // 0.3.47 (Mox)
        // 0.3.38: melt any snowman snow before the worlds shut down (the timers can't run after).
        getEventRegistry().register((short) (com.hypixel.hytale.server.core.event.events.ShutdownEvent.SHUTDOWN_WORLDS - 1),
            com.hypixel.hytale.server.core.event.events.ShutdownEvent.class, e -> { PogoSnow.meltAll(); PogoPresents.removeAll(); });
        inputFilter = PacketAdapters.registerInbound(inputTrace);
        getEntityStoreRegistry().registerSystem(new PogoRide.FollowSystem(type, inputTrace));
        getEntityStoreRegistry().registerSystem(new PogoScoreHud.TickSystem(type));   // 0.3.47 (Mox)
        // 0.4.50: the only line a normal start prints (details: /pogo debuglog)
        PogoLog.always("[PogoJump] ready: " + PogoStats.playerCount() + " players, " + PogoIceArena.count()
            + " ice arenas, " + PogoPlatforms.count() + " platform areas, boost timing " + PogoSettings.boostTiming + "%");
    }
    @Override protected void shutdown() {
        if (inputFilter != null) PacketAdapters.deregisterInbound(inputFilter);
        inputTrace.clear();
        PogoStats.save();   // 0.3.73
    }
}
