package dev.moxinatdel.pogojump;

import com.hypixel.hytale.component.AddReason;
import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Holder;
import com.hypixel.hytale.component.NonSerialized;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.RemoveReason;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.tick.EntityTickingSystem;
import com.hypixel.hytale.math.vector.Rotation3f;
import com.hypixel.hytale.protocol.ColorLight;
import com.hypixel.hytale.server.core.asset.type.model.config.Model;
import com.hypixel.hytale.server.core.asset.type.model.config.ModelAsset;
import com.hypixel.hytale.server.core.entity.UUIDComponent;
import com.hypixel.hytale.server.core.modules.entity.component.BoundingBox;
import com.hypixel.hytale.server.core.modules.entity.component.DynamicLight;
import com.hypixel.hytale.server.core.modules.entity.component.Intangible;
import com.hypixel.hytale.server.core.modules.entity.component.ModelComponent;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.modules.entity.tracker.NetworkId;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.joml.Vector3d;

import javax.annotation.Nonnull;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 0.3.45: the pogo headlight (0.3.46: toggled with Q, Ability 1, while riding).
 *
 * Hytale lights are round point lights (a colour and a radius), there is no cone or spot light.
 * The beam is faked with a few invisible "light carriers" (the same empty model as the sound
 * carriers) strung out in front of the rider along where they're looking: a dim one close in and
 * brighter ones further out, so the ground ahead lights up in a long patch. They stop short of
 * walls so the light doesn't end up inside a block.
 *
 * 0.3.46: the colour comes from the pogo texture you're riding with. Baked textures are named
 * PogoStickTexture_<Body>_<Handles>_<Light>.png, so the last word is the lamp colour (Amber, Blue,
 * Green, Purple, Red). Textures without one (the festive skins) get amber. On/off is remembered
 * per player while the server runs. Toggle: Q (Ability 1).
 */
final class PogoLight {
    private PogoLight() { }

    static final String TOGGLE_SOUND = "SFX_PogoJump_LightClick";
    /** Distance ahead (blocks) of each carrier, and its brightness (0-15) and radius.
     *  0.4.44: Hytale light fades about one level per block, so the old close-in carrier (level 11 at
     *  2.5 blocks) and the level 15 one at 5 blocks lit the rider up almost as much as the ground.
     *  Now the beam starts further out and the close ones are dimmer, so the light lands ahead of the
     *  pogo and the rider stays fairly dark, like a real headlight. */
    private static final double[] REACH = { 4.5, 7.0, 10.0 };
    private static final int[] LEVEL = { 9, 13, 12 };
    private static final byte[] RADIUS = { 1, 2, 2 };
    /** Carriers float this high above the rider's feet (the beam hits the ground ahead). */
    private static final double HEIGHT = 1.0;
    /** How far below the beam line we look for the ground, so the light follows slopes. */
    private static final int DROP = 3;

    /** Per-player switch (default off). */
    private static final Map<UUID, Boolean> ON = new ConcurrentHashMap<>();
    /** rider -> its carriers (index = slot in REACH). */
    private static final Map<Ref<EntityStore>, Beam> BEAMS = new ConcurrentHashMap<>();
    private static volatile boolean warnedModel;

    private static final class Beam {
        final Ref<EntityStore>[] slots;
        final Vector3d[] targets;
        String lamp;
        @SuppressWarnings("unchecked")
        Beam() { slots = new Ref[REACH.length]; targets = new Vector3d[REACH.length]; }
    }

    static boolean isOn(UUID player) { return player != null && ON.getOrDefault(player, false); }

    /** E pressed while riding: flip the switch and click. */
    static void toggle(UUID player, Ref<EntityStore> rider, CommandBuffer<EntityStore> commands) {
        if (player == null) return;
        boolean on = !isOn(player);
        ON.put(player, on);
        PogoLog.log("[PogoJump] " + player + " headlight " + (on ? "on" : "off"));
        PogoSounds.on(TOGGLE_SOUND, rider, commands);
        if (!on) release(rider, commands);
    }

