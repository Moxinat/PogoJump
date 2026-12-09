package dev.moxinatdel.pogojump;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.command.system.CommandContext;
import com.hypixel.hytale.server.core.command.system.arguments.system.RequiredArg;
import com.hypixel.hytale.server.core.command.system.arguments.types.ArgTypes;
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractCommandCollection;
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractPlayerCommand;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.joml.Vector3d;

import javax.annotation.Nonnull;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 0.4.20: platform areas. Map makers mark a box around a platform climb; inside it the pogo stays
 * upright (so every landing bounces straight up) and WASD moves you through the air instead of
 * tilting, so you can line up over the next platform.
 *
 *   /pogoplatforms pos1 / pos2                corners of the box where you stand (shared with /pogoice)
 *   /pogoplatforms create <name> [radius]     from pos1/pos2, the game's selection tool, or a radius around you
 *   /pogoplatforms delete <name>
 *   /pogoplatforms list
 */
final class PogoPlatforms {
    private PogoPlatforms() { }

    /** Extra blocks counted above the box, so landing on the top platform still counts. */
    static final int TOP_MARGIN = 4;
    static final int MAX_SIDE = 321;

    record Area(String name, String world, int x0, int y0, int z0, int x1, int y1, int z1) {
        boolean contains(Vector3d p) {
            return p.x >= x0 && p.x < x1 + 1 && p.z >= z0 && p.z < z1 + 1 && p.y >= y0 && p.y < y1 + 1 + TOP_MARGIN;
        }
    }

    private static final Map<String, Area> AREAS = new LinkedHashMap<>();
    static synchronized int count() { return AREAS.size(); }   // 0.4.50: start-up line
    private static volatile Area[] snapshot = new Area[0];
    private static Path file;

    /** The area this position is in, or null. Cheap: a few box checks. */
    static Area at(String world, Vector3d p) {
        if (world == null || p == null) return null;
        for (Area a : snapshot) if (a.world.equals(world) && a.contains(p)) return a;
        return null;
    }

    // ---------------------------------------------------------------- saving

    static synchronized void init(Path dataDirectory) {
        if (dataDirectory == null) return;
        file = dataDirectory.resolve("platform_areas.txt");
        AREAS.clear();
        try {
            if (Files.exists(file)) {
                for (String raw : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                    String[] p = raw.trim().split("\\s+");
                    if (p.length < 9 || !p[0].equals("area")) continue;
                    try {
                        Area a = new Area(p[1], p[2], Integer.parseInt(p[3]), Integer.parseInt(p[4]), Integer.parseInt(p[5]),
                            Integer.parseInt(p[6]), Integer.parseInt(p[7]), Integer.parseInt(p[8]));
                        AREAS.put(a.name, a);
                    } catch (NumberFormatException ignored) { }
                }
            }
        } catch (IOException e) {
            PogoLog.log("[PogoJump] couldn't read " + file + ": " + e);
        }
        snapshot = AREAS.values().toArray(new Area[0]);
        PogoLog.log("[PogoJump] platform areas loaded: " + AREAS.size());
    }

    private static synchronized void save() {
        snapshot = AREAS.values().toArray(new Area[0]);
        PogoArgs.refresh(NAMES);   // 0.4.28: the list changed: games fetch it again
        if (file == null) return;
        StringBuilder out = new StringBuilder("# PogoJump platform areas: area <name> <world> x0 y0 z0 x1 y1 z1\n");
        for (Area a : AREAS.values())
            out.append("area ").append(a.name).append(' ').append(a.world).append(' ').append(a.x0).append(' ').append(a.y0).append(' ')
                .append(a.z0).append(' ').append(a.x1).append(' ').append(a.y1).append(' ').append(a.z1).append('\n');
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, out.toString(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            PogoLog.log("[PogoJump] couldn't save " + file + ": " + e);
        }
    }

    // ---------------------------------------------------------------- commands

    /** 0.4.28: the platform area names in the sender's world, shown in the game's Suggestions box. */
    private static final com.hypixel.hytale.server.core.command.system.arguments.types.SingleArgumentType<String> NAMES =
        PogoArgs.list(sender -> {
            String world = sender == null ? null : PogoIceArena.worldOf(sender);
            List<String> out = new ArrayList<>();
            for (Area a : snapshot) if (world == null || world.equals(a.world)) out.add(a.name);
            return out;
        });

    private static void say(PlayerRef player, String text) { player.sendMessage(Message.raw("[Platforms] " + text)); }

    static AbstractCommandCollection command() {
        AbstractCommandCollection root = new AbstractCommandCollection("pogoplatforms",
            "Pogo platform areas: pos1, pos2, create, delete, list") { };
        root.requireNoPermission();   // 0.4.22: the auto permission node can't contain the "&" in our group name; admin checks are in each command
        root.addSubCommand(new PogoIceArena.PosCommand(true));
        root.addSubCommand(new PogoIceArena.PosCommand(false));
        root.addSubCommand(new CreateCommand());
        root.addSubCommand(new DeleteCommand());
        root.addSubCommand(new ListCommand());
        return root;
    }

    private abstract static class Sub extends AbstractPlayerCommand {
        Sub(String name, String desc) { super(name, desc); requireNoPermission(); }
    }

