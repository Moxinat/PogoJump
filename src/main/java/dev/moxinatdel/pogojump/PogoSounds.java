package dev.moxinatdel.pogojump;

import com.hypixel.hytale.assetstore.map.AssetMapWithIndexes;
import com.hypixel.hytale.component.ComponentAccessor;
import com.hypixel.hytale.protocol.SoundCategory;
import com.hypixel.hytale.server.core.asset.type.soundevent.config.SoundEvent;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.SoundUtil;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.joml.Vector3d;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 0.3.32: all PogoJump sounds. The sound events live in Server/Audio/SoundEvents/PogoJump
 * (volume, pitch spread and how many can overlap are set there), the custom .ogg files in
 * Common/Sounds/PogoJump. World sounds are 3D at a position (everyone near hears them);
 * coin and record sounds are 2D and only the player hears them.
 */
final class PogoSounds {
    private PogoSounds() {}

    static final String JUMP = "SFX_PogoJump_Jump";
    /** 0.3.41: the boost sound, chosen from the 0.3.38-0.3.40 tests. Every boost plays the normal
     *  bounce boing plus these two (springy boing 10, and johnnybacon's jump at 35%), plus a woosh. */
    static final String BOOST_SPRING = "SFX_PogoJump_BoostSpring";
    static final String BOOST_JUMP = "SFX_PogoJump_BoostJump";
    static final String BOOST_WOOSH = "SFX_PogoJump_BoostWoosh";
    static final String FESTIVE_WOOSH = "SFX_PogoJump_FestiveWoosh";
    static final String CANDY_CANE_BOUNCE = "SFX_PogoJump_CandyCane_Bounce";
    static final String CANDY_CANE_SPRINT = "SFX_PogoJump_CandyCane_Sprint";
    static final String GINGERBREAD_BOUNCE = "SFX_PogoJump_Gingerbread_Bounce";
    static final String SNOWMAN_BOUNCE = "SFX_PogoJump_Snowman_Bounce";
    static final String STOMP_PLAYER = "SFX_PogoJump_StompPlayer";
    static final String STOMP_SQUASH = "SFX_PogoJump_StompSquash";
    static final String STOMP_LAND = "SFX_PogoJump_StompLand";
    static final String WIPEOUT = "SFX_PogoJump_Wipeout";
    static final String COIN = "SFX_PogoJump_Coin";
    static final String RECORD = "SFX_PogoJump_Record";
    static final String RECORD_AGAIN = "SFX_PogoJump_RecordAgain";
    static final String ICE_WALK = "SFX_PogoJump_Ice_Walk";
    static final String ICE_CRACK = "SFX_PogoJump_Ice_Crack";
    static final String ICE_BREAK = "SFX_PogoJump_Ice_Break";
    static final String ICE_PLACE = "SFX_PogoJump_Ice_Place";
    static final String ICE_HEAVY_CRACK = "SFX_PogoJump_Ice_HeavyCrack";

    /** Pogo skin themes. The skin UI will set these; for now /pogocandycane, /pogogingerbread and
     *  /pogosnowman switch them (0.3.33). */
    enum Theme {
        /** Plain pogo: boing only, plain woosh on boosts. */
        CLASSIC(null, null, false),
        CANDY_CANE(CANDY_CANE_BOUNCE, CANDY_CANE_SPRINT, true),
        GINGERBREAD(GINGERBREAD_BOUNCE, GINGERBREAD_BOUNCE, true),
        SNOWMAN(SNOWMAN_BOUNCE, SNOWMAN_BOUNCE, true),
        /** 0.4.24: the Reindeer uses the candy cane's sounds (its own trail, though). */
        REINDEER(CANDY_CANE_BOUNCE, CANDY_CANE_SPRINT, true),
        /** 0.4.25: Santa uses the candy cane's sounds for now (own trail and presents). */
        SANTA(CANDY_CANE_BOUNCE, CANDY_CANE_SPRINT, true),
        /** 0.4.27: the Elf too (own trail; drops presents like Santa). */
        ELF(CANDY_CANE_BOUNCE, CANDY_CANE_SPRINT, true),
        /** 0.4.30: the Present too (own trail; drops holiday decorations). */
        PRESENT(CANDY_CANE_BOUNCE, CANDY_CANE_SPRINT, true),
        /** 0.4.31: the Christmas Tree too (own trail; drops baubles). */
        TREE(CANDY_CANE_BOUNCE, CANDY_CANE_SPRINT, true);

        final String bounce;
        final String sprintBounce;
        final boolean festiveWoosh;
        Theme(String bounce, String sprintBounce, boolean festiveWoosh) {
            this.bounce = bounce;
            this.sprintBounce = sprintBounce;
            this.festiveWoosh = festiveWoosh;
        }
    }

    /** 0.3.33: the plain pogo is the default; the Christmas skins are chosen (UI later, commands now). */
    static final Theme DEFAULT_THEME = Theme.CLASSIC;
    private static final Map<UUID, Theme> THEMES = new ConcurrentHashMap<>();

    static Theme theme(UUID player) {
        return player == null ? DEFAULT_THEME : THEMES.getOrDefault(player, DEFAULT_THEME);
    }

    static void setTheme(UUID player, Theme theme) {
        if (player == null) return;
        if (theme == null || theme == DEFAULT_THEME) THEMES.remove(player);
        else THEMES.put(player, theme);
    }