    /** Every ride tick: keep the beam in front of the rider, or gone if the light is off. */
    static void update(UUID player, Ref<EntityStore> rider, Vector3d feet, float lookYaw, String texture,
                       World world, CommandBuffer<EntityStore> commands) {
        if (rider == null || feet == null) return;
        if (!isOn(player)) { release(rider, commands); return; }
        Beam beam = BEAMS.computeIfAbsent(rider, r -> new Beam());
        String lamp = WHITE.contains(player) ? "White" : lampColour(texture);
        boolean recolour = !lamp.equals(beam.lamp);
        if (recolour) PogoLog.log("[PogoJump] " + player + " headlight colour " + lamp + " (" + texture + ")");
        beam.lamp = lamp;
        // Hytale yaw: 0 looks along -Z, turning toward -X as yaw grows.
        double fx = -Math.sin(lookYaw), fz = -Math.cos(lookYaw);
        double baseY = feet.y + HEIGHT;
        double clear = 0;   // how far the beam gets before a wall
        for (double d = 0.5; d <= REACH[REACH.length - 1]; d += 0.5) {
            if (PogoFx.solidAt(world, feet.x + fx * d, baseY, feet.z + fz * d)) break;
            clear = d;
        }
        for (int i = 0; i < REACH.length; i++) {
            double d = Math.min(REACH[i], Math.max(0.5, clear - 0.5));
            double x = feet.x + fx * d, z = feet.z + fz * d;
            // Sit just above the ground at that spot (within DROP blocks), else at beam height.
            double y = baseY;
            for (int k = 0; k <= DROP; k++) {
                double probe = Math.floor(baseY) - 1 - k;
                // 0.4.44: just above the ground (was chest height), so it pools on the ground
                if (PogoFx.solidAt(world, x, probe, z)) { y = probe + 1.3; break; }
            }
            beam.targets[i] = new Vector3d(x, y, z);
            Ref<EntityStore> ref = beam.slots[i];
            if (ref == null || !ref.isValid()) {
                beam.slots[i] = spawn(beam.targets[i], colour(lamp, i), commands);
            } else if (recolour) {
                DynamicLight light = commands.getComponent(ref, DynamicLight.getComponentType());
                if (light != null) light.setColorLight(colour(lamp, i));
            }
        }
    }

    /** Light off or rider got off: remove the carriers. */
    static void release(Ref<EntityStore> rider, CommandBuffer<EntityStore> commands) {
        if (rider == null) return;
        Beam beam = BEAMS.remove(rider);
        if (beam == null) return;
        for (Ref<EntityStore> ref : beam.slots) {
            if (ref == null || !ref.isValid()) continue;
            try { commands.removeEntity(ref, RemoveReason.REMOVE); } catch (RuntimeException ignored) { }
        }
    }

    /** Rider got off but we only have a plain accessor: let the tick system clean up. */
    static void forget(Ref<EntityStore> rider) {
        if (rider == null) return;
        Beam beam = BEAMS.remove(rider);
        if (beam != null) for (Ref<EntityStore> ref : beam.slots) if (ref != null) ORPHANS.put(ref, Boolean.TRUE);
    }

    private static final Map<Ref<EntityStore>, Boolean> ORPHANS = new ConcurrentHashMap<>();

    /** Lamp colours sampled from the baked textures' light face, as 0-15 per channel at full brightness. */
    private static final Map<String, int[]> LAMPS = Map.of(
        "Amber",  new int[] { 15, 13, 8 },
        "Blue",   new int[] { 8, 11, 15 },
        "Green",  new int[] { 9, 15, 9 },
        "Purple", new int[] { 11, 8, 15 },
        "Red",    new int[] { 15, 7, 7 },
        "White",  new int[] { 15, 15, 15 });   // 0.4.43: the White light option

    /** 0.4.43: riders whose pogo gives off white light (set on mount and when colours change). */
    private static final java.util.Set<UUID> WHITE = ConcurrentHashMap.newKeySet();

    static void setWhite(UUID player, boolean white) {
        if (player == null) return;
        if (white) WHITE.add(player); else WHITE.remove(player);
    }

    /** The pogo texture on the ride model (its pogo attachment), or null. */
    static String pogoTexture(com.hypixel.hytale.server.core.modules.entity.component.ModelComponent model) {
        if (model == null || model.getModel() == null || model.getModel().getAttachments() == null) return null;
        for (var a : model.getModel().getAttachments()) {
            if (a != null && PogoRide.ATTACHMENT_MODEL.equals(a.getModel())) return a.getTexture();
        }
        return null;
    }

    /** 0.4.39: the festive skins' lamp colours, sampled from the lamp face of each skin's texture
     *  (they reuse the basic lamp colours). Before this they were all amber. */
    private static final Map<String, String> FESTIVE_LAMPS = Map.of(
        "CandyCane", "Amber",
        "Elf", "Amber",
        "Santa", "Amber",
        "GingerBread", "Purple",
        "Present", "Green",
        "Snowman", "Green",
        "Reindeer", "Red",
        "Tree", "Blue");

