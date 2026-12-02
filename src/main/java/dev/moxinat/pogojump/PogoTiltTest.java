package dev.moxinat.pogojump;

import com.hypixel.hytale.component.*;
import com.hypixel.hytale.component.dependency.Dependency;
import com.hypixel.hytale.component.dependency.Order;
import com.hypixel.hytale.component.dependency.SystemDependency;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.tick.EntityTickingSystem;
import com.hypixel.hytale.math.vector.Rotation3f;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.command.system.CommandContext;
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractPlayerCommand;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.modules.entity.player.PlayerSystems;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import javax.annotation.Nonnull;
import java.util.Locale;
import java.util.Set;

/** Isolated player body rotation experiment, independent of the anchor test. */
public final class PogoTiltTest implements Component<EntityStore> {
    private static final float HOLD_START = 1f;
    private static final float END = 6f;
    float pitch;
    float roll;
    float elapsed;
    boolean reported;

    @Nonnull
    @Override public PogoTiltTest clone() { return new PogoTiltTest(); }

    private static void apply(TransformComponent transform, float pitch, float roll) {
        Rotation3f rotation = transform.getRotation();
        transform.setRotation(new Rotation3f(pitch, rotation.yaw(), roll));
    }

    private static String describe(TransformComponent transform) {
        Rotation3f r = transform.getRotation();
        return String.format(Locale.ROOT, "body pitch=%.1f yaw=%.1f roll=%.1f deg",
            Math.toDegrees(r.pitch()), Math.toDegrees(r.yaw()), Math.toDegrees(r.roll()));
    }

    public static final class TiltCommand extends AbstractPlayerCommand {
        private final ComponentType<EntityStore, PogoTiltTest> type;
        private final float pitch;
        private final float roll;

        public TiltCommand(String name, ComponentType<EntityStore, PogoTiltTest> type,
                           float pitchDegrees, float rollDegrees) {
            super(name, "Experimental player body tilt test");
            this.type = type;
            pitch = (float) Math.toRadians(pitchDegrees);
            roll = (float) Math.toRadians(rollDegrees);
        }

        @Override
        protected void execute(@Nonnull CommandContext context, @Nonnull Store<EntityStore> store,
            @Nonnull Ref<EntityStore> ref, @Nonnull PlayerRef player, @Nonnull World world) {
            TransformComponent transform = store.getComponent(ref, TransformComponent.getComponentType());
            if (transform == null) {
                context.sendMessage(Message.raw("[TiltTest] Missing player transform."));
                return;
            }
            if (store.getComponent(ref, type) != null) store.removeComponent(ref, type);
            apply(transform, pitch, roll);
            if (pitch == 0 && roll == 0) {
                context.sendMessage(Message.raw("[TiltTest] Reset."));
                return;
            }
            PogoTiltTest test = new PogoTiltTest();
            test.pitch = pitch;
            test.roll = roll;
            store.addComponent(ref, type, test);
            context.sendMessage(Message.raw("[TiltTest] Applied once: " + describe(transform)
                + ". Waiting 1s, then holding for 5s. Observe in third person."));
        }
    }

    public static final class TickSystem extends EntityTickingSystem<EntityStore> {
        private final ComponentType<EntityStore, PogoTiltTest> type;
        public TickSystem(ComponentType<EntityStore, PogoTiltTest> type) { this.type = type; }

        @Nonnull @Override public Query<EntityStore> getQuery() {
            return Query.and(type, PlayerRef.getComponentType(), TransformComponent.getComponentType());
        }

        @Nonnull @Override public Set<Dependency<EntityStore>> getDependencies() {
            return Set.of(new SystemDependency<>(Order.AFTER, PlayerSystems.ProcessPlayerInput.class));
        }

        @Override
        public void tick(float dt, int index, @Nonnull ArchetypeChunk<EntityStore> chunk,
            @Nonnull Store<EntityStore> store, @Nonnull CommandBuffer<EntityStore> commands) {
            PogoTiltTest test = chunk.getComponent(index, type);
            PlayerRef player = chunk.getComponent(index, PlayerRef.getComponentType());
            TransformComponent transform = chunk.getComponent(index, TransformComponent.getComponentType());
            if (test == null || player == null || transform == null) return;

            test.elapsed += dt;
            if (test.elapsed < HOLD_START) return;
            if (!test.reported) {
                test.reported = true;
                player.sendMessage(Message.raw("[TiltTest] After 1s without rewriting: " + describe(transform)
                    + ". Holding tilt every tick now."));
            }
            if (test.elapsed >= END) {
                apply(transform, 0, 0);
                commands.removeComponent(chunk.getReferenceTo(index), type);
                player.sendMessage(Message.raw("[TiltTest] Finished; pitch and roll reset."));
                return;
            }
            apply(transform, test.pitch, test.roll);
        }
    }
}
