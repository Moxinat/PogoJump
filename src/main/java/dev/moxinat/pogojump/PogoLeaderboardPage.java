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
            .append(new KeyedCodec<>("SelectedTab", Codec.STRING),
                (data, tab) -> data.tab = tab, data -> data.tab)
            .add()
            .append(new KeyedCodec<>("Action", Codec.STRING),
                (data, action) -> data.action = action, data -> data.action)
            .add()
            .append(new KeyedCodec<>("Preview", Codec.STRING),
                (data, skin) -> data.preview = skin, data -> data.preview)
            .add()
            .append(new KeyedCodec<>("Equip", Codec.STRING),
                (data, skin) -> data.equip = skin, data -> data.equip)
            .add()
            .append(new KeyedCodec<>("Color", Codec.STRING),
                (data, color) -> data.color = color, data -> data.color)
            .add().build();
        private String color;
        private String equip;
        private String tab;
        private String action;
        private String preview;
    }

    private String tab = "leaderboard";
    private PogoColors draftColors = PogoColors.DEFAULT_PREVIEW;
    private String previewSkinId = PogoSkinRegistry.DEFAULT_SKIN_ID;
    private static final String UI = "PogoJump/";
    private final List<PogoScoresCommand.ScoreRow> rows;
    private final String viewer;
    private final ComponentType<EntityStore, PogoAttachmentTest> rideType;
    private final PogoAttachmentTest ride;

    private PogoLeaderboardPage(PlayerRef player, List<PogoScoresCommand.ScoreRow> rows,
        ComponentType<EntityStore, PogoAttachmentTest> rideType, PogoAttachmentTest ride) {
        super(player, CustomPageLifetime.CanDismiss, TabEvent.CODEC);
        this.rows = List.copyOf(rows);
        this.viewer = player.getUsername();
        this.rideType = rideType;
        this.ride = ride;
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
                if (entity != null) entity.getPageManager().openCustomPage(rider, store, new PogoLeaderboardPage(player, rows, rideType, ride));
            }));
        });
    }

    @Override public void build(@Nonnull Ref<EntityStore> ref, @Nonnull UICommandBuilder cmd,
        @Nonnull UIEventBuilder events, @Nonnull Store<EntityStore> store) {
        var playerData = store.getComponent(ref, PogoPlayerData.getComponentType());
        boolean allowed = playerData != null && playerData.canCustomize();
        if ("customize".equals(tab) && !allowed) tab = "skins";
        cmd.append(UI + switch (tab) {
            case "skins" -> "Skins.ui";
            case "customize" -> "Customize.ui";
            default -> "Leaderboard.ui";
        });
        events.addEventBinding(CustomUIEventBindingType.SelectedTabChanged, "#MenuTabs",
            EventData.of("Action", "SelectedTabChanged"), false);
        cmd.set("#CustomizeHint.Visible", !allowed);
        if ("customize".equals(tab)) {
            buildColors(ref, cmd, events, store, playerData);
            return;
        }
        if ("skins".equals(tab)) {
            buildSkins(ref, cmd, events, store);
            return;
        }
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

    private void buildSkins(Ref<EntityStore> ref, UICommandBuilder cmd,
        UIEventBuilder events, Store<EntityStore> store) {
        PogoPlayerData data = store.getComponent(ref, PogoPlayerData.getComponentType());
        int best = data == null ? 0 : data.getHighScore();
        var equipped = PogoPlayerData.equippedOrDefault(data);
        var preview = PogoSkinRegistry.get(previewSkinId).orElse(equipped);
        cmd.set("#SkinName.Text", preview.displayName());
        cmd.set("#SkinPreview.ItemId", preview.previewItemId());
        boolean customBase = data != null && data.getCustomColors() != null
            && PogoSkinRegistry.DEFAULT_SKIN_ID.equals(preview.id());
        cmd.set("#SkinStatus.Text", customBase
            ? (preview.id().equals(equipped.id()) ? "EQUIPPED - CUSTOM COLORS" : "CUSTOM COLORS SAVED")
            : preview.id().equals(equipped.id()) ? "EQUIPPED"
            : preview.isUnlocked(best) ? "UNLOCKED - PREVIEW" : "LOCKED - PREVIEW");
        boolean selected = preview.id().equals(equipped.id());
        boolean unlocked = preview.isUnlocked(best);
        boolean activeRide = store.getComponent(ref, rideType) == ride;
        cmd.set("#EquipButton.Text", selected ? "Equipped" : !unlocked ? "Locked" : "Equip");
        cmd.set("#EquipButton.Disabled", selected || !unlocked || !activeRide || data == null);
        if (!selected && unlocked && activeRide && data != null) {
            events.addEventBinding(CustomUIEventBindingType.Activating, "#EquipButton", EventData.of("Equip", preview.id()));
        }
        int i = 0;
        for (var skin : PogoSkinRegistry.getAll()) {
            cmd.append("#SkinList", UI + "SkinCard.ui");
            String at = "#SkinList[" + i++ + "] ";
            cmd.set(at + "#CardPreview.ItemId", skin.previewItemId());
            cmd.set(at + "#CardName.Text", skin.displayName());
            cmd.set(at + "#CardStatus.Text", skin.id().equals(equipped.id()) ? "Equipped"
                : skin.isUnlocked(best) ? "Unlocked" : skin.requiredScore() + " points required");
            cmd.set(at + "#PreviewButton.Text", skin.id().equals(preview.id()) ? "Viewing" : "Preview");
            cmd.set(at + "#PreviewButton.Disabled", skin.id().equals(preview.id()));
            events.addEventBinding(CustomUIEventBindingType.Activating, at + "#PreviewButton",
                EventData.of("Preview", skin.id()));
        }
        var next = PogoSkinRegistry.getAll().stream()
            .filter(skin -> !skin.isUnlocked(best))
            .min(java.util.Comparator.comparingInt(PogoSkinRegistry.Skin::requiredScore));
        if (next.isPresent()) {
            var skin = next.get();
            cmd.set("#NextUnlock.Text", "Next unlock: " + skin.displayName());
            cmd.set("#ProgressText.Text", best + " / " + skin.requiredScore() + "  -  " + (skin.requiredScore() - best) + " to go");
            cmd.set("#UnlockProgress.Value", Math.min(1f, (float) best / skin.requiredScore()));
        } else {
            cmd.set("#NextUnlock.Text", "All skins unlocked");
            cmd.set("#ProgressText.Text", "Personal best: " + best);
            cmd.set("#UnlockProgress.Value", 1f);
        }
    }

    private void buildColors(Ref<EntityStore> ref, UICommandBuilder cmd, UIEventBuilder events,
        Store<EntityStore> store, PogoPlayerData data) {
        cmd.set("#ColorSelection.Text", draftColors.body() + " / " + draftColors.handle() + " / " + draftColors.light());
        bindColors(cmd, events, "Body", PogoColors.BODY, draftColors.body());
        bindColors(cmd, events, "Handle", PogoColors.HANDLE, draftColors.handle());
        bindColors(cmd, events, "Light", PogoColors.LIGHT, draftColors.light());
        boolean active = data != null && data.canCustomize() && store.getComponent(ref, rideType) == ride;
        PogoColors savedColors = data == null ? null : data.getCustomColors();
        boolean applied = data != null && draftColors.equals(
            savedColors == null ? PogoColors.DEFAULT_PREVIEW : savedColors);
        cmd.set("#ApplyColors.Text", applied ? "Equipped" : "Apply Colors");
        cmd.set("#ApplyColors.Disabled", !active || applied);
        cmd.set("#ResetColors.Disabled", !active || data.getCustomColors() == null);
        if (active && !applied)
            events.addEventBinding(CustomUIEventBindingType.Activating, "#ApplyColors", EventData.of("Action", "ApplyColors"));
        if (active && data.getCustomColors() != null)
            events.addEventBinding(CustomUIEventBindingType.Activating, "#ResetColors", EventData.of("Action", "ResetColors"));
    }

    private static void bindColors(UICommandBuilder cmd, UIEventBuilder events,
        String part, List<String> colors, String selected) {
        for (int i = 0; i < colors.size(); i++) {
            String color = colors.get(i);
            String selector = "#Color" + part + i;
            boolean current = color.equals(selected);
            cmd.set(selector + ".Disabled", current);
            cmd.set(selector + ".Text", current ? color + " *" : color);
            if (!current) events.addEventBinding(CustomUIEventBindingType.Activating,
                selector, EventData.of("Color", part + ":" + color));
        }
    }

    @Override public void handleDataEvent(@Nonnull Ref<EntityStore> ref, @Nonnull Store<EntityStore> store,
        @Nonnull TabEvent data) {
        if (data.tab != null) {
            System.out.println("[PogoJump] Native tab selected: " + data.tab);
            if (!List.of("skins", "leaderboard", "customize").contains(data.tab)) return;
            var saved = store.getComponent(ref, PogoPlayerData.getComponentType());
            if ("customize".equals(data.tab) && (saved == null || !saved.canCustomize())) {
                // Native tabs have no documented per-tab Disabled property.
                // Restore the active tab and reject the request server-side.
                UICommandBuilder reset = new UICommandBuilder();
                reset.set("#MenuTabs.SelectedTab", tab);
                sendUpdate(reset, new UIEventBuilder(), false);
                return;
            }
            if (tab.equals(data.tab)) return;
            tab = data.tab;
            if ("skins".equals(tab)) previewSkinId = PogoPlayerData.equippedOrDefault(saved).id();
            if ("customize".equals(tab)) {
                PogoColors stored = saved.getCustomColors();
                draftColors = stored == null ? PogoColors.DEFAULT_PREVIEW : stored;
            }
        } else if ("customize".equals(tab) && data.color != null) {
            var saved = store.getComponent(ref, PogoPlayerData.getComponentType());
            if (saved == null || !saved.canCustomize()) return;
            String[] parts = data.color.split(":", -1);
            if (parts.length != 2) return;
            draftColors = draftColors.withColor(parts[0], parts[1]);
        } else if ("customize".equals(tab) && ("ApplyColors".equals(data.action) || "ResetColors".equals(data.action))) {
            boolean reset = "ResetColors".equals(data.action);
            if (PogoAttachmentTest.equipColors(ref, store, rideType, ride, reset ? null : draftColors)) {
                if (reset) draftColors = PogoColors.DEFAULT_PREVIEW;
            } else {
                playerRef.sendMessage(com.hypixel.hytale.server.core.Message.raw("[PogoJump] Cannot apply these colors."));
            }
        } else if ("skins".equals(tab) && data.equip != null) {
            if (data.equip.equals(previewSkinId) && PogoAttachmentTest.equipSkin(ref, store, rideType, ride, data.equip)) {
                previewSkinId = data.equip;
            } else {
                playerRef.sendMessage(com.hypixel.hytale.server.core.Message.raw("[PogoJump] Cannot equip this skin."));
            }
        } else if ("skins".equals(tab) && data.preview != null && PogoSkinRegistry.get(data.preview).isPresent()) {
            previewSkinId = data.preview;
        } else {
            if ("SelectedTabChanged".equals(data.action)) {
                System.out.println("[PogoJump] Native tab event missing SelectedTab");
                return;
            }
            sendUpdate(new UICommandBuilder(), new UIEventBuilder(), false);
            return;
        }
        UICommandBuilder cmd = new UICommandBuilder();
        UIEventBuilder events = new UIEventBuilder();
        build(ref, cmd, events, store);
        sendUpdate(cmd, events, true);
    }
}
