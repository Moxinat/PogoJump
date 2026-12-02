package dev.moxinat.pogojump;

import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.plugin.JavaPluginInit;
import javax.annotation.Nonnull;

public final class PogoJumpPlugin extends JavaPlugin {
    public PogoJumpPlugin(@Nonnull JavaPluginInit init) {
        super(init);
    }

    @Override
    protected void setup() {
        var type = getEntityStoreRegistry().registerComponent(
            PogoAnchorTest.class, PogoAnchorTest::new);
        getEntityStoreRegistry().registerSystem(new PogoAnchorTest.UseSystem(type));
        getEntityStoreRegistry().registerSystem(new PogoAnchorTest.RotationSystem(type));
        var tiltType = getEntityStoreRegistry().registerComponent(
            PogoTiltTest.class, PogoTiltTest::new);
        getEntityStoreRegistry().registerSystem(new PogoTiltTest.TickSystem(tiltType));
        getCommandRegistry().registerCommand(new PogoTiltTest.TiltCommand(
            "pogotilt", tiltType, 45, 0, 0, 0, false));
        getCommandRegistry().registerCommand(new PogoTiltTest.TiltCommand(
            "pogotiltright", tiltType, 0, 45, 0, 0, false));
        getCommandRegistry().registerCommand(new PogoTiltTest.TiltCommand(
            "pogotilthead", tiltType, 0, 0, 0, 45, false));
        getCommandRegistry().registerCommand(new PogoTiltTest.TiltCommand(
            "pogotiltcontrol", tiltType, 0, 0, 0, 45, true));
        getCommandRegistry().registerCommand(new PogoTiltTest.TiltCommand(
            "pogotiltreset", tiltType, 0, 0, 0, 0, false));
        getCommandRegistry().registerCommand(new PogoTiltTest.SmoothCommand(
            "pogotiltsmooth", tiltType, false));
        getCommandRegistry().registerCommand(new PogoTiltTest.SmoothCommand(
            "pogotiltsmoothroll", tiltType, true));
    }
}