    private static final class CreateCommand extends Sub {
        private final RequiredArg<String> name = withRequiredArg("name of platform", "Platform area name", NAMES);
        CreateCommand() {
            super("create", "Make a platform area from your pos1/pos2 box or the game's selection tool (or add a radius around you)");
            addUsageVariant(new RadiusVariant());
        }
        @Override protected void execute(@Nonnull CommandContext context, @Nonnull Store<EntityStore> store,
            @Nonnull Ref<EntityStore> ref, @Nonnull PlayerRef player, @Nonnull World world) {
            create(store, ref, player, world, name.get(context), 0);
        }
    }

    private static final class RadiusVariant extends AbstractPlayerCommand {
        private final RequiredArg<String> name = withRequiredArg("name of platform", "Platform area name", NAMES);
        private final RequiredArg<Integer> radius = withRequiredArg("radius", "Blocks around you (sideways and up/down)", ArgTypes.INTEGER);
        RadiusVariant() { super("Make a platform area this many blocks around you"); requireNoPermission(); }
        @Override protected void execute(@Nonnull CommandContext context, @Nonnull Store<EntityStore> store,
            @Nonnull Ref<EntityStore> ref, @Nonnull PlayerRef player, @Nonnull World world) {
            int r = radius.get(context);
            if (r < 1 || r > 160) { say(player, "Radius must be 1 to 160."); return; }
            create(store, ref, player, world, name.get(context), r);
        }
    }

    private static void create(Store<EntityStore> store, Ref<EntityStore> ref, PlayerRef player, World world, String rawName, int radius) {
        if (!PogoAdmin.check(player)) return;
        String n = rawName.toLowerCase(Locale.ROOT);
        if (!n.matches("[a-z0-9_\\-]{1,32}")) { say(player, "Use letters, numbers, - or _ for the name."); return; }
        int[] box;
        String from;
        if (radius > 0) {
            TransformComponent t = store.getComponent(ref, TransformComponent.getComponentType());
            if (t == null) return;
            Vector3d p = t.getPosition();
            int cx = (int) Math.floor(p.x), cy = (int) Math.floor(p.y), cz = (int) Math.floor(p.z);
            box = new int[] { cx - radius, Math.max(0, cy - radius), cz - radius, cx + radius, Math.min(319, cy + radius), cz + radius };
            from = "radius " + radius + " around you";
        } else {
            int[] picked = PogoIceArena.pickedBox(store, ref, player, world);
            if (picked == null) {
                say(player, "Select the area with the game's selection tool, mark it with /pogoplatforms pos1 and pos2, or give a radius (/pogoplatforms create " + n + " 20).");
                return;
            }
            box = picked;
            from = picked[6] == 2 ? "your selection" : "your pos1/pos2 box";
        }
        if (box[3] - box[0] + 1 > MAX_SIDE || box[5] - box[2] + 1 > MAX_SIDE) { say(player, "That's too big (max " + MAX_SIDE + " blocks a side)."); return; }
        Area a = new Area(n, world.getName(), box[0], box[1], box[2], box[3], box[4], box[5]);
        boolean replaced;
        synchronized (PogoPlatforms.class) {
            replaced = AREAS.put(n, a) != null;
            save();
        }
        if (radius == 0 && from.startsWith("your pos")) PogoIceArena.clearPos(player.getUuid());
        say(player, String.format(Locale.ROOT, "%s platform area \"%s\" from %s: %d x %d x %d blocks (%d %d %d to %d %d %d). "
                + "Inside it the pogo stays upright and WASD moves you through the air.",
            replaced ? "Replaced" : "Created", n, from, a.x1 - a.x0 + 1, a.y1 - a.y0 + 1, a.z1 - a.z0 + 1, a.x0, a.y0, a.z0, a.x1, a.y1, a.z1));
        PogoLog.log("[PogoJump] platform area " + n + " " + (replaced ? "replaced" : "created") + " in " + a.world);
    }

    private static final class DeleteCommand extends Sub {
        private final RequiredArg<String> name = withRequiredArg("name of platform", "Platform area name", NAMES);
        DeleteCommand() { super("delete", "Delete a platform area"); }
        @Override protected void execute(@Nonnull CommandContext context, @Nonnull Store<EntityStore> store,
            @Nonnull Ref<EntityStore> ref, @Nonnull PlayerRef player, @Nonnull World world) {
            if (!PogoAdmin.check(player)) return;
            String n = name.get(context).toLowerCase(Locale.ROOT);
            boolean gone;
            synchronized (PogoPlatforms.class) {
                gone = AREAS.remove(n) != null;
                if (gone) save();
            }
            say(player, gone ? "Deleted platform area \"" + n + "\"." : "No platform area called \"" + n + "\". /pogoplatforms list");
        }
    }

    private static final class ListCommand extends Sub {
        ListCommand() { super("list", "List the platform areas"); }
        @Override protected void execute(@Nonnull CommandContext context, @Nonnull Store<EntityStore> store,
            @Nonnull Ref<EntityStore> ref, @Nonnull PlayerRef player, @Nonnull World world) {
            List<Area> all;
            synchronized (PogoPlatforms.class) { all = new ArrayList<>(AREAS.values()); }
            if (all.isEmpty()) { say(player, "No platform areas yet. /pogoplatforms create <name>"); return; }
            for (Area a : all)
                say(player, String.format(Locale.ROOT, "%s in %s: %d %d %d to %d %d %d", a.name, a.world, a.x0, a.y0, a.z0, a.x1, a.y1, a.z1));
        }
    }
}
