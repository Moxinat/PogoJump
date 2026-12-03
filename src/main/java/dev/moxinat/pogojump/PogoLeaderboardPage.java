package dev.moxinat.pogojump;

import com.hypixel.hytale.codec.Codec;
import com.hypixel.hytale.codec.KeyedCodec;
import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.packets.interface_.CustomPageLifetime;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.entity.entities.player.pages.InteractiveCustomUIPage;
import com.hypixel.hytale.protocol.packets.interface_.CustomUIEventBindingType;
import com.hypixel.hytale.server.core.ui.builder.UIEventBuilder;
import com.hypixel.hytale.server.core.ui.builder.EventData;
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import javax.annotation.Nonnull;
import java.util.List;

/** Read-only native leaderboard opened by the existing riding Use (F) interaction. */
final class PogoLeaderboardPage extends InteractiveCustomUIPage<PogoLeaderboardPage.TabEvent> {
    static final class TabEvent {
        static final BuilderCodec<TabEvent> CODEC = BuilderCodec.builder(TabEvent.class, TabEvent::new)
            .append(new KeyedCodec<>("Tab", Codec.STRING),
                (data, tab) -> data.tab = tab, data -> data.tab)
            .add().build();
        private String tab;
    }

    private boolean skinsTab;
    private static final String UI = "PogoJump/";
    private final List<PogoScoresCommand.ScoreRow> rows;
    private final String viewer;

    private PogoLeaderboardPage(PlayerRef player, List<PogoScoresCommand.ScoreRow> rows) {
        super(player, CustomPageLifetime.CanDismiss, TabEvent.CODEC);
        this.rows = List.copyOf(rows);
        this.viewer = player.getUsername();
    }

    static void open(PlayerRef player, Ref<EntityStore> rider, Store<EntityStore> store,
                     ComponentType<EntityStore, PogoAttachmentTest> rideType, PogoAttachmentTest ride) {
        World world = store.getExternalData().getWorld();
        // Queue outside the movement tick, then read each player's own world store.
        world.execute(() -> {
            if (!rider.isValid() || rider.getStore() != store || store.getComponent(rider, rideType) != ride) return;
            PogoScoresCommand.collect(world, rideType).thenAccept(rows -> world.execute(() -> {
                if (!rider.isValid() || rider.getStore() != store || store.getComponent(rider, rideType) != ride) return;
                Player entity = store.getComponent(rider, Player.getComponentType());
                if (entity != null) entity.getPageManager().openCustomPage(rider, store, new PogoLeaderboardPage(player, rows));
            }));
        });
    }

    @Override public void build(@Nonnull Ref<EntityStore> ref, @Nonnull UICommandBuilder cmd,
        @Nonnull UIEventBuilder events, @Nonnull Store<EntityStore> store) {
        if (skinsTab) {
            cmd.append(UI + "Skins.ui");
            // Currently the equipped pogo always uses the default texture.
            cmd.set("#SkinName.Text", PogoSkinRegistry.getDefault().displayName());
            cmd.set("#SkinPreview.ItemId", "PogoStick");
            events.addEventBinding(CustomUIEventBindingType.Activating, "#LeaderboardTab",
                EventData.of("Tab", "leaderboard"));
            return;
        }
        cmd.append(UI + "Leaderboard.ui");
        events.addEventBinding(CustomUIEventBindingType.Activating, "#SkinsTab",
            EventData.of("Tab", "skins"));
        cmd.set("#OnlineCount.Text", rows.size() + " players online");
        int ownRank = 0, ownBest = 0, ownCurrent = 0;
        for (int i = 0; i < rows.size(); i++) {
            var row = rows.get(i);
            boolean self = viewer.equals(row.name());
            if (self) {
                ownRank = i + 1;
                ownBest = row.best();
                ownCurrent = row.current();
            }
            String template = i == 0 ? "LeaderboardGold.ui" : self ? "LeaderboardSelf.ui" : "LeaderboardRow.ui";
            cmd.append("#Ranking", UI + template);
            String at = "#Ranking[" + i + "] ";
            cmd.set(at + "#Rank.Text", "#" + (i + 1));
            cmd.set(at + "#Name.Text", row.name() + (self ? " (YOU)" : ""));
            cmd.set(at + "#Best.Text", Integer.toString(row.best()));
            cmd.set(at + "#Current.Text", Integer.toString(row.current()));
        }
        cmd.set("#OwnRank.Text", ownRank == 0 ? "-" : "#" + ownRank);
        cmd.set("#OwnBest.Text", Integer.toString(ownBest));
        cmd.set("#OwnCurrent.Text", Integer.toString(ownCurrent));
        cmd.set("#Empty.Visible", rows.isEmpty());
    }

    @Override public void handleDataEvent(@Nonnull Ref<EntityStore> ref, @Nonnull Store<EntityStore> store,
        @Nonnull TabEvent data) {
        if ("skins".equals(data.tab)) skinsTab = true;
        else if ("leaderboard".equals(data.tab)) skinsTab = false;
        else { sendUpdate(new UICommandBuilder(), new UIEventBuilder(), false); return; }
        UICommandBuilder cmd = new UICommandBuilder();
        UIEventBuilder events = new UIEventBuilder();
        build(ref, cmd, events, store);
        sendUpdate(cmd, events, true);
    }
}
