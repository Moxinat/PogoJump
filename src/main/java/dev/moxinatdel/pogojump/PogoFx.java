package dev.moxinatdel.pogojump;

import com.hypixel.hytale.component.ComponentAccessor;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.spatial.SpatialResource;
import com.hypixel.hytale.protocol.Color;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.modules.entity.EntityModule;
import com.hypixel.hytale.server.core.universe.world.ParticleUtil;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.accessor.SectionReader;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.joml.Vector3d;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/** 0.3.42: one-shot world particles - the dirt puff on a bounce or wall kick, and the
 *  stomp-mode ground crack. The puff takes the colour of the block it hits. */
final class PogoFx {
    static final String PUFF = "PogoJump_Puff";
    static final String CRACK = "PogoJump_StompCrack";
    static final String WIPEOUT = "PogoJump_Wipeout";
    /** Used when a block has no particle colour of its own. */
    private static final Color DIRT = new Color((byte) 0x8a, (byte) 0x6e, (byte) 0x4e);
    private static boolean warned;

    /** 0.3.45: dark grey for the metal shards when a placed pogo is hit or broken. */
    static final Color DARK_METAL = new Color((byte) 0x3c, (byte) 0x3c, (byte) 0x40);

    private PogoFx() { }

    /** 0.3.45: the iron pipe's metal shards, tinted dark grey. */
    static void metalShards(String system, Vector3d at, float scale, ComponentAccessor<EntityStore> access) {
        if (at != null) spawn(system, at, 0f, scale, DARK_METAL, access);
    }

    /** 0.3.72: a perfect bounce: a burst of gold stars in mixed sizes around the pogo. */
    static void perfectStars(Vector3d feet, ComponentAccessor<EntityStore> access) {
        if (feet != null) spawn("PogoJump_PerfectStars", new Vector3d(feet.x, feet.y + 0.2, feet.z), 0f, 1f, null, access);
    }

    /** A bounce off the ground at these feet. */
    static void groundPuff(World world, Vector3d feet, ComponentAccessor<EntityStore> access) {
        if (feet == null) return;
        int bx = (int) Math.floor(feet.x), by = (int) Math.floor(feet.y - 0.05), bz = (int) Math.floor(feet.z);
        BlockType ground = block(world, bx, by, bz);
        if (ground == null) return;                       // bounced off something that isn't a block
        Vector3d at = new Vector3d(feet.x, by + 1.02, feet.z);
        spawn(PUFF, at, 0f, 1f, tint(ground), access);
    }

    /** A kick off a wall. kickX/kickZ is the push direction (away from the wall). */
    static void wallPuff(World world, Vector3d body, double kickX, double kickZ, ComponentAccessor<EntityStore> access) {
        if (body == null) return;
        double len = Math.hypot(kickX, kickZ);
        if (len < 1e-4) return;
        double dx = -kickX / len, dz = -kickZ / len;      // toward the wall
        Color color = DIRT;
        for (double reach = 0.4; reach <= 1.2; reach += 0.2) {
            BlockType wall = block(world, (int) Math.floor(body.x + dx * reach),
                (int) Math.floor(body.y + 0.6), (int) Math.floor(body.z + dz * reach));
            if (wall != null) { color = tint(wall); break; }
        }
        Vector3d at = new Vector3d(body.x + dx * 0.35, body.y + 0.4, body.z + dz * 0.35);
        spawn(PUFF, at, 0f, 0.8f, color, access);
    }

    /** Stomp mode slammed into the ground from this height: a crack that fades out. */
    static void stompCrack(World world, Vector3d feet, double height, ComponentAccessor<EntityStore> access) {
        if (feet == null) return;
        int bx = (int) Math.floor(feet.x), by = (int) Math.floor(feet.y - 0.05), bz = (int) Math.floor(feet.z);
        if (block(world, bx, by, bz) == null) return;
        Vector3d at = new Vector3d(feet.x, by + 1.02, feet.z);
        // 0.3.45: another 30% smaller than 0.3.44 (~1.8-2 blocks across).
        float scale = (float) (0.7 * Math.max(0.85, Math.min(1.3, 0.8 + height * 0.08)));
        float yaw = (float) (ThreadLocalRandom.current().nextDouble() * Math.PI * 2);
        spawn(CRACK, at, yaw, scale, null, access);
        spawn(PUFF, at, 0f, 1.3f, DIRT_OR(world, bx, by, bz), access);
    }

    /** 0.3.44: a wipeout throws up a big dust cloud from the ground under the rider. */
    static void wipeoutCloud(World world, Vector3d pos, ComponentAccessor<EntityStore> access) {
        if (pos == null) return;
        int bx = (int) Math.floor(pos.x), bz = (int) Math.floor(pos.z);
        for (int dy = 0; dy <= 3; dy++) {
            int by = (int) Math.floor(pos.y - 0.05) - dy;
            BlockType ground = block(world, bx, by, bz);
            if (ground == null) continue;
            spawn(WIPEOUT, new Vector3d(pos.x, by + 1.02, pos.z), 0f, 1f, tint(ground), access);
            return;
        }
        spawn(WIPEOUT, new Vector3d(pos), 0f, 1f, DIRT, access);
    }

    private static Color DIRT_OR(World world, int x, int y, int z) {
        BlockType b = block(world, x, y, z);
        return b == null ? DIRT : tint(b);
    }

    /** 0.3.45: is there a solid block at this point (for the headlight)? */
    static boolean solidAt(World world, double x, double y, double z) {
        return block(world, (int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z)) != null;
    }

    /** The solid block at this spot, or null for air / not loaded. */
    private static BlockType block(World world, int x, int y, int z) {
        if (world == null) return null;
        try {
            SectionReader blocks = new SectionReader(world.getChunkStore());
            if (!blocks.hasStorageInMemory(x, y, z)) return null;
            int id = blocks.getBlock(x, y, z);
            if (id == BlockType.EMPTY_ID || !SpawnPogoInteraction.isSolid(id)) return null;
            return BlockType.getAssetMap().getAsset(id);
        } catch (RuntimeException ex) {
            return null;
        }
    }

    /** The block's particle colour, lifted a little so the dust reads as dust. */
    private static Color tint(BlockType block) {
        Color c = block.getParticleColor();
        if (c == null) c = block.getTextureComputedColor();
        if (c == null) return DIRT;
        return new Color(lift(c.red), lift(c.green), lift(c.blue));
    }

    private static byte lift(byte v) {
        int i = v & 0xff;
        return (byte) Math.min(255, i + (255 - i) / 5);
    }

    private static void spawn(String system, Vector3d at, float yaw, float scale, Color color,
                              ComponentAccessor<EntityStore> access) {
        try {
            if (color == null) {
                ParticleUtil.spawnParticleEffect(system, at, yaw, 0f, 0f, scale, 0f, access);
                return;
            }
            var players = access.getResource(EntityModule.get().getPlayerSpatialResourceType());
            List<Ref<EntityStore>> refs = SpatialResource.<EntityStore>getThreadLocalReferenceList();
            players.getSpatialStructure().collect(at, ParticleUtil.DEFAULT_PARTICLE_DISTANCE, refs);
            ParticleUtil.spawnParticleEffect(system, at, yaw, 0f, 0f, scale, color, refs, access);
        } catch (RuntimeException ex) {
            if (!warned) { warned = true; System.out.println("[PogoJump] particles " + system + " failed: " + ex); }
        }
    }
}
