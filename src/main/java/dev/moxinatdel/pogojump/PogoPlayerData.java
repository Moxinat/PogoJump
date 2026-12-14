package dev.moxinatdel.pogojump;

import com.hypixel.hytale.codec.Codec;
import com.hypixel.hytale.codec.KeyedCodec;
import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.component.AddReason;
import com.hypixel.hytale.component.Component;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.component.Holder;
import com.hypixel.hytale.component.RemoveReason;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.HolderSystem;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import javax.annotation.Nonnull;

/** Persistent personal best. Live jump-series state belongs in a separate runtime component. */
public final class PogoPlayerData implements Component<EntityStore> {
    public static final BuilderCodec<PogoPlayerData> CODEC = BuilderCodec.builder(
        PogoPlayerData.class, PogoPlayerData::new)
        .append(new KeyedCodec<>("HighScore", Codec.INTEGER),
            (data, score) -> data.highScore = Math.max(0, score),
            data -> data.highScore)
        .add()
        .append(new KeyedCodec<>("EquippedSkin", Codec.STRING),
            (data, id) -> data.equippedSkinId = id,
            data -> data.equippedSkinId)
        .add()
        .append(new KeyedCodec<>("CustomColors", Codec.STRING),
            (data, key) -> data.customColors = PogoColors.parse(key) == null ? "" : key,
            data -> data.customColors)
        .add()
        .append(new KeyedCodec<>("FlipStyle", Codec.INTEGER),
            (data, v) -> data.flipStyle = v == null ? -1 : v,
            data -> data.flipStyle)
        .add()
        .append(new KeyedCodec<>("RideCamera", Codec.INTEGER),   // 0.4.5: 0 Auto, 1 3rd Person
            (data, v) -> data.camMode = v == null || v != PogoCam.THIRD ? PogoCam.AUTO : PogoCam.THIRD,
            data -> data.camMode)
        .add()
        .append(new KeyedCodec<>("ShowCrown", Codec.BOOLEAN),
            (data, v) -> data.showCrown = v == null || v,
            data -> data.showCrown)
        .add()
        .append(new KeyedCodec<>("UnlockAll", Codec.BOOLEAN),
            (data, v) -> data.unlockAll = v != null && v,
            data -> data.unlockAll)
        .add()
        .append(new KeyedCodec<>("BestHeight", Codec.INTEGER),
            (data, v) -> data.bestHeight = v == null ? 0 : Math.max(0, v),
            data -> data.bestHeight)
        .add()
        .append(new KeyedCodec<>("Trail", Codec.STRING),
            (data, v) -> data.trail = v == null || PogoTrails.get(v).isEmpty() ? PogoTrails.DEFAULT : v,   // 0.3.76: old "skin" -> none
            data -> data.trail)
        .add()
        .append(new KeyedCodec<>("OwnedTrails", Codec.STRING),
            (data, v) -> data.ownedTrails = v == null ? "" : v,
            data -> data.ownedTrails)
        .add()
        .append(new KeyedCodec<>("Drop", Codec.STRING),   // 0.4.39
            (data, v) -> data.drop = v == null || PogoDrops.get(v).isEmpty() ? "" : v,
            data -> data.drop)
        .add()
        .append(new KeyedCodec<>("OwnedDrops", Codec.STRING),   // 0.4.39
            (data, v) -> data.ownedDrops = v == null ? "" : v,
            data -> data.ownedDrops)
        .add()
        .append(new KeyedCodec<>("TrailContinuous", Codec.BOOLEAN),   // 0.4.40
            (data, v) -> data.trailContinuous = v != null && v,
            data -> data.trailContinuous)
        .add()
        .append(new KeyedCodec<>("SoundSlots", Codec.STRING),   // 0.4.41: "bounce,boost,extra,sprint" ("" = skin's)
            (data, v) -> data.soundSlots = v == null ? "" : v,
            data -> data.soundSlots)
        .add()
        .append(new KeyedCodec<>("OwnedSounds", Codec.STRING),   // 0.4.41
            (data, v) -> data.ownedSounds = v == null ? "" : v,
            data -> data.ownedSounds)
        .add()
        .append(new KeyedCodec<>("Preset1", Codec.STRING), (data, v) -> data.presets[0] = v == null ? "" : v, data -> data.presets[0]).add()
        .append(new KeyedCodec<>("Preset2", Codec.STRING), (data, v) -> data.presets[1] = v == null ? "" : v, data -> data.presets[1]).add()
        .append(new KeyedCodec<>("Preset3", Codec.STRING), (data, v) -> data.presets[2] = v == null ? "" : v, data -> data.presets[2]).add()
        .append(new KeyedCodec<>("Preset4", Codec.STRING), (data, v) -> data.presets[3] = v == null ? "" : v, data -> data.presets[3]).add()
        .append(new KeyedCodec<>("Preset5", Codec.STRING), (data, v) -> data.presets[4] = v == null ? "" : v, data -> data.presets[4]).add()
        .append(new KeyedCodec<>("WhiteLight", Codec.BOOLEAN),   // 0.4.43
            (data, v) -> data.whiteLight = v != null && v,
            data -> data.whiteLight)
        .add()
        .append(new KeyedCodec<>("OwnedSkins", Codec.STRING),
            (data, v) -> data.ownedSkins = v == null ? "" : v,
            data -> data.ownedSkins)
        .add()
        .append(new KeyedCodec<>("OwnedAddons", Codec.STRING),   // 0.4.52
            (data, v) -> data.ownedAddons = v == null ? "" : v,
            data -> data.ownedAddons)
        .add()
        .append(new KeyedCodec<>("AddonsOn", Codec.STRING),   // 0.4.52
            (data, v) -> data.addonsOn = v == null ? "" : v,
            data -> data.addonsOn)
        .add()
        .append(new KeyedCodec<>("Coins", Codec.INTEGER),
            (data, v) -> data.coins = v == null ? 0 : Math.max(0, v),
            data -> data.coins)
        .add()
        .build();

