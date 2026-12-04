package dev.moxinat.pogojump;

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

    PogoColors getCustomColors() {
        return PogoColors.parse(customColors);
    }

    void setCustomColors(PogoColors colors) {
        customColors = colors == null || colors.equals(PogoColors.DEFAULT_PREVIEW) ? "" : colors.key();
    }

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
        return PogoSkinRegistry.resolveSelection(equippedSkinId, highScore);
    }

    static PogoSkinRegistry.Skin equippedOrDefault(PogoPlayerData data) {
        return data == null ? PogoSkinRegistry.getDefault() : data.getEquippedSkin();
    }

    boolean equipSkin(String id) {
        if (!PogoSkinRegistry.isUnlocked(id, highScore)) return false;
        equippedSkinId = id;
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
