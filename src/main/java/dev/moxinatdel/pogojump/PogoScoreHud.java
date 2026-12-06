package dev.moxinatdel.pogojump;

import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.dependency.Dependency;
import com.hypixel.hytale.component.dependency.Order;
import com.hypixel.hytale.component.dependency.SystemDependency;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.tick.EntityTickingSystem;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.entity.entities.player.hud.CustomUIHud;
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import javax.annotation.Nonnull;
import java.util.Set;

/** Presentation only: animated points never change the authoritative score. */
final class PogoScoreHud extends CustomUIHud {
    private static final String KEY = "PogoJump_Score";
    private static final long UPDATE_INTERVAL = 50_000_000L;
    private static final long GAIN_DURATION = 700_000_000L;
    private static final long PULSE_DURATION = 180_000_000L;
    private static final long RESULT_DURATION = 1_600_000_000L;

    private final PogoRide ride;
    private long lastUpdate, gainUntil, pulseUntil, lastFinish;
    private int displayed, previousTarget, gain;
    private boolean wasActive;
    private View lastView;

    private record View(int score, int best, int coins, String status, String gain, boolean pulse, boolean record) {}

    private PogoScoreHud(PlayerRef player, PogoRide ride) {
        super(player, KEY);
        this.ride = ride;
    }

    @Override protected void build(@Nonnull UICommandBuilder cmd) {
        cmd.append("PogoJump/ScoreHud.ui");
    }

    private void refresh(int best, int coins, long now) {
        if (now - lastUpdate < UPDATE_INTERVAL) return;
        lastUpdate = now;
        boolean active = ride.hasActiveScore();
        long finish = ride.getScoreFinishedAt();
        boolean justFinished = finish != lastFinish;
        boolean result = !active && finish != 0 && now - finish < RESULT_DURATION;
        int target = active ? ride.getCurrentScore() : result ? ride.getFinishedScore() : 0;

        // A new series starts from zero even when it follows the previous one
        // in the same game tick. Never animate a lost series backwards.
        if ((active && (!wasActive || justFinished)) || target < previousTarget) {
            displayed = 0;
            previousTarget = 0;
            gain = 0;
            gainUntil = pulseUntil = 0;
        }
        if (target > previousTarget) {
            int delta = target - previousTarget;
            gain = now < gainUntil ? (int) Math.min(Integer.MAX_VALUE, (long) gain + delta) : delta;
            gainUntil = now + GAIN_DURATION;
            pulseUntil = now + PULSE_DURATION;
        }
        if (displayed < target) {
            int remaining = target - displayed;
            displayed += Math.min(remaining, Math.max(1, (int) Math.ceil(remaining * 0.30)));
        }
        previousTarget = target;
        wasActive = active;
        lastFinish = finish;

        boolean record = active ? target > best : result && ride.isFinishedNewRecord();
        String status = record ? "NEW PERSONAL BEST" : active ? "CURRENT SCORE" : result ? "FINAL SCORE" : "CURRENT SCORE";
        View view = new View(displayed, best, coins, status, now < gainUntil ? "+" + gain : "",
            now < pulseUntil, record);
        if (view.equals(lastView)) return;
        lastView = view;

        UICommandBuilder cmd = new UICommandBuilder();
        cmd.set("#ScoreValue.Text", Integer.toString(view.score()));
        cmd.set("#ScorePulse.Text", Integer.toString(view.score()));
        cmd.set("#ScoreValue.Visible", !view.pulse());
        cmd.set("#ScorePulse.Visible", view.pulse());
        cmd.set("#ScoreStatus.Text", view.status());
        cmd.set("#BestValue.Text", "BEST  " + view.best());
        cmd.set("#CoinValue.Text", "COINS  " + view.coins());   // 0.3.54
        cmd.set("#GainValue.Text", view.gain());
        cmd.set("#GainValue.Visible", !view.gain().isEmpty());
        cmd.set("#RecordAccent.Visible", view.record());
        update(false, cmd);
    }

    /** Own a keyed HUD only while the matching ride exists. Other mods' HUDs remain untouched. */
    static final class TickSystem extends EntityTickingSystem<EntityStore> {
        private final ComponentType<EntityStore, PogoRide> rideType;

        TickSystem(ComponentType<EntityStore, PogoRide> rideType) {
            this.rideType = rideType;
        }

        @Nonnull @Override public Query<EntityStore> getQuery() {
            return Query.and(Player.getComponentType(), PlayerRef.getComponentType());
        }

        @Nonnull @Override public Set<Dependency<EntityStore>> getDependencies() {
            return Set.of(new SystemDependency<>(Order.AFTER, PogoRide.FollowSystem.class));
        }

        @Override public void tick(float dt, int index, @Nonnull ArchetypeChunk<EntityStore> chunk,
            @Nonnull Store<EntityStore> store, @Nonnull CommandBuffer<EntityStore> commands) {
            Player player = chunk.getComponent(index, Player.getComponentType());
            PlayerRef playerRef = chunk.getComponent(index, PlayerRef.getComponentType());
            if (player == null || playerRef == null) return;
            Ref<EntityStore> ref = chunk.getReferenceTo(index);
            var ride = commands.getComponent(ref, rideType);
            var manager = player.getHudManager();
            var existing = manager.getCustomHud(KEY);
            if (ride == null || !ride.isRider()) {
                if (existing instanceof PogoScoreHud) manager.removeCustomHud(playerRef, KEY);
                return;
            }
            PogoScoreHud hud;
            if (existing instanceof PogoScoreHud current && current.ride == ride) {
                hud = current;
            } else {
                hud = new PogoScoreHud(playerRef, ride);
                manager.addCustomHud(playerRef, hud);
            }
            var data = commands.getComponent(ref, PogoPlayerData.getComponentType());
            hud.refresh(data == null ? 0 : data.getHighScore(), data == null ? 0 : data.getCoins(), System.nanoTime());
        }
    }
}