    private static ComponentType<EntityStore, PogoPlayerData> componentType;

    static void setComponentType(ComponentType<EntityStore, PogoPlayerData> type) {
        componentType = type;
    }

    public static ComponentType<EntityStore, PogoPlayerData> getComponentType() {
        return componentType;
    }

    private int highScore;
    private String equippedSkinId = PogoSkinRegistry.DEFAULT_SKIN_ID;
    private String customColors = "";
    private boolean unlockAll;   // 0.3.47 (DEL build): set by the test skin commands / /pogounlockall

    private int flipStyle = -1;   // 0.3.47: saved flip style (-1 = default)
    private int coins;            // 0.3.54: coins earned on the pogo
    private int bestHeight;       // 0.3.57: highest bounce (blocks above the ground), for height coins
    private String ownedSkins = "";   // 0.3.68: skins bought with coins (comma separated ids)
    private String trail = PogoTrails.DEFAULT;   // 0.3.75: chosen trail
    private String ownedTrails = "";          // 0.3.75: trails bought with coins

    String getTrail() { return trail; }

    /** 0.4.39: chosen drop; "" = never picked (saves from before drops), which means the equipped
     *  skin's own drop, so a Santa rider keeps dropping presents after the update. */
    private String drop = "";
    private String ownedDrops = "";   // 0.4.39: drops bought with coins

    String getDrop() {
        if (!drop.isEmpty()) return drop;
        String own = PogoDrops.forTheme(getEquippedSkin().theme());
        return own == null ? PogoDrops.DEFAULT : own;
    }

    // ---- 0.4.41: sounds -------------------------------------------------------------------------
    private String soundSlots = "";    // "bounce,boost,extra,sprint" sound ids ("off" = Disabled); "" = the skin's
    private String ownedSounds = "";   // sounds bought with coins

    /** The five slots (bounce, boost, extra, sprint, land). Never picked: the equipped skin's sounds. */
    String[] getSoundSlots() {
        if (!soundSlots.isEmpty()) {
            String[] parts = soundSlots.split(",", -1);
            if (parts.length == PogoSoundShop.SLOTS) {
                for (int i = 0; i < parts.length; i++)
                    if (!PogoSoundShop.OFF.equals(parts[i]) && PogoSoundShop.get(parts[i]).isEmpty()) parts[i] = PogoSoundShop.OFF;
                return parts;
            }
        }
        return PogoSoundShop.defaults(getEquippedSkin().theme());
    }

    /** Put an owned sound (or "off") in a slot. False if it isn't yours. */
    boolean setSoundSlot(PogoSoundShop.Slot slot, String id) {
        if (!PogoSoundShop.OFF.equals(id) && !ownsSound(PogoSoundShop.get(id).orElse(null))) return false;
        String[] now = getSoundSlots();
        now[slot.ordinal()] = id;
        soundSlots = String.join(",", now);
        return true;
    }

