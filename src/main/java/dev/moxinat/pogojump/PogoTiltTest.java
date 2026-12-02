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
import com.hypixel.hytale.server.core.modules.entity.component.HeadRotation;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.modules.entity.player.PlayerSystems;
import com.hypixel.hytale.server.core.modules.entity.teleport.Teleport;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.joml.Vector3d;
import javax.annotation.Nonnull;
import java.util.Locale;
import java.util.Set;

/** Isolated same-position teleport experiment. No mount, camera override or transform rewrites. */
public final class PogoTiltTest implements Component<EntityStore> {
    int samples;
    float elapsed;
    boolean processed;
    @Nonnull @Override public PogoTiltTest clone() { return new PogoTiltTest(); }

    private static String describe(Rotation3f r) {
        return String.format(Locale.ROOT, "pitch=%.1f yaw=%.1f roll=%.1f deg",
            Math.toDegrees(r.pitch()), Math.toDegrees(r.yaw()), Math.toDegrees(r.roll()));
    }

    private static void log(String message) {
        System.out.println("[TiltTest] " + message);
    }

    public static final class TiltCommand extends AbstractPlayerCommand {
        private final ComponentType<EntityStore, PogoTiltTest> type;
        private final float bodyPitch, bodyRoll, headPitch, headRoll;
        private final boolean control;

        public TiltCommand(String name, ComponentType<EntityStore, PogoTiltTest> type,
                           float bodyPitch, float bodyRoll, float headPitch, float headRoll,
                           boolean control) {
            super(name, "Experimental same-position player tilt teleport");
            this.type = type;
            this.bodyPitch = (float) Math.toRadians(bodyPitch);
            this.bodyRoll = (float) Math.toRadians(bodyRoll);
            this.headPitch = (float) Math.toRadians(headPitch);
            this.headRoll = (float) Math.toRadians(headRoll);
            this.control = control;
        }

        @Override
        protected void execute(@Nonnull CommandContext context, @Nonnull Store<EntityStore> store,
            @Nonnull Ref<EntityStore> ref, @Nonnull PlayerRef player, @Nonnull World world) {
            TransformComponent transform = store.getComponent(ref, TransformComponent.getComponentType());
            if (transform == null) {
                context.sendMessage(Message.raw("[TiltTest] Missing player transform."));
                return;
            }
            if (store.getComponent(ref, Teleport.getComponentType()) != null) {
                context.sendMessage(Message.raw("[TiltTest] Another teleport is pending. Retry."));
                return;
            }
            if (store.getComponent(ref, type) != null) store.removeComponent(ref, type);
            float yaw = transform.getRotation().yaw();
            Vector3d position = new Vector3d(transform.getPosition());
            Rotation3f body = new Rotation3f(bodyPitch, yaw, bodyRoll);
            Rotation3f head = new Rotation3f(headPitch, yaw, headRoll);
            Teleport teleport = control
                ? Teleport.createForPlayer(position, head)
                : Teleport.createExact(position, body, head);
            teleport.withoutVelocityReset();
            store.addComponent(ref, type, new PogoTiltTest());
            store.addComponent(ref, Teleport.getComponentType(), teleport);
            String message = (control ? "createForPlayer" : "createExact")
                + " requested body " + describe(body) + " | head " + describe(head);
            log(message);
            context.sendMessage(Message.raw("[TiltTest] " + message
                + ". Stand still and observe in third person; samples in server console."));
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
            TransformComponent transform = chunk.getComponent(index, TransformComponent.getComponentType());
            PlayerRef player = chunk.getComponent(index, PlayerRef.getComponentType());
            if (test == null || transform == null || player == null) return;
            test.elapsed += dt;
            // Do not sample until the native teleport system has consumed the request.
            Ref<EntityStore> ref = chunk.getReferenceTo(index);
            if (commands.getComponent(ref, Teleport.getComponentType()) != null) {
                if (test.elapsed >= 3f) {
                    log("Teleport request still pending after 3s; stopping observation.");
                    commands.removeComponent(ref, type);
                }
                return;
            }
            if (!test.processed) {
                test.processed = true;
                log("Teleport component consumed; observing, not rewriting rotation.");
            }
            HeadRotation head = chunk.getComponent(index, HeadRotation.getComponentType());
            log("sample " + (++test.samples) + " body " + describe(transform.getRotation())
                + " | head " + (head == null ? "missing" : describe(head.getRotation())));
            if (test.samples >= 10) {
                commands.removeComponent(ref, type);
                player.sendMessage(Message.raw("[TiltTest] Observation finished. /pogotiltreset to reset."));
            }
        }
    }
}
