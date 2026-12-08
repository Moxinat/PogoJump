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

    /** 0.4.41: each rider's four sound slots (bounce, boost, extra, sprint) as sound ids from
     *  PogoSoundShop, set on mount and when changed on the Customize tab. Missing = the skin's defaults. */
    private static final Map<UUID, String[]> SLOTS = new ConcurrentHashMap<>();
    /** 0.4.41: when each rider last heard a rate-limited sound (the ho-ho-ho), per sound id. */
    private static final Map<String, Long> LAST_LIMITED = new ConcurrentHashMap<>();

    static void setSlots(UUID player, String[] ids) {
        if (player == null) return;
        if (ids == null || ids.length != PogoSoundShop.SLOTS) SLOTS.remove(player);
        else SLOTS.put(player, ids.clone());
    }

    static String[] slots(UUID player) {
        String[] s = player == null ? null : SLOTS.get(player);
        return s != null ? s : PogoSoundShop.defaults(theme(player));
    }

    /** Every pogo launch off the ground. 0.4.41: plays the rider's four slots: Bounce and Extra
     *  every time, Sprint on top in sprint mode, Boost on a boost. The same sound in two slots
     *  plays once. (Before 0.4.41 this was the boing + the skin theme's add-ons.) */
    static void bounce(UUID rider, com.hypixel.hytale.component.Ref<EntityStore> riderRef, boolean boost,
                       boolean sprint, ComponentAccessor<EntityStore> access) {
        String[] s = slots(rider);
        java.util.Set<String> played = new java.util.HashSet<>(4);
        play(rider, s[PogoSoundShop.Slot.BOUNCE.ordinal()], boost, played, riderRef, access);
        play(rider, s[PogoSoundShop.Slot.EXTRA.ordinal()], boost, played, riderRef, access);
        if (sprint) play(rider, s[PogoSoundShop.Slot.SPRINT.ordinal()], boost, played, riderRef, access);
        if (boost) play(rider, s[PogoSoundShop.Slot.BOOST.ordinal()], boost, played, riderRef, access);
    }

    /** 0.4.41: just the Bounce slot (the plain jump off a mob or a rebound). */
    static void bounceOnly(UUID rider, com.hypixel.hytale.component.Ref<EntityStore> riderRef, ComponentAccessor<EntityStore> access) {
        play(rider, slots(rider)[PogoSoundShop.Slot.BOUNCE.ordinal()], false, new java.util.HashSet<>(1), riderRef, access);
    }

    private static void play(UUID rider, String soundId, boolean boost, java.util.Set<String> played,
                             com.hypixel.hytale.component.Ref<EntityStore> riderRef, ComponentAccessor<EntityStore> access) {
        if (soundId == null || !played.add(soundId)) return;
        PogoSoundShop.Sound sound = PogoSoundShop.get(soundId).orElse(null);
        if (sound == null) return;
        if (sound.boostOnlyEveryMs() > 0) {   // the ho-ho-ho: boosts only, once a minute, whatever slot it's in
            if (!boost) return;
            long now = System.currentTimeMillis();
            String key = rider + ":" + soundId;
            Long last = LAST_LIMITED.get(key);
            if (last != null && now - last < sound.boostOnlyEveryMs()) return;
            LAST_LIMITED.put(key, now);
        }
        for (String event : sound.events()) on(event, riderRef, access);
        if (sound.randomEvent() != null) {   // 0.4.42: now and then, with a cooldown
            long now = System.currentTimeMillis();
            String key = rider + ":random:" + soundId;
            Long last = LAST_LIMITED.get(key);
            if ((last == null || now - last >= sound.randomEveryMs())
                && java.util.concurrent.ThreadLocalRandom.current().nextDouble() < PogoSoundShop.RANDOM_CHANCE) {
                LAST_LIMITED.put(key, now);
                on(sound.randomEvent(), riderRef, access);
            }
        }
    }

    /** 0.4.42: touching down. 0.4.46: plays the rider's Landing slot (the tree's hit). */
    static void land(UUID rider, com.hypixel.hytale.component.Ref<EntityStore> riderRef, ComponentAccessor<EntityStore> access) {
        String id = slots(rider)[PogoSoundShop.Slot.LAND.ordinal()];
        play(rider, id, false, new java.util.HashSet<>(1), riderRef, access);
        if (rider != null && PogoSoundShop.get(id).isPresent()) LAST_LAND.put(rider, System.nanoTime());
    }

    /** 0.4.48: when each rider's landing sound last started. */
    private static final Map<UUID, Long> LAST_LAND = new ConcurrentHashMap<>();
    /** 0.4.48: a drop's clink follows the landing sound's thump (the Tree Hit's impact is ~0.15 s). */
    private static final long AFTER_LAND_NANOS = 150_000_000L;

    /** 0.4.48: when a drop's sound should play: straight after this rider's landing sound if one just
     *  played, otherwise now. */
    static long dropSoundAt(UUID rider) {
        long now = System.nanoTime();
        Long land = rider == null ? null : LAST_LAND.get(rider);
        if (land == null || now - land > 1_000_000_000L) return now;
        return Math.max(now, land + AFTER_LAND_NANOS);
    }

    /** 0.4.42: buying anything in the menu (DEL's purchase sound at 50%), only that player hears it. */
    static void purchase(PlayerRef player) {
        toPlayer("SFX_PogoJump_Purchase", player);
    }

    /** 0.4.41: the Customize tab's Play button: the sound, only for this player. A new Play cuts the
     *  last one off (the sound plays on a carrier entity, and removing the carrier ends it). */
    static void preview(String soundId, PlayerRef player, com.hypixel.hytale.component.Ref<EntityStore> rider,
                        ComponentAccessor<EntityStore> access) {
        PogoSoundShop.Sound sound = PogoSoundShop.get(soundId).orElse(null);
        if (sound == null || player == null) return;
        int[] idx = java.util.Arrays.stream(sound.events())
            .mapToInt(PogoSounds::index)
            .filter(i -> i != SoundEvent.EMPTY_ID).toArray();
        if (idx.length == 0) return;
        try {
            if (PogoSoundCarrier.preview(player.getUuid(), player, idx, 5_000_000_000L, rider, access)) return;
        } catch (RuntimeException ex) {
            PogoLog.log("[PogoJump] preview on a carrier failed: " + ex);
        }
        for (int i : idx) SoundUtil.playSoundEvent2dToPlayer(player, i, SoundCategory.SFX);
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