    void setSoundSlots(String[] ids) {
        soundSlots = ids == null || ids.length != PogoSoundShop.SLOTS ? "" : String.join(",", ids);
    }

    /** A sound is yours if it's free, you bought it, or it comes with a skin or trail you own. */
    boolean ownsSound(PogoSoundShop.Sound snd) {
        if (snd == null) return false;
        if (unlockAll || snd.price() <= 0) return true;
        for (String id : ownedSounds.split(",")) if (id.equals(snd.id())) return true;
        for (PogoSkinRegistry.Skin skin : PogoSkinRegistry.getAll())
            if (skin.theme() != PogoSounds.Theme.CLASSIC && PogoSoundShop.comesWith(skin.theme(), snd.id()) && owns(skin)) return true;
        for (var e : PogoSoundShop.TRAIL_SOUNDS.entrySet())
            if (e.getValue().equals(snd.id()) && ownsTrail(PogoTrails.get(e.getKey()).orElse(null))) return true;
        return false;
    }

    /** Buy a sound. False if unknown or too expensive; true if already yours. */
    boolean buySound(String id) {
        PogoSoundShop.Sound snd = PogoSoundShop.get(id).orElse(null);
        if (snd == null) return false;
        if (ownsSound(snd)) return true;
        if (coins < snd.price()) return false;
        coins -= snd.price();
        ownedSounds = ownedSounds.isEmpty() ? id : ownedSounds + "," + id;
        return true;
    }

    // ---- 0.4.41: presets (5 saved setups) ---------------------------------------------------------
    static final int PRESET_SLOTS = 5;
    private final String[] presets = { "", "", "", "", "" };

    String getPreset(int i) { return i < 0 || i >= PRESET_SLOTS ? "" : presets[i]; }
    void setPreset(int i, String v) { if (i >= 0 && i < PRESET_SLOTS) presets[i] = v == null ? "" : v; }

    private String ownedAddons = "";   // 0.4.52: addons bought with coins
    private String addonsOn = "";      // 0.4.52: addons switched on

    private static boolean listHas(String csv, String id) {
        for (String s : csv.split(",")) if (s.equals(id)) return true;
        return false;
    }

    boolean ownsAddon(PogoAddons.Addon a) {
        return a != null && (unlockAll || a.price() <= 0 || listHas(ownedAddons, a.id()));
    }

    /** On only while you own it (so /pogounlockall off or a reset switches it off too). */
    boolean isAddonOn(String id) {
        return listHas(addonsOn, id) && ownsAddon(PogoAddons.get(id).orElse(null));
    }

    /** Buy (if needed and affordable). False if unknown or too expensive. */
    boolean buyAddon(String id) {
        PogoAddons.Addon a = PogoAddons.get(id).orElse(null);
        if (a == null) return false;
        if (ownsAddon(a)) return true;
        if (coins < a.price()) return false;
        coins -= a.price();
        ownedAddons = ownedAddons.isEmpty() ? id : ownedAddons + "," + id;
        return true;
    }

    void setAddonOn(String id, boolean on) {
        StringBuilder out = new StringBuilder();
        for (String s : addonsOn.split(",")) {
            if (s.isEmpty() || s.equals(id)) continue;
            if (out.length() > 0) out.append(',');
            out.append(s);
        }
        if (on) { if (out.length() > 0) out.append(','); out.append(id); }
        addonsOn = out.toString();
    }

    /** A drop is yours if it's free, you bought it, or it comes with a skin you own. */
    boolean ownsDrop(PogoDrops.Drop d) {
        if (d == null) return false;
        if (unlockAll || d.price() <= 0) return true;
        for (String id : ownedDrops.split(",")) if (id.equals(d.id())) return true;
        for (PogoSkinRegistry.Skin skin : PogoSkinRegistry.getAll())
            if (d.id().equals(PogoDrops.forTheme(skin.theme())) && owns(skin)) return true;
        return false;
    }

    /** Buy (if needed and affordable) and equip a drop. False if unknown or too expensive. */
    boolean chooseDrop(String id) {
        PogoDrops.Drop d = PogoDrops.get(id).orElse(null);
        if (d == null) return false;
        if (!ownsDrop(d)) {
            if (coins < d.price()) return false;
            coins -= d.price();
            ownedDrops = ownedDrops.isEmpty() ? id : ownedDrops + "," + id;
        }
        drop = id;
        return true;
    }

