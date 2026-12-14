package dev.moxinatdel.pogojump;

import com.hypixel.hytale.component.AddReason;
import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.ComponentAccessor;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.RemoveReason;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.RefSystem;
import com.hypixel.hytale.component.system.tick.EntityTickingSystem;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.entity.UUIDComponent;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.entity.entities.player.windows.ContainerBlockWindow;
import com.hypixel.hytale.server.core.inventory.InventoryComponent;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.modules.block.BlockModule;
import com.hypixel.hytale.server.core.modules.block.components.ItemContainerBlock;
import com.hypixel.hytale.server.core.modules.entity.component.PropComponent;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

import javax.annotation.Nonnull;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 0.4.52: the Return to Sender addon. A pogo you rode and then got off flies back to you when you're
 * {@link #DISTANCE} blocks away from it, or {@link #SECONDS} seconds after you got off, whichever comes
 * first. It goes to your hotbar or storage, else the last chest you opened, else it waits until you
 * have room (PogoReturns).
 *
 * Only pogos you rode with the addon switched on count: a pogo that was only placed (decoration) is
 * never touched, and switching the addon off lets go of all yours. Ice arena games are left alone.
 *
 * A pogo whose chunk unloads (you went far away) is returned straight away and its UUID is kept in
 * PURGE, so the copy saved in that chunk is deleted the next time the chunk loads. Tracked pogos and
 * PURGE are saved in return_to_sender.txt so they survive a restart.
 */
final class PogoReturnToSender {
    private PogoReturnToSender() { }

    static final double DISTANCE = 200.0;
    static final long SECONDS = 60;

    private static final class Entry {
        final UUID owner;
        volatile Ref<EntityStore> ref;   // null while its chunk is unloaded
        volatile long leftAt;            // epoch ms the rider got off, 0 = being ridden
        long missingSince;               // nanoTime the owner first saw it unloaded, 0 = loaded
        Entry(UUID owner, Ref<EntityStore> ref, long leftAt) { this.owner = owner; this.ref = ref; this.leftAt = leftAt; }
    }

    private record Chest(String world, int x, int y, int z) {}

    private static final Map<UUID, Entry> TRACKED = new ConcurrentHashMap<>();   // prop UUID -> entry
    private static final Set<UUID> PURGE = ConcurrentHashMap.newKeySet();       // returned, delete on load
    private static final Map<UUID, Chest> LAST_CHEST = new ConcurrentHashMap<>();   // player -> last chest opened
    private static Path file;

    // ---- saving -------------------------------------------------------------------------------

    static synchronized void init(Path dataDirectory) {
        if (dataDirectory == null) return;
        file = dataDirectory.resolve("return_to_sender.txt");
        TRACKED.clear();
        PURGE.clear();
        try {
            if (!Files.exists(file)) return;
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                String[] p = line.trim().split(",");
                try {
                    if (p.length == 2 && p[0].equals("P")) PURGE.add(UUID.fromString(p[1]));
                    else if (p.length == 4 && p[0].equals("T"))
                        TRACKED.put(UUID.fromString(p[1]), new Entry(UUID.fromString(p[2]), null, Long.parseLong(p[3])));
                } catch (IllegalArgumentException ignored) { }
            }
            PogoLog.log("[PogoJump] return to sender: " + TRACKED.size() + " tracked, " + PURGE.size() + " to delete");
        } catch (IOException ex) {
            PogoLog.log("[PogoJump] could not read " + file + ": " + ex);
        }
    }

    private static synchronized void save() {
        if (file == null) return;
        StringBuilder out = new StringBuilder();
        for (UUID id : PURGE) out.append("P,").append(id).append('\n');
        for (var e : TRACKED.entrySet())
            out.append("T,").append(e.getKey()).append(',').append(e.getValue().owner).append(',')
               .append(e.getValue().leftAt).append('\n');
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, out.toString(), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            PogoLog.log("[PogoJump] could not write " + file + ": " + ex);
        }
    }

    // ---- hooks --------------------------------------------------------------------------------

    /** Someone just got on this pogo (pressing F, not the arena's auto-mount). With the addon on it's
     *  now theirs to get back; without it, nobody's (a rider without the addon takes it over). */
    static void onMount(Ref<EntityStore> pogo, Ref<EntityStore> rider, UUID riderId, ComponentAccessor<EntityStore> access) {
        UUIDComponent id = access.getComponent(pogo, UUIDComponent.getComponentType());
        if (id == null || id.getUuid() == null) return;
        PogoPlayerData data = access.getComponent(rider, PogoPlayerData.getComponentType());
        boolean on = data != null && data.isAddonOn(PogoAddons.RETURN_TO_SENDER);
        if (on) TRACKED.put(id.getUuid(), new Entry(riderId, pogo, 0L));
        else if (TRACKED.remove(id.getUuid()) == null) return;
        save();
    }

    /** Switched off on the Customize tab: let go of all this player's pogos. */
    static void release(UUID owner) {
        if (TRACKED.values().removeIf(e -> e.owner.equals(owner))) save();
    }

    // ---- placed pogos loading, unloading and being removed -------------------------------------

    public static final class PropRefs extends RefSystem<EntityStore> {
        @Nonnull @Override public Query<EntityStore> getQuery() {
            return Query.and(UUIDComponent.getComponentType(), PropComponent.getComponentType());
        }
        @Override public void onEntityAdded(@Nonnull Ref<EntityStore> ref, @Nonnull AddReason reason,
            @Nonnull Store<EntityStore> store, @Nonnull CommandBuffer<EntityStore> commands) {
            if (TRACKED.isEmpty() && PURGE.isEmpty()) return;
            UUIDComponent id = store.getComponent(ref, UUIDComponent.getComponentType());
            if (id == null || id.getUuid() == null) return;
            if (PURGE.contains(id.getUuid())) {   // returned while its chunk was unloaded
                commands.removeEntity(ref, RemoveReason.REMOVE);
                return;
            }
            Entry e = TRACKED.get(id.getUuid());
            if (e != null) e.ref = ref;
        }
        @Override public void onEntityRemove(@Nonnull Ref<EntityStore> ref, @Nonnull RemoveReason reason,
            @Nonnull Store<EntityStore> store, @Nonnull CommandBuffer<EntityStore> commands) {
            if (TRACKED.isEmpty() && PURGE.isEmpty()) return;
            UUIDComponent id = store.getComponent(ref, UUIDComponent.getComponentType());
            if (id == null || id.getUuid() == null) return;
            if (reason == RemoveReason.UNLOAD) {
                Entry e = TRACKED.get(id.getUuid());
                if (e != null) e.ref = null;   // the owner's check returns it (they're far away)
                return;
            }
            // Picked up, broken, cleared by an arena, or deleted by us: nothing left to return.
            boolean changed = PURGE.remove(id.getUuid());
            changed |= TRACKED.remove(id.getUuid()) != null;
            if (changed) save();
        }
    }

    // ---- once a second per player ------------------------------------------------------------

    public static final class Check extends EntityTickingSystem<EntityStore> {
        private final Map<Ref<EntityStore>, Long> lastCheck = new ConcurrentHashMap<>();

        @Nonnull @Override public Query<EntityStore> getQuery() {
            return Query.and(PlayerRef.getComponentType(), Player.getComponentType(), TransformComponent.getComponentType());
        }

        @Override public void tick(float dt, int index, @Nonnull ArchetypeChunk<EntityStore> chunk,
            @Nonnull Store<EntityStore> store, @Nonnull CommandBuffer<EntityStore> commands) {
            Ref<EntityStore> self = chunk.getReferenceTo(index);
            long nano = System.nanoTime();
            Long last = lastCheck.get(self);
            if (last != null && nano - last < 1_000_000_000L) return;
            if (last == null) lastCheck.keySet().removeIf(r -> !r.isValid());
            lastCheck.put(self, nano);

            PlayerRef player = chunk.getComponent(index, PlayerRef.getComponentType());
            Player entity = chunk.getComponent(index, Player.getComponentType());
            if (player == null || entity == null) return;
            UUID me = player.getUuid();
            World world = store.getExternalData().getWorld();
            rememberChest(me, entity, world);
            if (TRACKED.isEmpty()) return;

            PogoPlayerData data = chunk.getComponent(index, PogoPlayerData.getComponentType());
            boolean on = data != null && data.isAddonOn(PogoAddons.RETURN_TO_SENDER);
            TransformComponent body = chunk.getComponent(index, TransformComponent.getComponentType());
            boolean changed = false;
            for (var it = TRACKED.entrySet().iterator(); it.hasNext(); ) {
                var en = it.next();
                Entry e = en.getValue();
                if (!e.owner.equals(me)) continue;
                if (!on) { it.remove(); changed = true; continue; }
                if (PogoIceArena.isPlaying(me)) continue;   // arena games handle their own pogos
                Ref<EntityStore> prop = e.ref;
                long now = System.currentTimeMillis();
                String why;
                if (prop == null || !prop.isValid()) {
                    // Its chunk is unloaded. Give it a few seconds first: just after you log in or
                    // teleport, the chunks around you may still be loading (that reattaches it).
                    if (e.missingSince == 0) e.missingSince = nano;
                    if (nano - e.missingSince < 5_000_000_000L) continue;
                    why = "you were too far away from it";
                } else if (prop.getStore() != store) {
                    why = "you left its world";
                } else {
                    e.missingSince = 0;
                    var type = PogoRide.RIDE_TYPE;
                    if (type != null && commands.getComponent(prop, type) != null) {   // someone's on it
                        if (e.leftAt != 0) { e.leftAt = 0; changed = true; }
                        continue;
                    }
                    if (e.leftAt == 0) { e.leftAt = now; changed = true; }
                    TransformComponent t = commands.getComponent(prop, TransformComponent.getComponentType());
                    double dist = t == null || body == null ? 0 : t.getPosition().distance(body.getPosition());
                    if (dist >= DISTANCE) why = "you went " + (int) DISTANCE + " blocks away";
                    else if (now - e.leftAt >= SECONDS * 1000L) why = "it was left for " + SECONDS + " seconds";
                    else continue;
                }
                it.remove();
                PURGE.add(en.getKey());   // deleted here, or when its chunk next loads
                changed = true;
                remove(prop, store, commands);
                giveBack(self, me, player, world, commands, why);
            }
            if (changed) save();
        }
    }

    private static void remove(Ref<EntityStore> prop, Store<EntityStore> store, CommandBuffer<EntityStore> commands) {
        if (prop == null || !prop.isValid()) return;
        if (prop.getStore() == store) {
            commands.removeEntity(prop, RemoveReason.REMOVE);
            return;
        }
        Store<EntityStore> other = prop.getStore();
        World otherWorld = other.getExternalData().getWorld();
        if (otherWorld != null) otherWorld.execute(() -> {
            if (prop.isValid()) other.removeEntity(prop, RemoveReason.REMOVE);
        });
    }

    /** Hotbar or storage, else the last chest opened (same world, still there, room in it), else
     *  queued until there's room (PogoReturns, checked every second). */
    private static void giveBack(Ref<EntityStore> self, UUID me, PlayerRef player, World world,
                                 CommandBuffer<EntityStore> commands, String why) {
        ItemStack item = new ItemStack(PogoRide.heldItemFor(self, commands), 1);
        boolean stored = false;
        var hotbar = commands.getComponent(self, InventoryComponent.Hotbar.getComponentType());
        if (hotbar != null) stored = hotbar.getInventory().addItemStack(item).succeeded();
        if (!stored) {
            var storage = commands.getComponent(self, InventoryComponent.Storage.getComponentType());
            if (storage != null) stored = storage.getInventory().addItemStack(item).succeeded();
        }
        String text;
        if (stored) {
            text = "Return to Sender: your pogo flew back to your inventory (" + why + ").";
        } else {
            Chest chest = intoChest(me, world, item);
            if (chest != null) {
                text = "Return to Sender: no room in your inventory, so your pogo went to the chest at "
                    + chest.x + " " + chest.y + " " + chest.z + " (" + why + ").";
            } else {
                PogoReturns.add(me);
                text = "Return to Sender: no room in your inventory or your last chest. Your pogo comes back as soon as you make room.";
            }
        }
        player.sendMessage(Message.raw("[PogoJump] " + text));
        PogoLog.log("[PogoJump] " + me + " return to sender: " + why + ", stored=" + stored);
    }

    // ---- last chest opened ---------------------------------------------------------------------

    private static void rememberChest(UUID me, Player entity, World world) {
        if (world == null) return;
        try {
            for (var w : entity.getWindowManager().getWindows()) {
                if (w instanceof ContainerBlockWindow c) {
                    LAST_CHEST.put(me, new Chest(world.getName(), c.getX(), c.getY(), c.getZ()));
                    return;
                }
            }
        } catch (RuntimeException ignored) { }
    }

    private static Chest intoChest(UUID me, World world, ItemStack item) {
        Chest chest = LAST_CHEST.get(me);
        if (chest == null || world == null || !chest.world.equals(world.getName())) return null;
        try {
            var block = BlockModule.getBlockEntity(world, chest.x, chest.y, chest.z);
            if (block == null || !block.isValid()) return null;
            ItemContainerBlock box = world.getChunkStore().getStore().getComponent(block, ItemContainerBlock.getComponentType());
            if (box == null || box.getItemContainer() == null) return null;
            return box.getItemContainer().addItemStack(item).succeeded() ? chest : null;
        } catch (RuntimeException ex) {
            PogoLog.log("[PogoJump] return to sender: could not use chest " + chest + ": " + ex);
            return null;
        }
    }
}
