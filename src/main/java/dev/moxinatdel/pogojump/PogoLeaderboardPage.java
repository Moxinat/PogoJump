package dev.moxinatdel.pogojump;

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
import java.util.UUID;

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
            .append(new KeyedCodec<>("Buy", Codec.STRING),
                (data, skin) -> data.buy = skin, data -> data.buy)
            .add()
            .append(new KeyedCodec<>("Equip", Codec.STRING),
                (data, skin) -> data.equip = skin, data -> data.equip)
            .add()
            .append(new KeyedCodec<>("Color", Codec.STRING),
                (data, color) -> data.color = color, data -> data.color)
            .add()
            .append(new KeyedCodec<>("@FlipStyle", Codec.STRING),
                (data, v) -> data.flipStyle = v, data -> data.flipStyle)
            .add()
            .append(new KeyedCodec<>("Trail", Codec.STRING),
                (data, v) -> data.trail = v, data -> data.trail)
            .add()
            .append(new KeyedCodec<>("Drop", Codec.STRING),   // 0.4.39
                (data, v) -> data.drop = v, data -> data.drop)
            .add()
            .append(new KeyedCodec<>("Addon", Codec.STRING),   // 0.4.52
                (data, v) -> data.addon = v, data -> data.addon)
            .add()
            // 0.4.41: sounds and presets
            .append(new KeyedCodec<>("@SoundBounce", Codec.STRING), (data, v) -> data.slotValue("BOUNCE", v), data -> null).add()
            .append(new KeyedCodec<>("@SoundBoost", Codec.STRING), (data, v) -> data.slotValue("BOOST", v), data -> null).add()
            .append(new KeyedCodec<>("@SoundExtra", Codec.STRING), (data, v) -> data.slotValue("EXTRA", v), data -> null).add()
            .append(new KeyedCodec<>("@SoundSprint", Codec.STRING), (data, v) -> data.slotValue("SPRINT", v), data -> null).add()
            .append(new KeyedCodec<>("@SoundLand", Codec.STRING), (data, v) -> data.slotValue("LAND", v), data -> null).add()
            .append(new KeyedCodec<>("SoundPlay", Codec.STRING), (data, v) -> data.soundPlay = v, data -> data.soundPlay).add()
            .append(new KeyedCodec<>("SoundBuy", Codec.STRING), (data, v) -> data.soundBuy = v, data -> data.soundBuy).add()
            .append(new KeyedCodec<>("@Preset", Codec.STRING), (data, v) -> data.preset = v, data -> data.preset).add()
            .build();
        private String slot, slotSound, soundPlay, soundBuy, preset;   // 0.4.41
        private void slotValue(String which, String v) { if (v != null) { slot = which; slotSound = v; } }
        private String drop;    // 0.4.39: Customize tab drop cards
        private String addon;   // 0.4.52: Customize tab addon cards
        private String trail;   // 0.3.75: Customize tab trail cards
        private String flipStyle;   // 0.3.47 (DEL build): flip style dropdown on the Skins tab
        private String color;
        private String equip;
        private String buy;   // 0.3.68
        private String tab;
        private String action;
        private String preview;
    }

    private String tab = "leaderboard";
    private int presetSlot = 0;   // 0.4.41: the preset picked in the dropdown
    /** 0.4.41: true while sending an in-place update (same tab): the page isn't rebuilt (that jumped
     *  the scroll back to the top), only its texts / states change. Every button is bound once, when
     *  the tab is built, so nothing needs re-binding; the handler checks what's allowed. */
    private boolean refreshing;
    private String statTab = "stat_score";   // 0.3.73
    private PogoColors draftColors = PogoColors.DEFAULT_PREVIEW;
    private boolean draftWhite;   // 0.4.43: White light picked (not applied yet)
    private String previewSkinId = PogoSkinRegistry.DEFAULT_SKIN_ID;
    private static final String UI = "PogoJump/";
    private volatile List<PogoScoresCommand.ScoreRow> rows;
    private final String viewer;
    private final ComponentType<EntityStore, PogoRide> rideType;
    private final PogoRide ride;

    private PogoLeaderboardPage(PlayerRef player, List<PogoScoresCommand.ScoreRow> rows,
        ComponentType<EntityStore, PogoRide> rideType, PogoRide ride) {
        super(player, CustomPageLifetime.CanDismiss, TabEvent.CODEC);
        this.rows = List.copyOf(rows);
        this.viewer = player.getUsername();
        this.rideType = rideType;
        this.ride = ride;
    }

    /** 0.3.53: last leaderboard rows, so the menu can open at once while fresh rows are fetched. */
    private static volatile List<PogoScoresCommand.ScoreRow> LAST_ROWS = List.of();

    static void open(PlayerRef player, Ref<EntityStore> rider, Store<EntityStore> store,
                     ComponentType<EntityStore, PogoRide> rideType, PogoRide ride) {
        World world = store.getExternalData().getWorld();
        // Queue outside the movement tick, then open straight away.
        world.execute(() -> openNow(player, rider, store, rideType, ride));
    }

    /** World thread, outside a system tick: open the menu now with the last known rows, then
     *  refresh the leaderboard when the fresh rows come in (they're read from every world). */
    static void openNow(PlayerRef player, Ref<EntityStore> rider, Store<EntityStore> store,
                        ComponentType<EntityStore, PogoRide> rideType, PogoRide ride) {
        if (!rider.isValid() || rider.getStore() != store || store.getComponent(rider, rideType) != ride) return;
        Player entity = store.getComponent(rider, Player.getComponentType());
        if (entity == null) return;
        PogoLeaderboardPage page = new PogoLeaderboardPage(player, LAST_ROWS, rideType, ride);
        entity.getPageManager().openCustomPage(rider, store, page);
        World world = store.getExternalData().getWorld();
        PogoScoresCommand.collect(world, rideType).thenAccept(rows -> {
            LAST_ROWS = List.copyOf(rows);
            world.execute(() -> page.refreshRows(rows, rider, store, entity));
        });
    }

    /** Fresh rows arrived: redraw if this page is still the open one. */
    private void refreshRows(List<PogoScoresCommand.ScoreRow> fresh, Ref<EntityStore> rider, Store<EntityStore> store, Player entity) {
        if (!rider.isValid() || entity.getPageManager().getCustomPage() != this) return;
        if (fresh.equals(rows)) return;
        rows = List.copyOf(fresh);
        if (!"leaderboard".equals(tab)) return;   // 0.4.41: don't rebuild (and jump the scroll on) other tabs
        UICommandBuilder cmd = new UICommandBuilder();
        UIEventBuilder events = new UIEventBuilder();
        build(rider, cmd, events, store);
        sendUpdate(cmd, events, true);
    }

    @Override public void build(@Nonnull Ref<EntityStore> ref, @Nonnull UICommandBuilder cmd,
        @Nonnull UIEventBuilder events, @Nonnull Store<EntityStore> store) {
        var playerData = store.getComponent(ref, PogoPlayerData.getComponentType());
        boolean allowed = playerData != null && playerData.canCustomize();
        if (!refreshing) cmd.append(UI + switch (tab) {
            case "skins" -> "Skins.ui";
            case "customize" -> "Customize.ui";
            default -> "Leaderboard.ui";
        });
        events.addEventBinding(CustomUIEventBindingType.SelectedTabChanged, "#MenuTabs",
            EventData.of("Action", "SelectedTabChanged"), false);
        cmd.set("#CustomizeHint.Visible", !allowed);
        if ("customize".equals(tab)) {
            buildColors(ref, cmd, events, store, playerData);
            buildTrails(cmd, events, playerData);
            buildDrops(cmd, events, playerData);   // 0.4.39
            buildAddons(cmd, events, playerData);  // 0.4.52
            buildSounds(cmd, events, playerData);  // 0.4.41
            buildPresets(cmd, events, playerData); // 0.4.41
            boolean shown = playerData == null || playerData.isCrownShown();   // 0.3.82
            cmd.set("#CrownToggle.Text", shown ? "Record Crown: On" : "Record Crown: Off");
            events.addEventBinding(CustomUIEventBindingType.Activating, "#CrownToggle",
                EventData.of("Action", "CrownToggle"), false);
            boolean continuous = playerData != null && playerData.isTrailContinuous();   // 0.4.40
            cmd.set("#TrailToggle.Text", continuous ? "Continuous Trail: On" : "Continuous Trail: Off");
            events.addEventBinding(CustomUIEventBindingType.Activating, "#TrailToggle",
                EventData.of("Action", "TrailToggle"), false);
            return;
        }
        if ("skins".equals(tab)) {
            buildSkins(ref, cmd, events, store);
            return;
        }
        buildLeaderboard(ref, cmd, events, store);
    }

    /** 0.3.73: one board per stat, every player who ever rode (offline too), banned players hidden.
     *  0.3.75: mockup layout - YOUR RECORDS cards on the left pick the board; crown / medals for the top three. */
    private void buildLeaderboard(Ref<EntityStore> ref, UICommandBuilder cmd, UIEventBuilder events, Store<EntityStore> store) {
        PogoStats.Stat stat = PogoStats.Stat.of(statTab.substring("stat_".length()));
        if (stat == null) stat = PogoStats.Stat.SCORE;
        UUID me = playerRef.getUuid();
        // Left: one card per record with your value and rank.
        PogoStats.Stat[] all = PogoStats.Stat.values();
        for (int c = 0; c < all.length; c++) {
            PogoStats.Stat s = all[c];
            cmd.append("#RecordCards", UI + "RecordCard.ui");
            String at = "#RecordCards[" + c + "] ";
            int rank = 0;
            for (PogoStats.Row r : PogoStats.ranking(s)) if (r.id().equals(me)) { rank = r.rank(); break; }
            cmd.set(at + "#CardLabel.Text", s.label.toUpperCase(java.util.Locale.ROOT));
            cmd.set(at + "#CardValue.Text", PogoStats.unitText(s, PogoStats.get(me, s)));
            String badge = rank == 1 ? "Gold" : rank == 2 ? "Silver" : rank == 3 ? "Bronze" : "Plain";
            cmd.set(at + "#Badge" + badge + ".Visible", true);
            cmd.set(at + "#Badge" + badge + "Text.Text", rank == 0 ? "-" : "#" + rank);
            cmd.set(at + "#Sel.Visible", s == stat);
            events.addEventBinding(CustomUIEventBindingType.Activating, at + "#Card",
                EventData.of("SelectedTab", "stat_" + s.id), false);
        }
        java.util.Set<UUID> online = new java.util.HashSet<>();
        for (PlayerRef p : com.hypixel.hytale.server.core.universe.Universe.get().getPlayers()) online.add(p.getUuid());
        List<PogoStats.Row> board = PogoStats.ranking(stat);
        PogoStats.Row mine = null;
        for (PogoStats.Row r : board) if (r.id().equals(me)) { mine = r; break; }
        long myValue = PogoStats.get(me, stat);
        String upper = stat.label.toUpperCase(java.util.Locale.ROOT);
        cmd.set("#BoardTitle.Text", upper);
        cmd.set("#BoardDesc.Text", stat.desc);
        cmd.set("#BoardCount.Text", board.size() + (board.size() == 1 ? " player ranked" : " players ranked"));
        cmd.set("#ValueHeader.Text", upper);
        cmd.set("#OwnBestLabel.Text", "YOU");
        cmd.set("#OwnRank.Text", mine == null ? "-" : "#" + mine.rank());
        if (mine != null && mine.rank() <= 3)
            cmd.set("#OwnIcon" + (mine.rank() == 1 ? "Gold" : mine.rank() == 2 ? "Silver" : "Bronze") + ".Visible", true);
        cmd.set("#OwnBest.Text", PogoStats.unitText(stat, myValue));
        cmd.set("#RecordText.Text", board.isEmpty() ? "-" : board.get(0).name() + "  " + PogoStats.unitText(stat, board.get(0).value()));
        for (int i = 0; i < board.size(); i++) {
            PogoStats.Row r = board.get(i);
            boolean self = r.id().equals(me);
            String template = r.rank() <= 3 ? medal(r.rank()) : self ? "LeaderboardSelf.ui" : "LeaderboardRow.ui";
            cmd.append("#Ranking", UI + template);
            String at = "#Ranking[" + i + "] ";
            cmd.set(at + "#Rank.Text", "#" + r.rank());
            cmd.set(at + "#Name.Text", r.name() + (self ? " (YOU)" : ""));
            cmd.set(at + "#Best.Text", PogoStats.unitText(stat, r.value()));
            cmd.set(at + "#Current.Text", online.contains(r.id()) ? "online" : "");
        }
        cmd.set("#Empty.Visible", board.isEmpty());
        cmd.set("#MinHint.Text", "Banned players hidden  |  minimum " + PogoStats.unitText(stat, PogoStats.min(stat))
            + " to be listed  |  ties go to whoever got there first");
    }

    /** 0.3.75: trail cards on the Customize tab - equip an owned trail, or buy one with coins. */
    private void buildTrails(UICommandBuilder cmd, UIEventBuilder events, PogoPlayerData data) {
        String current = data == null ? PogoTrails.DEFAULT : data.getTrail();
        int coins = data == null ? 0 : data.getCoins();
        for (int i = 0; i < PogoTrails.ALL.size(); i++) {
            PogoTrails.Trail t = PogoTrails.ALL.get(i);
            boolean equipped = t.id().equals(current);
            boolean owned = data != null && data.ownsTrail(t);
            cmd.set("#TrailName" + i + ".Text", t.name());
            cmd.set("#TrailSel" + i + ".Visible", equipped);
            cmd.set("#TrailStatus" + i + ".Text", equipped ? "EQUIPPED" : owned ? (t.price() > 0 ? "OWNED" : "FREE") : t.price() + " COINS");
            String btn = "#TrailAct" + i;
            events.addEventBinding(CustomUIEventBindingType.Activating, btn, EventData.of("Trail", t.id()), false);
            if (equipped) {
                cmd.set(btn + ".Text", "On");
                cmd.set(btn + ".Disabled", true);
            } else if (owned) {
                cmd.set(btn + ".Text", "Equip");
                cmd.set(btn + ".Disabled", false);
            } else {
                cmd.set(btn + ".Text", "Buy");
                cmd.set(btn + ".Disabled", data == null || coins < t.price());
            }
        }
    }

    /** 0.4.41: the four sound dropdowns (owned sounds + Disabled) and the sound shop cards. */
    private void buildSounds(UICommandBuilder cmd, UIEventBuilder events, PogoPlayerData data) {
        String[] slots = data == null ? PogoSoundShop.defaults(null) : data.getSoundSlots();
        List<com.hypixel.hytale.server.core.ui.DropdownEntryInfo> entries = new java.util.ArrayList<>();
        entries.add(new com.hypixel.hytale.server.core.ui.DropdownEntryInfo(
            com.hypixel.hytale.server.core.ui.LocalizableString.fromString("Disabled"), PogoSoundShop.OFF));
        for (PogoSoundShop.Sound snd : PogoSoundShop.ALL)
            if (data != null && data.ownsSound(snd))
                entries.add(new com.hypixel.hytale.server.core.ui.DropdownEntryInfo(
                    com.hypixel.hytale.server.core.ui.LocalizableString.fromString(snd.name()), snd.id()));
        String[] boxes = { "#SoundBounce", "#SoundBoost", "#SoundExtra", "#SoundSprint", "#SoundLand" };
        String[] keys = { "@SoundBounce", "@SoundBoost", "@SoundExtra", "@SoundSprint", "@SoundLand" };
        for (int i = 0; i < PogoSoundShop.SLOTS; i++) {
            cmd.set(boxes[i] + ".Entries", entries);
            cmd.set(boxes[i] + ".Value", slots[i]);
            if (data != null) events.addEventBinding(CustomUIEventBindingType.ValueChanged, boxes[i],
                EventData.of(keys[i], boxes[i] + ".Value"), false);
        }
        int coins = data == null ? 0 : data.getCoins();
        java.util.Set<String> inUse = new java.util.HashSet<>(java.util.Arrays.asList(slots));
        for (int i = 0; i < PogoSoundShop.ALL.size(); i++) {
            PogoSoundShop.Sound snd = PogoSoundShop.ALL.get(i);
            boolean owned = data != null && data.ownsSound(snd);
            cmd.set("#SoundName" + i + ".Text", snd.name());
            cmd.set("#SoundStatus" + i + ".Text", inUse.contains(snd.id()) ? "IN USE"
                : owned ? (snd.price() > 0 ? "OWNED" : "FREE") : snd.price() + " COINS");
            events.addEventBinding(CustomUIEventBindingType.Activating, "#SoundPlay" + i, EventData.of("SoundPlay", snd.id()), false);
            String buy = "#SoundBuy" + i;
            events.addEventBinding(CustomUIEventBindingType.Activating, buy, EventData.of("SoundBuy", snd.id()), false);
            if (owned) {
                cmd.set(buy + ".Text", "Owned");
                cmd.set(buy + ".Disabled", true);
            } else {
                cmd.set(buy + ".Text", "Buy");
                cmd.set(buy + ".Disabled", data == null || coins < snd.price());
            }
        }
    }

    /** 0.4.41: the preset dropdown (5 slots) and Load / Save / Delete. Save goes in the first empty
     *  slot; when all 5 are taken you delete one to make room. */
    private void buildPresets(UICommandBuilder cmd, UIEventBuilder events, PogoPlayerData data) {
        List<com.hypixel.hytale.server.core.ui.DropdownEntryInfo> entries = new java.util.ArrayList<>();
        int firstEmpty = -1;
        for (int i = 0; i < PogoPlayerData.PRESET_SLOTS; i++) {
            String p = data == null ? "" : data.getPreset(i);
            if (p.isEmpty() && firstEmpty < 0) firstEmpty = i;
            entries.add(new com.hypixel.hytale.server.core.ui.DropdownEntryInfo(
                com.hypixel.hytale.server.core.ui.LocalizableString.fromString((i + 1) + ". " + PogoPresets.label(p)),
                Integer.toString(i)));
        }
        cmd.set("#Preset.Entries", entries);
        cmd.set("#Preset.Value", Integer.toString(presetSlot));
        boolean selectedSaved = data != null && !data.getPreset(presetSlot).isEmpty();
        cmd.set("#PresetLoad.Disabled", !selectedSaved);
        cmd.set("#PresetDelete.Disabled", !selectedSaved);
        cmd.set("#PresetSave.Disabled", data == null || firstEmpty < 0);
        cmd.set("#PresetSave.Text", firstEmpty < 0 ? "All full" : "Save");
        if (data == null) return;
        events.addEventBinding(CustomUIEventBindingType.ValueChanged, "#Preset", EventData.of("@Preset", "#Preset.Value"), false);
        events.addEventBinding(CustomUIEventBindingType.Activating, "#PresetLoad", EventData.of("Action", "PresetLoad"), false);
        events.addEventBinding(CustomUIEventBindingType.Activating, "#PresetDelete", EventData.of("Action", "PresetDelete"), false);
        events.addEventBinding(CustomUIEventBindingType.Activating, "#PresetSave", EventData.of("Action", "PresetSave"), false);
    }

    /** 0.4.52: addon cards under the drops: Buy, then Turn On / Turn Off. */
    private void buildAddons(UICommandBuilder cmd, UIEventBuilder events, PogoPlayerData data) {
        int coins = data == null ? 0 : data.getCoins();
        for (int i = 0; i < PogoAddons.ALL.size(); i++) {
            PogoAddons.Addon a = PogoAddons.ALL.get(i);
            boolean owned = data != null && data.ownsAddon(a);
            boolean on = owned && data.isAddonOn(a.id());
            String btn = "#AddonAct" + i;
            cmd.set("#AddonName" + i + ".Text", a.name());
            cmd.set("#AddonSel" + i + ".Visible", on);
            cmd.set("#AddonStatus" + i + ".Text", on ? "ON" : owned ? "OFF" : a.price() + " COINS");
            events.addEventBinding(CustomUIEventBindingType.Activating, btn, EventData.of("Addon", a.id()), false);
            cmd.set(btn + ".Text", on ? "Turn Off" : owned ? "Turn On" : "Buy");
            cmd.set(btn + ".Disabled", data == null || (!owned && coins < a.price()));
        }
    }

    /** 0.4.39: drop cards under the trails - same buy / equip rules. */
    private void buildDrops(UICommandBuilder cmd, UIEventBuilder events, PogoPlayerData data) {
        String current = data == null ? PogoDrops.DEFAULT : data.getDrop();
        int coins = data == null ? 0 : data.getCoins();
        for (int i = 0; i < PogoDrops.ALL.size(); i++) {
            PogoDrops.Drop d = PogoDrops.ALL.get(i);
            boolean equipped = d.id().equals(current);
            boolean owned = data != null && data.ownsDrop(d);
            cmd.set("#DropName" + i + ".Text", d.name());
            cmd.set("#DropSel" + i + ".Visible", equipped);
            cmd.set("#DropStatus" + i + ".Text", equipped ? "EQUIPPED" : owned ? (d.price() > 0 ? "OWNED" : "FREE") : d.price() + " COINS");
            String btn = "#DropAct" + i;
            events.addEventBinding(CustomUIEventBindingType.Activating, btn, EventData.of("Drop", d.id()), false);
            if (equipped) {
                cmd.set(btn + ".Text", "On");
                cmd.set(btn + ".Disabled", true);
            } else if (owned) {
                cmd.set(btn + ".Text", "Equip");
                cmd.set(btn + ".Disabled", false);
            } else {
                cmd.set(btn + ".Text", "Buy");
                cmd.set(btn + ".Disabled", data == null || coins < d.price());
            }
        }
    }

    private static String medal(int rank) {
        return rank == 1 ? "LeaderboardGold.ui" : rank == 2 ? "LeaderboardSilver.ui" : "LeaderboardBronze.ui";
    }

    private void buildSkins(Ref<EntityStore> ref, UICommandBuilder cmd,
        UIEventBuilder events, Store<EntityStore> store) {
        PogoPlayerData data = store.getComponent(ref, PogoPlayerData.getComponentType());
        int coins = data == null ? 0 : data.getCoins();   // 0.3.68: skins are bought with coins
        var equipped = PogoPlayerData.equippedOrDefault(data);
        var preview = PogoSkinRegistry.get(previewSkinId).orElse(equipped);
        java.util.function.Predicate<PogoSkinRegistry.Skin> owned = skin ->
            data != null ? data.owns(skin) : skin.requiredScore() <= 0;
        cmd.set("#SkinName.Text", preview.displayName());
        cmd.set("#SkinPreview.ItemId", preview.previewItemId());
        boolean customBase = data != null && data.getCustomColors() != null
            && PogoSkinRegistry.DEFAULT_SKIN_ID.equals(preview.id());
        boolean selected = preview.id().equals(equipped.id());
        boolean unlocked = owned.test(preview);
        cmd.set("#SkinStatus.Text", customBase
            ? (selected ? "EQUIPPED - CUSTOM COLORS" : "CUSTOM COLORS SAVED")
            : selected ? "EQUIPPED"
            : unlocked ? "OWNED - PREVIEW" : preview.requiredScore() + " COINS - PREVIEW");
        boolean activeRide = store.getComponent(ref, rideType) == ride;
        // 0.4.41: one binding for the button; the handler buys or equips whatever is being previewed
        events.addEventBinding(CustomUIEventBindingType.Activating, "#EquipButton", EventData.of("Action", "SkinButton"));
        if (!unlocked) {
            boolean afford = data != null && coins >= preview.requiredScore();
            cmd.set("#EquipButton.Text", afford ? "Buy - " + preview.requiredScore() + " coins"
                : "Need " + (preview.requiredScore() - coins) + " more coins");
            cmd.set("#EquipButton.Disabled", !afford);
        } else {
            cmd.set("#EquipButton.Text", selected ? "Equipped" : "Equip");
            cmd.set("#EquipButton.Disabled", selected || !activeRide || data == null);
        }
        int i = 0;
        for (var skin : PogoSkinRegistry.getAll()) {
            if (!refreshing) cmd.append("#SkinList", UI + "SkinCard.ui");
            String at = "#SkinList[" + i++ + "] ";
            cmd.set(at + "#CardPreview.ItemId", skin.previewItemId());
            cmd.set(at + "#CardName.Text", PogoSkinRegistry.DEFAULT_SKIN_ID.equals(skin.id())
                ? skin.displayName() + " - Customizable" : skin.displayName());
            cmd.set(at + "#CardStatus.Text", skin.id().equals(equipped.id()) ? "Equipped"
                : owned.test(skin) ? (skin.requiredScore() <= 0 ? "Free" : "Owned") : skin.requiredScore() + " coins");
            cmd.set(at + "#PreviewButton.Text", skin.id().equals(preview.id()) ? "Viewing" : "Preview");
            cmd.set(at + "#PreviewButton.Disabled", skin.id().equals(preview.id()));
            events.addEventBinding(CustomUIEventBindingType.Activating, at + "#PreviewButton",
                EventData.of("Preview", skin.id()));
        }
        var next = PogoSkinRegistry.getAll().stream()
            .filter(skin -> !owned.test(skin))
            .min(java.util.Comparator.comparingInt(PogoSkinRegistry.Skin::requiredScore));
        if (next.isPresent()) {
            var skin = next.get();
            cmd.set("#NextUnlock.Text", "Next skin: " + skin.displayName());
            cmd.set("#ProgressText.Text", coins + " / " + skin.requiredScore() + " coins"
                + (coins >= skin.requiredScore() ? "  -  ready to buy!" : "  -  " + (skin.requiredScore() - coins) + " to go"));
            cmd.set("#UnlockProgress.Value", Math.min(1f, (float) coins / skin.requiredScore()));
        } else {
            cmd.set("#NextUnlock.Text", "All skins owned");
            cmd.set("#ProgressText.Text", coins + " coins");
            cmd.set("#UnlockProgress.Value", 1f);
        }
    }

    private void buildColors(Ref<EntityStore> ref, UICommandBuilder cmd, UIEventBuilder events,
        Store<EntityStore> store, PogoPlayerData data) {
        // 0.3.50: flip style lives on this tab (moved from Skins); works whatever skin is equipped.
        cmd.set("#FlipStyle.Value", Integer.toString(PogoRide.flipStyle(playerRef.getUuid())));
        events.addEventBinding(CustomUIEventBindingType.ValueChanged, "#FlipStyle",
            EventData.of("@FlipStyle", "#FlipStyle.Value"), false);
        boolean canColor = data != null && data.canCustomize();
        cmd.set("#ColorSelection.Text", draftColors.body() + " / " + draftColors.handle() + " / "
            + (draftWhite ? "White light" : draftColors.light()));
        // 0.3.61: live 3D preview of the colours you've picked (the held-item variant for them).
        String previewId = "PogoStick_Skin_Custom_" + draftColors.key();   // 0.4.50: capitalised
        cmd.set("#ColorPreview.ItemId", PogoSkinRegistry.itemExists(previewId) ? previewId : "PogoStick_Skin_Custom_Red_Grey_Amber");
        bindColors(cmd, events, "Body", PogoColors.BODY, draftColors.body(), canColor);
        bindColors(cmd, events, "Handle", PogoColors.HANDLE, draftColors.handle(), canColor);
        bindColors(cmd, events, "Light", PogoColors.LIGHT_SWATCHES,
            draftWhite ? PogoColors.WHITE_LIGHT : draftColors.light(), canColor);
        boolean active = data != null && data.canCustomize() && store.getComponent(ref, rideType) == ride;
        PogoColors savedColors = data == null ? null : data.getCustomColors();
        boolean applied = data != null && draftColors.equals(
            savedColors == null ? PogoColors.DEFAULT_PREVIEW : savedColors) && draftWhite == data.isWhiteLight();
        cmd.set("#ApplyColors.Text", applied ? "Equipped" : "Apply Colors");
        cmd.set("#ApplyColors.Disabled", !active || applied);
        cmd.set("#ResetColors.Disabled", !active || data == null || (data.getCustomColors() == null && !data.isWhiteLight()));
        events.addEventBinding(CustomUIEventBindingType.Activating, "#ApplyColors", EventData.of("Action", "ApplyColors"));
        events.addEventBinding(CustomUIEventBindingType.Activating, "#ResetColors", EventData.of("Action", "ResetColors"));
    }

    private static void bindColors(UICommandBuilder cmd, UIEventBuilder events,
        String part, List<String> colors, String selected, boolean enabled) {
        // 0.3.61: round swatches. The gold ring marks the pick; without the Default skin they're
        // disabled (drawn desaturated) and do nothing.
        for (int i = 0; i < colors.size(); i++) {
            String color = colors.get(i);
            String selector = "#Color" + part + i;
            boolean current = color.equals(selected);
            cmd.set("#Ring" + part + i + ".Visible", current);
            cmd.set(selector + ".Disabled", !enabled);
            events.addEventBinding(CustomUIEventBindingType.Activating,   // 0.4.41: always (disabled ones can't be clicked)
                selector, EventData.of("Color", part + ":" + color));
        }
    }

    @Override public void handleDataEvent(@Nonnull Ref<EntityStore> ref, @Nonnull Store<EntityStore> store,
        @Nonnull TabEvent data) {
        String tabBefore = tab;
        if ("skins".equals(tab) && "SkinButton".equals(data.action)) {   // 0.4.41: buy or equip the previewed skin
            PogoPlayerData saved = store.getComponent(ref, PogoPlayerData.getComponentType());
            var skin = PogoSkinRegistry.get(previewSkinId).orElse(null);
            if (saved == null || skin == null) return;
            if (saved.owns(skin)) {
                if (skin.id().equals(saved.getEquippedSkin().id()) || store.getComponent(ref, rideType) != ride) return;
                data.equip = skin.id();
            } else data.buy = skin.id();
            data.action = null;
        }
        if (data.flipStyle != null) {
            try {
                int style = Integer.parseInt(data.flipStyle.trim());
                if (style >= 0 && style < PogoFlipSpin.STYLE_NAMES.length) {
                    PogoRide.setFlipStyle(ref, store, playerRef.getUuid(), style);
                    PogoLog.log("[PogoJump] " + playerRef.getUuid() + " flip style: " + PogoFlipSpin.STYLE_NAMES[style]);
                    playerRef.sendMessage(com.hypixel.hytale.server.core.Message.raw(
                        "[PogoJump] Flip style: " + PogoFlipSpin.STYLE_NAMES[style]));
                }
            } catch (NumberFormatException ignored) { }
            return;
        }
        if (data.tab != null && data.tab.startsWith("stat_")) {   // 0.3.73: a leaderboard board tab
            if (data.tab.equals(statTab)) return;
            statTab = data.tab;
        } else if (data.tab != null) {
            PogoLog.log("[PogoJump] Native tab selected: " + data.tab);
            if (!List.of("skins", "leaderboard", "customize").contains(data.tab)) return;
            var saved = store.getComponent(ref, PogoPlayerData.getComponentType());
            if (tab.equals(data.tab)) return;
            tab = data.tab;
            if ("skins".equals(tab)) previewSkinId = PogoPlayerData.equippedOrDefault(saved).id();
            if ("customize".equals(tab)) {
                PogoColors stored = saved == null ? null : saved.getCustomColors();
                draftColors = stored == null ? PogoColors.DEFAULT_PREVIEW : stored;
                draftWhite = saved != null && saved.isWhiteLight();
            }
        } else if ("customize".equals(tab) && "CrownToggle".equals(data.action)) {   // 0.3.82
            PogoPlayerData saved = store.getComponent(ref, PogoPlayerData.getComponentType());
            if (saved == null) return;
            saved.setCrownShown(!saved.isCrownShown());
            PogoCrown.setShown(playerRef.getUuid(), saved.isCrownShown());   // a ride swaps the model next tick
            playerRef.sendMessage(com.hypixel.hytale.server.core.Message.raw(saved.isCrownShown()
                ? "[PogoJump] Your record crown is on: everyone sees it while you hold a record."
                : "[PogoJump] Your record crown is off: nobody sees it on you (you still keep your records)."));
        } else if ("customize".equals(tab) && data.slot != null) {   // 0.4.41: a sound dropdown
            PogoPlayerData saved = store.getComponent(ref, PogoPlayerData.getComponentType());
            if (saved == null) return;
            PogoSoundShop.Slot slot = PogoSoundShop.Slot.valueOf(data.slot);
            if (saved.getSoundSlots()[slot.ordinal()].equals(data.slotSound)) return;
            if (!saved.setSoundSlot(slot, data.slotSound)) return;
            PogoSounds.setSlots(playerRef.getUuid(), saved.getSoundSlots());
        } else if ("customize".equals(tab) && data.soundPlay != null) {   // 0.4.41: hear it (only you)
            PogoSounds.preview(data.soundPlay, playerRef, ref, store);
            return;
        } else if ("customize".equals(tab) && data.soundBuy != null) {   // 0.4.41
            PogoPlayerData saved = store.getComponent(ref, PogoPlayerData.getComponentType());
            PogoSoundShop.Sound snd = PogoSoundShop.get(data.soundBuy).orElse(null);
            if (saved == null || snd == null || saved.ownsSound(snd)) return;
            if (!saved.buySound(snd.id())) {
                playerRef.sendMessage(com.hypixel.hytale.server.core.Message.raw("[PogoJump] Not enough coins for that sound yet."));
                return;
            }
            playerRef.sendMessage(com.hypixel.hytale.server.core.Message.raw("[PogoJump] Bought the " + snd.name()
                + " sound for " + snd.price() + " coins (" + saved.getCoins() + " left). Pick it in a sound slot."));
            PogoSounds.purchase(playerRef);   // 0.4.42
        } else if ("customize".equals(tab) && data.preset != null) {   // 0.4.41: picked a preset slot
            try {
                int i = Integer.parseInt(data.preset.trim());
                if (i < 0 || i >= PogoPlayerData.PRESET_SLOTS || i == presetSlot) return;
                presetSlot = i;
            } catch (NumberFormatException ex) { return; }
        } else if ("customize".equals(tab) && data.action != null && data.action.startsWith("Preset")) {   // 0.4.41
            PogoPlayerData saved = store.getComponent(ref, PogoPlayerData.getComponentType());
            if (saved == null) return;
            switch (data.action) {
                case "PresetSave" -> {
                    int slot = -1;
                    for (int i = 0; i < PogoPlayerData.PRESET_SLOTS && slot < 0; i++) if (saved.getPreset(i).isEmpty()) slot = i;
                    if (slot < 0) return;
                    saved.setPreset(slot, PogoPresets.snapshot(saved, playerRef.getUuid()));
                    presetSlot = slot;
                    playerRef.sendMessage(com.hypixel.hytale.server.core.Message.raw("[PogoJump] Saved preset " + (slot + 1)
                        + ": " + PogoPresets.label(saved.getPreset(slot)) + "."));
                }
                case "PresetLoad" -> {
                    String p = saved.getPreset(presetSlot);
                    if (p.isEmpty()) return;
                    int skipped = PogoPresets.apply(p, saved, playerRef.getUuid(), ref, store, rideType, ride);
                    PogoColors stored = saved.getCustomColors();
                    draftColors = stored == null ? PogoColors.DEFAULT_PREVIEW : stored;
                    draftWhite = saved.isWhiteLight();
                    playerRef.sendMessage(com.hypixel.hytale.server.core.Message.raw("[PogoJump] Loaded preset " + (presetSlot + 1)
                        + ": " + PogoPresets.label(p) + (skipped > 0 ? " (skipped " + skipped + " thing(s) you don't own)." : ".")));
                }
                case "PresetDelete" -> {
                    saved.setPreset(presetSlot, "");
                    playerRef.sendMessage(com.hypixel.hytale.server.core.Message.raw("[PogoJump] Deleted preset " + (presetSlot + 1) + "."));
                }
                default -> { return; }
            }
        } else if ("customize".equals(tab) && "TrailToggle".equals(data.action)) {   // 0.4.40
            PogoPlayerData saved = store.getComponent(ref, PogoPlayerData.getComponentType());
            if (saved == null) return;
            saved.setTrailContinuous(!saved.isTrailContinuous());
            PogoRide.setTrailContinuous(playerRef.getUuid(), saved.isTrailContinuous());
            playerRef.sendMessage(com.hypixel.hytale.server.core.Message.raw(saved.isTrailContinuous()
                ? "[PogoJump] Continuous trail on: your trail keeps going while you stand still."
                : "[PogoJump] Continuous trail off: your trail stops while you stand still."));
        } else if ("customize".equals(tab) && data.trail != null) {   // 0.3.75
            PogoPlayerData saved = store.getComponent(ref, PogoPlayerData.getComponentType());
            PogoTrails.Trail t = PogoTrails.get(data.trail).orElse(null);
            if (saved == null || t == null) return;
            boolean buying = !saved.ownsTrail(t);
            if (!saved.chooseTrail(t.id())) {
                playerRef.sendMessage(com.hypixel.hytale.server.core.Message.raw("[PogoJump] Not enough coins for that trail yet."));
                return;
            }
            if (buying) {
                playerRef.sendMessage(com.hypixel.hytale.server.core.Message.raw("[PogoJump] Bought the " + t.name()
                    + " trail for " + t.price() + " coins (" + saved.getCoins() + " left)."));
                PogoSounds.purchase(playerRef);   // 0.4.42
            }
            PogoTrails.set(playerRef.getUuid(), t.id());   // a ride in progress swaps it on its next tick
        } else if ("customize".equals(tab) && data.drop != null) {   // 0.4.39
            PogoPlayerData saved = store.getComponent(ref, PogoPlayerData.getComponentType());
            PogoDrops.Drop d = PogoDrops.get(data.drop).orElse(null);
            if (saved == null || d == null) return;
            boolean buying = !saved.ownsDrop(d);
            if (!saved.chooseDrop(d.id())) {
                playerRef.sendMessage(com.hypixel.hytale.server.core.Message.raw("[PogoJump] Not enough coins for that drop yet."));
                return;
            }
            if (buying) {
                playerRef.sendMessage(com.hypixel.hytale.server.core.Message.raw("[PogoJump] Bought the " + d.name()
                    + " drop for " + d.price() + " coins (" + saved.getCoins() + " left)."));
                PogoSounds.purchase(playerRef);   // 0.4.42
            }
            PogoDrops.set(playerRef.getUuid(), d.id());   // the next bounce uses it
        } else if ("customize".equals(tab) && data.addon != null) {   // 0.4.52
            PogoPlayerData saved = store.getComponent(ref, PogoPlayerData.getComponentType());
            PogoAddons.Addon a = PogoAddons.get(data.addon).orElse(null);
            if (saved == null || a == null) return;
            String text;
            if (!saved.ownsAddon(a)) {
                if (!saved.buyAddon(a.id())) {
                    playerRef.sendMessage(com.hypixel.hytale.server.core.Message.raw("[PogoJump] Not enough coins for that addon yet."));
                    return;
                }
                saved.setAddonOn(a.id(), true);
                PogoSounds.purchase(playerRef);
                text = "Bought " + a.name() + " for " + a.price() + " coins (" + saved.getCoins() + " left). It's on.";
            } else {
                boolean on = !saved.isAddonOn(a.id());
                saved.setAddonOn(a.id(), on);
                text = a.name() + (on ? " is on." : " is off.");
            }
            if (PogoAddons.RETURN_TO_SENDER.equals(a.id())) {
                if (!saved.isAddonOn(a.id())) {
                    PogoReturnToSender.release(playerRef.getUuid());
                } else {
                    // Bought or switched on while riding: the pogo you're on counts straight away.
                    Ref<EntityStore> pogo = store.getComponent(ref, rideType) == ride && ride != null ? ride.ridden() : null;
                    if (pogo != null && pogo.isValid() && pogo.getStore() == store)
                        PogoReturnToSender.onMount(pogo, ref, playerRef.getUuid(), store);
                }
            }
            playerRef.sendMessage(com.hypixel.hytale.server.core.Message.raw("[PogoJump] " + text));
        } else if ("customize".equals(tab) && data.color != null) {
            var saved = store.getComponent(ref, PogoPlayerData.getComponentType());
            if (saved == null || !saved.canCustomize()) return;
            String[] parts = data.color.split(":", -1);
            if (parts.length != 2) return;
            if ("Light".equals(parts[0])) draftWhite = PogoColors.WHITE_LIGHT.equals(parts[1]);   // 0.4.43
            if (!draftWhite || !"Light".equals(parts[0])) draftColors = draftColors.withColor(parts[0], parts[1]);
        } else if ("customize".equals(tab) && ("ApplyColors".equals(data.action) || "ResetColors".equals(data.action))) {
            boolean reset = "ResetColors".equals(data.action);
            PogoPlayerData cur = store.getComponent(ref, PogoPlayerData.getComponentType());
            if (cur == null || !cur.canCustomize() || store.getComponent(ref, rideType) != ride) return;
            if (reset && cur.getCustomColors() == null && !cur.isWhiteLight()) return;
            if (PogoRide.equipColors(ref, store, rideType, ride, reset ? null : draftColors)) {
                if (reset) { draftColors = PogoColors.DEFAULT_PREVIEW; draftWhite = false; }
                cur.setWhiteLight(draftWhite);   // 0.4.43
                PogoLight.setWhite(playerRef.getUuid(), cur.usesWhiteLight());
            } else {
                playerRef.sendMessage(com.hypixel.hytale.server.core.Message.raw("[PogoJump] Cannot apply these colors."));
            }
        } else if ("skins".equals(tab) && data.buy != null) {
            // 0.3.68: buy with coins, then put it on straight away if you're riding.
            PogoPlayerData saved = store.getComponent(ref, PogoPlayerData.getComponentType());
            var skin = PogoSkinRegistry.get(data.buy).orElse(null);
            if (saved != null && skin != null && saved.buySkin(skin.id())) {
                playerRef.sendMessage(com.hypixel.hytale.server.core.Message.raw("[PogoJump] Bought " + skin.displayName()
                    + " for " + skin.requiredScore() + " coins (" + saved.getCoins() + " left)."));
                PogoSounds.purchase(playerRef);   // 0.4.42
                previewSkinId = skin.id();
                if (store.getComponent(ref, rideType) == ride) PogoRide.equipSkin(ref, store, rideType, ride, skin.id());
            } else {
                playerRef.sendMessage(com.hypixel.hytale.server.core.Message.raw("[PogoJump] Not enough coins for that skin yet."));
            }
        } else if ("skins".equals(tab) && data.equip != null) {
            if (data.equip.equals(previewSkinId) && PogoRide.equipSkin(ref, store, rideType, ride, data.equip)) {
                previewSkinId = data.equip;
            } else {
                playerRef.sendMessage(com.hypixel.hytale.server.core.Message.raw("[PogoJump] Cannot equip this skin."));
            }
        } else if ("skins".equals(tab) && data.preview != null && PogoSkinRegistry.get(data.preview).isPresent()) {
            previewSkinId = data.preview;
        } else {
            if ("SelectedTabChanged".equals(data.action) || "StatTabChanged".equals(data.action)) {
                PogoLog.log("[PogoJump] Native tab event missing SelectedTab");
                return;
            }
            sendUpdate(new UICommandBuilder(), new UIEventBuilder(), false);
            return;
        }
        UICommandBuilder cmd = new UICommandBuilder();
        UIEventBuilder events = new UIEventBuilder();
        // 0.4.41: same tab (Skins / Customize): update in place so the scroll position stays put.
        // A new tab, or the leaderboard (its rows change), is built fresh.
        if (tab.equals(tabBefore) && !"leaderboard".equals(tab)) {
            refreshing = true;
            try { build(ref, cmd, new UIEventBuilder(), store); }
            finally { refreshing = false; }
            sendUpdate(cmd, events, false);
            return;
        }
        build(ref, cmd, events, store);
        sendUpdate(cmd, events, true);
    }
}