    private boolean showCrown = true;   // 0.3.82: wear the record crown (Customize tab toggle)
    private int camMode = PogoCam.AUTO;   // 0.4.5: riding camera (Auto = first person still, third bouncing)
    int getCamMode() { return camMode; }
    void setCamMode(int v) { camMode = v == PogoCam.THIRD ? PogoCam.THIRD : PogoCam.AUTO; }
    boolean isCrownShown() { return showCrown; }
    /** 0.4.40: keep the trail going while standing still (Customize tab toggle, off by default). */
    private boolean trailContinuous;
    boolean isTrailContinuous() { return trailContinuous; }
    void setTrailContinuous(boolean v) { trailContinuous = v; }
    void setCrownShown(boolean v) { showCrown = v; }

    boolean ownsTrail(PogoTrails.Trail t) {
        if (t == null) return false;
        if (unlockAll || t.price() <= 0) return true;
        for (String id : ownedTrails.split(",")) if (id.equals(t.id())) return true;
        return false;
    }

    /** Buy (if needed and affordable) and equip a trail. False if unknown or too expensive. */
    boolean chooseTrail(String id) {
        PogoTrails.Trail t = PogoTrails.get(id).orElse(null);
        if (t == null) return false;
        if (!ownsTrail(t)) {
            if (coins < t.price()) return false;
            coins -= t.price();
            ownedTrails = ownedTrails.isEmpty() ? id : ownedTrails + "," + id;
        }
        trail = id;
        return true;
    }

    /** 0.3.68: a skin is yours if it's free, you bought it, or test unlock-all is on. */
    boolean owns(PogoSkinRegistry.Skin skin) {
        if (skin == null) return false;
        if (unlockAll || skin.requiredScore() <= 0) return true;
        for (String id : ownedSkins.split(",")) if (id.equals(skin.id())) return true;
        return false;
    }

    /** 0.3.68: buy a skin with coins. False if it's unknown or you can't afford it. */
    boolean buySkin(String id) {
        PogoSkinRegistry.Skin skin = PogoSkinRegistry.get(id).orElse(null);
        if (skin == null) return false;
        if (owns(skin)) return true;
        if (coins < skin.requiredScore()) return false;
        coins -= skin.requiredScore();
        ownedSkins = ownedSkins.isEmpty() ? id : ownedSkins + "," + id;
        return true;
    }
    int getBestHeight() { return bestHeight; }
    void setBestHeight(int h) { bestHeight = Math.max(bestHeight, h); }
    int getCoins() { return coins; }
    /** 0.3.64: /pogo player reset (flip style is a setting, not progress, so it stays). */
    void resetProgress() {
        highScore = 0;
        bestHeight = 0;
        coins = 0;
        unlockAll = false;
        ownedSkins = "";
        ownedTrails = "";
        trail = PogoTrails.DEFAULT;
        ownedDrops = "";      // 0.4.39
        drop = "";
        ownedAddons = "";     // 0.4.52
        addonsOn = "";
        ownedSounds = "";     // 0.4.41
        soundSlots = "";
        java.util.Arrays.fill(presets, "");
        equippedSkinId = PogoSkinRegistry.DEFAULT_SKIN_ID;
        customColors = "";
    }
    void addCoins(int amount) { coins = (int) Math.max(0, Math.min(Integer.MAX_VALUE, (long) coins + amount)); }
    int getFlipStyle() { return flipStyle; }
    void setFlipStyle(int style) { flipStyle = style; }
    boolean isUnlockAll() { return unlockAll; }
    void setUnlockAll(boolean value) { unlockAll = value; }
    /** The score used for unlock checks (everything when unlockAll is on). */
    int unlockScore() { return unlockAll ? Integer.MAX_VALUE : highScore; }

    PogoColors getCustomColors() {
        return PogoColors.parse(customColors);
    }

    void setCustomColors(PogoColors colors) {
        customColors = colors == null || colors.equals(PogoColors.DEFAULT_PREVIEW) ? "" : colors.key();
    }

    /** 0.4.43: the pogo gives off white light (custom colours only; the texture's lamp is unchanged). */
    private boolean whiteLight;
    boolean isWhiteLight() { return whiteLight; }
    void setWhiteLight(boolean v) { whiteLight = v; }
    /** White light actually in use: only on the Default (customizable) pogo. */
    boolean usesWhiteLight() { return whiteLight && canCustomize(); }

