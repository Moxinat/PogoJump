package dev.moxinatdel.pogojump;

import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 0.4.41: presets - up to 5 saved setups per player (Customize tab). A preset stores the skin (or
 * custom colours), trail, drop, the four sounds, flip style, record crown and continuous trail, as
 * "key=value;..." text in the player's save. Loading one puts everything back; anything you no
 * longer own (after a progress reset, say) is skipped.
 */
final class PogoPresets {
    private PogoPresets() { }

    static String snapshot(PogoPlayerData data, UUID player) {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("skin", data.getEquippedSkin().id());
        PogoColors colors = data.getCustomColors();
        m.put("colors", colors == null ? "" : colors.key());
        m.put("trail", data.getTrail());
        m.put("drop", data.getDrop());
        m.put("sounds", String.join(",", data.getSoundSlots()));
        m.put("flip", Integer.toString(PogoRide.flipStyle(player)));
        m.put("crown", data.isCrownShown() ? "1" : "0");
        m.put("cont", data.isTrailContinuous() ? "1" : "0");
        m.put("white", data.isWhiteLight() ? "1" : "0");   // 0.4.43
        StringBuilder sb = new StringBuilder();
        m.forEach((k, v) -> sb.append(k).append('=').append(v).append(';'));
        return sb.toString();
    }

    static Map<String, String> parse(String preset) {
        Map<String, String> m = new LinkedHashMap<>();
        if (preset == null) return m;
        for (String part : preset.split(";")) {
            int eq = part.indexOf('=');
            if (eq > 0) m.put(part.substring(0, eq), part.substring(eq + 1));
        }
        return m;
    }

    /** "Candy Cane + Fireflies" / "Blue pogo + Flames" for the preset dropdown. */
    static String label(String preset) {
        Map<String, String> m = parse(preset);
        if (m.isEmpty()) return "Empty";
        PogoColors colors = PogoColors.parse(m.getOrDefault("colors", ""));
        String look = PogoSkinRegistry.DEFAULT_SKIN_ID.equals(m.get("skin")) && colors != null
            ? colors.body() + " pogo"
            : PogoSkinRegistry.get(m.get("skin")).map(PogoSkinRegistry.Skin::displayName).orElse("Default");
        String trail = PogoTrails.get(m.getOrDefault("trail", "")).map(PogoTrails.Trail::name).orElse("None");
        return "None".equals(trail) ? look : look + " + " + trail;
    }

    /** Put a saved setup back on. Returns how many parts were skipped because they're not owned. */
    static int apply(String preset, PogoPlayerData data, UUID player, Ref<EntityStore> ref, Store<EntityStore> store,
                     ComponentType<EntityStore, PogoRide> rideType, PogoRide ride) {
        Map<String, String> m = parse(preset);
        int skipped = 0;
        // skin first: equipping a festive skin switches trail, drop and sounds to its own, which the
        // preset then overrides below
        String skin = m.getOrDefault("skin", PogoSkinRegistry.DEFAULT_SKIN_ID);
        if (!skin.equals(data.getEquippedSkin().id())) {
            if (!PogoRide.equipSkin(ref, store, rideType, ride, skin)) skipped++;
        }
        if (PogoSkinRegistry.DEFAULT_SKIN_ID.equals(data.getEquippedSkin().id()))
            PogoRide.equipColors(ref, store, rideType, ride, PogoColors.parse(m.getOrDefault("colors", "")));
        var trail = PogoTrails.get(m.getOrDefault("trail", PogoTrails.DEFAULT)).orElse(null);
        if (trail != null && data.ownsTrail(trail)) data.chooseTrail(trail.id()); else skipped++;
        var drop = PogoDrops.get(m.getOrDefault("drop", PogoDrops.DEFAULT)).orElse(null);
        if (drop != null && data.ownsDrop(drop)) data.chooseDrop(drop.id()); else skipped++;
        String[] sounds = m.getOrDefault("sounds", "").split(",", -1);
        if (sounds.length == 4 || sounds.length == PogoSoundShop.SLOTS) {   // 0.4.46: 4 = saved before the Landing slot
            for (PogoSoundShop.Slot slot : PogoSoundShop.Slot.values()) {
                String id = slot.ordinal() < sounds.length ? sounds[slot.ordinal()]
                    : (java.util.Arrays.asList(sounds).contains("tree_sounds") ? "tree_hit" : PogoSoundShop.OFF);
                if (!data.setSoundSlot(slot, id)) skipped++;
            }
        }
        try {
            int flip = Integer.parseInt(m.getOrDefault("flip", "0"));
            if (flip >= 0 && flip < PogoFlipSpin.STYLE_NAMES.length) PogoRide.setFlipStyle(ref, store, player, flip);
        } catch (NumberFormatException ignored) { }
        data.setCrownShown(!"0".equals(m.get("crown")));
        PogoCrown.setShown(player, data.isCrownShown());
        data.setWhiteLight("1".equals(m.get("white")));   // 0.4.43
        PogoLight.setWhite(player, data.usesWhiteLight());
        data.setTrailContinuous("1".equals(m.get("cont")));
        PogoRide.setTrailContinuous(player, data.isTrailContinuous());
        // what the ride uses (the model swaps on its next tick)
        PogoSounds.setTheme(player, data.getEquippedSkin().theme());
        PogoTrails.set(player, data.getTrail());
        PogoDrops.set(player, data.getDrop());
        PogoSounds.setSlots(player, data.getSoundSlots());
        return skipped;
    }
}