    /** "..._Red_Grey_Blue.png" -> "Blue"; festive skins by name; anything else -> "Amber". */
    static String lampColour(String texture) {
        if (texture == null) return "Amber";
        String name = texture.substring(texture.lastIndexOf('/') + 1);
        if (name.endsWith(".png")) name = name.substring(0, name.length() - 4);
        String last = name.substring(name.lastIndexOf('_') + 1);
        String festive = FESTIVE_LAMPS.get(last);
        if (festive != null && name.startsWith("PogoStickTexture_")) return festive;
        for (String key : LAMPS.keySet()) if (key.equalsIgnoreCase(last)) return key;
        return "Amber";
    }

    /** The lamp colour as a light, slightly dimmer close in. */
    private static ColorLight colour(String lamp, int slot) {
        int[] c = LAMPS.getOrDefault(lamp, LAMPS.get("Amber"));
        int level = LEVEL[slot];
        return new ColorLight(RADIUS[slot], (byte) (c[0] * level / 15), (byte) (c[1] * level / 15), (byte) (c[2] * level / 15));
    }

    private static Ref<EntityStore> spawn(Vector3d at, ColorLight light, CommandBuffer<EntityStore> commands) {
        ModelAsset asset = ModelAsset.getAssetMap().getAsset(PogoSoundCarrier.MODEL_ID);
        if (asset == null) {
            if (!warnedModel) { warnedModel = true; PogoLog.log("[PogoJump] light carrier model not found"); }
            return null;
        }
        try {
            Model model = Model.createScaledModel(asset, 1f);
            Holder<EntityStore> holder = EntityStore.REGISTRY.newHolder();
            holder.ensureComponent(UUIDComponent.getComponentType());
            holder.addComponent(EntityStore.REGISTRY.getNonSerializedComponentType(), NonSerialized.get());
            holder.addComponent(Intangible.getComponentType(), Intangible.INSTANCE);
            holder.addComponent(TransformComponent.getComponentType(),
                new TransformComponent(new Vector3d(at), new Rotation3f(0f, 0f, 0f)));
            holder.addComponent(ModelComponent.getComponentType(), new ModelComponent(model));
            holder.addComponent(BoundingBox.getComponentType(), new BoundingBox(model.getBoundingBox().clone()));
            holder.addComponent(NetworkId.getComponentType(), new NetworkId(commands.getExternalData().takeNextNetworkId()));
            holder.addComponent(DynamicLight.getComponentType(), new DynamicLight(light));
            Ref<EntityStore> ref = commands.addEntity(holder, AddReason.SPAWN);
            return ref;
        } catch (RuntimeException ex) {
            PogoLog.log("[PogoJump] could not spawn light carrier: " + ex);
            return null;
        }
    }

    static int count() { return BEAMS.size(); }

    /** Moves each carrier to its spot in the beam every tick; removes orphans and strays. */
    public static final class Tick extends EntityTickingSystem<EntityStore> {
        @Nonnull @Override public Query<EntityStore> getQuery() {
            return Query.and(DynamicLight.getComponentType(), TransformComponent.getComponentType());
        }

        @Override public void tick(float dt, int index, @Nonnull ArchetypeChunk<EntityStore> chunk,
            @Nonnull Store<EntityStore> store, @Nonnull CommandBuffer<EntityStore> commands) {
            Ref<EntityStore> ref = chunk.getReferenceTo(index);
            if (!ORPHANS.isEmpty() && ORPHANS.remove(ref) != null) {
                try { commands.removeEntity(ref, RemoveReason.REMOVE); } catch (RuntimeException ignored) { }
                return;
            }
            if (BEAMS.isEmpty()) return;
            for (var e : BEAMS.entrySet()) {
                Beam beam = e.getValue();
                for (int i = 0; i < beam.slots.length; i++) {
                    if (!ref.equals(beam.slots[i])) continue;
                    if (!e.getKey().isValid() || e.getKey().getStore() != store) {
                        BEAMS.remove(e.getKey());
                        try { commands.removeEntity(ref, RemoveReason.REMOVE); } catch (RuntimeException ignored) { }
                        return;
                    }
                    Vector3d target = beam.targets[i];
                    TransformComponent t = chunk.getComponent(index, TransformComponent.getComponentType());
                    if (t != null && target != null) t.setPosition(new Vector3d(target));
                    return;
                }
            }
        }
    }
}