    boolean canCustomize() {
        return PogoSkinRegistry.DEFAULT_SKIN_ID.equals(getEquippedSkin().id());
    }

    PogoSkinRegistry.Skin appearanceFor(PogoSkinRegistry.Skin skin) {
        PogoColors colors = getCustomColors();
        return PogoSkinRegistry.DEFAULT_SKIN_ID.equals(skin.id()) && colors != null
            ? colors.appearance() : skin;
    }

    PogoSkinRegistry.Skin getAppearance() {
        return appearanceFor(getEquippedSkin());
    }

    static PogoSkinRegistry.Skin appearanceOrDefault(PogoPlayerData data) {
        return data == null ? PogoSkinRegistry.getDefault() : data.getAppearance();
    }

    public PogoSkinRegistry.Skin getEquippedSkin() {
        return PogoSkinRegistry.get(equippedSkinId).filter(this::owns).orElseGet(PogoSkinRegistry::getDefault);
    }

    static PogoSkinRegistry.Skin equippedOrDefault(PogoPlayerData data) {
        return data == null ? PogoSkinRegistry.getDefault() : data.getEquippedSkin();
    }

    boolean equipSkin(String id) {
        var skin = PogoSkinRegistry.get(id).orElse(null);
        if (!owns(skin)) return false;
        equippedSkinId = id;
        // 0.3.78: festive skins bring their own trail (free with the skin); you can still change it after.
        String own = PogoTrails.forTheme(skin.theme());
        if (own != null) {
            boolean have = false;
            for (String t : ownedTrails.split(",")) if (t.equals(own)) have = true;
            if (!have) ownedTrails = ownedTrails.isEmpty() ? own : ownedTrails + "," + own;
            trail = own;
        }
        String ownDrop = PogoDrops.forTheme(skin.theme());   // 0.4.39: and its drop (free with the skin)
        if (ownDrop != null) drop = ownDrop;
        if (skin.theme() != PogoSounds.Theme.CLASSIC)            // 0.4.41: and its sounds
            soundSlots = String.join(",", PogoSoundShop.defaults(skin.theme()));
        return true;
    }

    public int getHighScore() {
        return highScore;
    }

    /** Record a completed series if it beats this player's personal best. World thread only. */
    public boolean recordScore(int score) {
        if (score <= highScore) return false;
        highScore = score;
        return true;
    }

    @Nonnull
    @Override public PogoPlayerData clone() {
        PogoPlayerData copy = new PogoPlayerData();
        copy.highScore = highScore;
        copy.equippedSkinId = equippedSkinId;
        copy.customColors = customColors;
        copy.unlockAll = unlockAll;
        copy.flipStyle = flipStyle;
        copy.coins = coins;
        copy.bestHeight = bestHeight;
        copy.ownedSkins = ownedSkins;
        copy.trail = trail;
        copy.showCrown = showCrown;
        copy.camMode = camMode;
        copy.ownedTrails = ownedTrails;
        copy.drop = drop;
        copy.trailContinuous = trailContinuous;
        copy.whiteLight = whiteLight;
        copy.soundSlots = soundSlots;
        copy.ownedSounds = ownedSounds;
        System.arraycopy(presets, 0, copy.presets, 0, PRESET_SLOTS);
        copy.ownedDrops = ownedDrops;
        copy.ownedAddons = ownedAddons;   // 0.4.52
        copy.addonsOn = addonsOn;
        return copy;
    }

    /** Keep existing saved components intact when joining or changing worlds. */
    static final class EnsurePlayerData extends HolderSystem<EntityStore> {
        private final ComponentType<EntityStore, PogoPlayerData> type;
        private final Query<EntityStore> query;

        EnsurePlayerData(ComponentType<EntityStore, PogoPlayerData> type) {
            this.type = type;
            this.query = Query.and(Player.getComponentType(), Query.not(type));
        }

        @Nonnull @Override public Query<EntityStore> getQuery() { return query; }

        @Override public void onEntityAdd(@Nonnull Holder<EntityStore> holder,
            @Nonnull AddReason reason, @Nonnull Store<EntityStore> store) {
            holder.ensureComponent(type);
        }

        @Override public void onEntityRemoved(@Nonnull Holder<EntityStore> holder,
            @Nonnull RemoveReason reason, @Nonnull Store<EntityStore> store) {}
    }
}
