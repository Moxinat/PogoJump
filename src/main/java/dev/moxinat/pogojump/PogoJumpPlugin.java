package dev.moxinat.pogojump;

import dev.moxinat.pogojump.input.PogoInputComponent;
import dev.moxinat.pogojump.input.PogoInputSystem;
import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.plugin.JavaPluginInit;
import javax.annotation.Nonnull;

public final class PogoJumpPlugin extends JavaPlugin {
    public PogoJumpPlugin(@Nonnull JavaPluginInit init) {
        super(init);
    }

    @Override
    protected void setup() {
        var inputType = getEntityStoreRegistry().registerComponent(
            PogoInputComponent.class, PogoInputComponent::new);
        getEntityStoreRegistry().registerSystem(new PogoInputSystem(inputType));
    }
}
