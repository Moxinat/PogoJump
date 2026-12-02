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
    }
}