    private static final Map<String, Integer> INDEXES = new ConcurrentHashMap<>();
    private static final java.util.Set<String> MISSING = ConcurrentHashMap.newKeySet();

    private static int index(String id) {
        Integer cached = INDEXES.get(id);
        if (cached != null) return cached;
        int i = SoundEvent.getAssetMap().getIndex(id);
        if (i == AssetMapWithIndexes.NOT_FOUND || i == SoundEvent.EMPTY_ID) {
            if (MISSING.add(id)) PogoLog.log("[PogoJump] sound event not found: " + id);
            return SoundEvent.EMPTY_ID;
        }
        INDEXES.put(id, i);
        return i;
    }

    /** A sound at a spot in the world, heard by everyone in range. */
    static void at(String id, Vector3d pos, ComponentAccessor<EntityStore> access) {
        if (id == null || pos == null) return;
        try {
            int i = index(id);
            if (i != SoundEvent.EMPTY_ID) SoundUtil.playSoundEvent3d(i, SoundCategory.SFX, pos.x, pos.y, pos.z, access);
        } catch (RuntimeException ex) {
            PogoLog.log("[PogoJump] could not play " + id + ": " + ex);
        }
    }

    /** 0.3.35: a sound that follows an entity. 0.3.33-0.3.34 sent the "attached to entity" packet,
     *  but the client only ever played the first one per entity, so every later boing was silent.
     *  Now a player hears their own sound in 2D (always right on them, however high they bounce)
     *  and everyone else hears it in 3D where it happened, with the source left out of that send.
     *  Non-players (stomped mobs) just get the 3D sound where they are. */
    static void on(String id, com.hypixel.hytale.component.Ref<EntityStore> entity, ComponentAccessor<EntityStore> access) {
        if (id == null || entity == null || !entity.isValid()) return;
        try {
            int i = index(id);
            if (i == SoundEvent.EMPTY_ID) return;
            var t = access.getComponent(entity,
                com.hypixel.hytale.server.core.modules.entity.component.TransformComponent.getComponentType());
            PlayerRef player = access.getComponent(entity, PlayerRef.getComponentType());
            if (player != null) {
                // 0.3.36: a fresh invisible carrier following the rider plays it (heard by everyone,
                // moving with the rider). Falls back to the 0.3.35 way if none is ready yet.
                if (access instanceof com.hypixel.hytale.component.CommandBuffer<EntityStore> cb
                        && PogoSoundCarrier.play(id, i, entity, cb)) return;
                SoundUtil.playSoundEvent2dToPlayer(player, i, SoundCategory.SFX);
                if (t != null) {
                    Vector3d p = t.getPosition();
                    SoundUtil.playSoundEvent3d(entity, i, p.x, p.y, p.z, true, access);   // everyone but them
                }
            } else if (t != null) {
                Vector3d p = t.getPosition();
                SoundUtil.playSoundEvent3d(i, SoundCategory.SFX, p.x, p.y, p.z, access);
            }
        } catch (RuntimeException ex) {
            PogoLog.log("[PogoJump] could not play " + id + ": " + ex);
        }
    }

    /** A sound only this player hears (not positioned). */
    static void toPlayer(String id, PlayerRef player) {
        if (id == null || player == null) return;
        try {
            int i = index(id);
            if (i != SoundEvent.EMPTY_ID) SoundUtil.playSoundEvent2dToPlayer(player, i, SoundCategory.SFX);
        } catch (RuntimeException ex) {
            PogoLog.log("[PogoJump] could not play " + id + ": " + ex);
        }
    }

    /** Every pogo launch off the ground: the boing, the skin's bounce add-on, and on a boost the
     *  springy boing, the chosen top layer and a woosh (the festive one for the Christmas skins). */
    static void bounce(UUID rider, com.hypixel.hytale.component.Ref<EntityStore> riderRef, boolean boost,
                       boolean sprint, ComponentAccessor<EntityStore> access) {
        Theme theme = theme(rider);
        on(JUMP, riderRef, access);
        on(theme.bounce, riderRef, access);
        // 0.3.38: in sprint mode the sprint add-on plays on top of the normal one (candy cane:
        // the short jingle every bounce plus the long sleigh bells).
        if (sprint && theme.sprintBounce != null && !theme.sprintBounce.equals(theme.bounce)) {
            on(theme.sprintBounce, riderRef, access);
        }
        if (boost) {
            on(BOOST_SPRING, riderRef, access);
            on(BOOST_JUMP, riderRef, access);
            on(theme.festiveWoosh ? FESTIVE_WOOSH : BOOST_WOOSH, riderRef, access);
        }
    }

    /** Coin picked up: only that player hears it. */
    static void coin(PlayerRef player) {
        toPlayer(COIN, player);
    }

    /** 0.3.32: the full record sting plays at most once per RECORD_STING_GAP per player; another
     *  record broken inside that time plays the short twinkle instead. Only the player hears it. */
    static final long RECORD_STING_GAP_NANOS = 5L * 60L * 1_000_000_000L;
    private static final Map<UUID, Long> LAST_STING = new ConcurrentHashMap<>();

    static void recordBroken(PlayerRef player) {
        if (player == null) return;
        long now = System.nanoTime();
        Long last = LAST_STING.get(player.getUuid());
        if (last == null || now - last >= RECORD_STING_GAP_NANOS) {
            LAST_STING.put(player.getUuid(), now);
            toPlayer(RECORD, player);
        } else {
            toPlayer(RECORD_AGAIN, player);
        }
    }
}
