package dev.moxinatdel.pogojump;

import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.command.system.CommandContext;
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractPlayerCommand;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/** Read-only online score overview; inspect each player on their own world thread. */
final class PogoScoresCommand extends AbstractPlayerCommand {
    private final ComponentType<EntityStore, PogoRide> rideType;

    PogoScoresCommand(ComponentType<EntityStore, PogoRide> rideType) {
        super("pogoscores", "Show current and best pogo scores of all online players");
        this.rideType = rideType;
        requireNoPermission();   // 0.3.47: read-only, everyone can use it
    }

    record ScoreRow(String name, int current, int best) {}

    static CompletableFuture<List<ScoreRow>> collect(World world,
        ComponentType<EntityStore, PogoRide> rideType) {
        List<CompletableFuture<ScoreRow>> pending = new ArrayList<>();
        for (PlayerRef target : Universe.get().getPlayers()) {
            var worldId = target.getWorldUuid();
            if (worldId == null) continue;
            World targetWorld = Universe.get().getWorld(worldId);
            if (targetWorld == null) continue;
            CompletableFuture<ScoreRow> row = new CompletableFuture<>();
            pending.add(row.completeOnTimeout(null, 2, java.util.concurrent.TimeUnit.SECONDS));
            Runnable read = () -> {
                try {
                    Ref<EntityStore> targetRef = target.getReference();
                    if (targetRef == null || !targetRef.isValid()
                        || !worldId.equals(target.getWorldUuid())
                        || targetRef.getStore() != targetWorld.getEntityStore().getStore()) {
                        row.complete(null);
                        return;
                    }
                    Store<EntityStore> targetStore = targetRef.getStore();
                    PogoPlayerData data = targetStore.getComponent(targetRef, PogoPlayerData.getComponentType());
                    PogoRide ride = targetStore.getComponent(targetRef, rideType);
                    row.complete(new ScoreRow(target.getUsername(), ride == null ? 0 : ride.getCurrentScore(),
                        data == null ? 0 : data.getHighScore()));
                } catch (RuntimeException ex) {
                    row.complete(null);
                }
            };
            if (targetWorld == world) read.run();
            else {
                try { targetWorld.execute(read); }
                catch (RuntimeException ex) { row.complete(null); }
            }
        }
        return CompletableFuture.allOf(pending.toArray(CompletableFuture[]::new)).thenApply(ignored ->
            pending.stream().map(CompletableFuture::join)
                .filter(java.util.Objects::nonNull)
                .sorted(Comparator.comparingInt(ScoreRow::best).reversed()
                    .thenComparing(Comparator.comparingInt(ScoreRow::current).reversed())
                    .thenComparing(ScoreRow::name)).toList());
    }

    @Override protected void execute(@Nonnull CommandContext context, @Nonnull Store<EntityStore> store,
        @Nonnull Ref<EntityStore> ref, @Nonnull PlayerRef player, @Nonnull World world) {
        collect(world, rideType).thenAccept(rows -> {
            world.execute(() -> {
                if (!ref.isValid()) return;
                player.sendMessage(Message.raw("[PogoJump] Online scores (" + rows.size() + " players)"));
                int rank = 1;
                for (ScoreRow row : rows) {
                    player.sendMessage(Message.raw(rank++ + ". " + row.name()
                        + " | Current: " + row.current() + " | Highscore: " + row.best()));
                }
            });
        });
    }
}
