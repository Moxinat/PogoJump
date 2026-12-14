package dev.moxinatdel.pogojump;

import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.ComponentAccessor;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.tick.EntityTickingSystem;
import com.hypixel.hytale.protocol.packets.inventory.SetActiveSlot;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.entity.movement.MovementStatesComponent;
import com.hypixel.hytale.server.core.inventory.InventoryComponent;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.inventory.container.ItemContainer;
import com.hypixel.hytale.server.core.modules.entitystats.EntityStatMap;
import com.hypixel.hytale.server.core.modules.entitystats.asset.EntityStatType;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.joml.Vector3d;

import javax.annotation.Nonnull;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 0.4.52: the Pogo > Glider addon. With it on and a glider anywhere in your hotbar or storage,
 * double tapping Space in the air (at least {@link #MIN_HEIGHT} blocks above the ground) gets you off
 * the pogo, puts the pogo in your inventory, and opens the glider.
 *
 * The client only reports Space in the air while the hidden jump charm is in (PogoJumpCharm), so the
 * charm goes in while a double tap is possible ({@link #armed}). Never in the last {@link #LAST_SECONDS}
 * before landing, so presses for a perfect bounce aren't touched. Not in ice arena games.
 *
 * Opening the glider: only the game client can open a glider (ToggleGlider runs on the client), from
 * the glider's own interactions. So the pack has its own copy of each game glider (PogoJump_Glider_Scrap
 * = Glider_Scrap) with one extra Held interaction: in the air, not gliding, and if the
 * PogoJump_GliderReady stat is 1, open the glider and use the stat up. On the double tap your glider
 * is swapped for the copy (same durability) and the stat set, so the client opens it as soon as it's
 * in hand. The game's own gliders are untouched.
 *
 * The copy only lives while you use it: once you land, stop gliding, or it's no longer in your hand, it
 * turns back into the game's glider. If it hasn't opened after {@link #OPEN_GIVE_UP_NANOS}, it turns
 * back too and you're told to left click. Any copy found in an inventory outside that (a crash, a
 * logout mid-glide) is turned back by the once-a-second check.
 */
final class PogoGlider {
    private PogoGlider() { }

    static final double MIN_HEIGHT = 2.0;
    static final long DOUBLE_TAP_NANOS = 400_000_000L;
    static final double LAST_SECONDS = 0.3;
    private static final long OPEN_GIVE_UP_NANOS = 1_500_000_000L;
    static final String READY_STAT = "PogoJump_GliderReady";

    /** Game glider -> the mod's copy that opens by itself. */
    static final Map<String, String> COPY = Map.of("Glider_Scrap", "PogoJump_Glider_Scrap");

    private static String original(String copyId) {
        for (var e : COPY.entrySet()) if (e.getValue().equals(copyId)) return e.getKey();
        return null;
    }

    private static ItemStack withId(ItemStack stack, String id) {
        return new ItemStack(id, stack.getQuantity(), stack.getDurability(), stack.getMaxDurability(), stack.getMetadata());
    }

    private static final class Use { final long since; boolean glided; Use(long since) { this.since = since; } }

    private static final class Air {
        double lastY = Double.NaN;
        long lastAt;
        long firstTap;
        long gliderCheckAt;
        boolean hasGlider;
    }

    private static final Map<UUID, Air> AIR = new ConcurrentHashMap<>();
    /** Players who just jumped off onto their glider: when it was handed to them. */
    private static final Map<UUID, Use> USING = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> SWEPT_AT = new ConcurrentHashMap<>();

    static boolean isGlider(ItemStack stack) {
        try {
            return !ItemStack.isEmpty(stack) && stack.getItem() != null && stack.getItem().getGlider() != null;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Ride tick: can a double tap happen now? (Decides whether the jump charm goes in.) */
    static boolean armed(UUID id, Ref<EntityStore> self, ComponentAccessor<EntityStore> access, World world,
                         Vector3d feet, boolean airborne) {
        Air a = AIR.computeIfAbsent(id, k -> new Air());
        long now = System.nanoTime();
        double fall = 0;
        if (!Double.isNaN(a.lastY) && now > a.lastAt) fall = Math.max(0, (a.lastY - feet.y) / ((now - a.lastAt) / 1e9));
        a.lastY = feet.y;
        a.lastAt = now;
        if (!airborne) { a.firstTap = 0; return false; }
        PogoPlayerData data = access.getComponent(self, PogoPlayerData.getComponentType());
        if (data == null || !data.isAddonOn(PogoAddons.POGO_GLIDER) || PogoIceArena.isPlaying(id)) return false;
        if (now - a.gliderCheckAt > 1_000_000_000L) {
            a.gliderCheckAt = now;
            a.hasGlider = find(self, access) != null;
        }
        if (!a.hasGlider) return false;
        Double ground = PogoRide.groundBelow(world, feet);
        if (ground == null) return true;   // nothing below: plenty of room
        return feet.y - ground >= Math.max(MIN_HEIGHT, fall * LAST_SECONDS);
    }

    /** A Space press in the air while armed. True on the second press of a double tap. */
    static boolean tap(UUID id, long time) {
        Air a = AIR.computeIfAbsent(id, k -> new Air());
        if (a.firstTap != 0 && time - a.firstTap <= DOUBLE_TAP_NANOS) {
            a.firstTap = 0;
            return true;
        }
        a.firstTap = time;
        return false;
    }

    static void forget(UUID id) {
        if (id != null) AIR.remove(id);
    }

    private record Slot(ItemContainer container, short slot, boolean hotbar) {}

    private static Slot find(Ref<EntityStore> self, ComponentAccessor<EntityStore> access) {
        var hotbar = access.getComponent(self, InventoryComponent.Hotbar.getComponentType());
        var storage = access.getComponent(self, InventoryComponent.Storage.getComponentType());
        if (hotbar != null) {
            ItemContainer h = hotbar.getInventory();
            for (short i = 0; i < h.getCapacity(); i++) if (isGlider(h.getItemStack(i))) return new Slot(h, i, true);
        }
        if (storage != null) {
            ItemContainer s = storage.getInventory();
            for (short i = 0; i < s.getCapacity(); i++) if (isGlider(s.getItemStack(i))) return new Slot(s, i, false);
        }
        return null;
    }

    /** Off the pogo already: put the glider in hand and open it shortly. False if there's no glider. */
    static boolean start(Ref<EntityStore> self, PlayerRef player, CommandBuffer<EntityStore> commands) {
        Slot g = find(self, commands);
        var hotbar = commands.getComponent(self, InventoryComponent.Hotbar.getComponentType());
        if (g == null || hotbar == null) return false;
        ItemContainer h = hotbar.getInventory();
        short slot = g.slot();
        if (!g.hotbar()) {
            // In storage: into an empty hotbar slot, else swap it with the item in the selected slot.
            short target = -1;
            for (short i = 0; i < h.getCapacity(); i++) if (ItemStack.isEmpty(h.getItemStack(i))) { target = i; break; }
            if (target < 0) target = hotbar.getActiveSlot();
            if (target < 0 || target >= h.getCapacity()) return false;
            ItemStack glider = g.container().getItemStack(g.slot());
            ItemStack there = h.getItemStack(target);
            if (!g.container().setItemStackForSlot(g.slot(), ItemStack.isEmpty(there) ? ItemStack.EMPTY : there, false).succeeded())
                return false;
            if (!h.setItemStackForSlot(target, glider, false).succeeded()) {
                g.container().setItemStackForSlot(g.slot(), glider, false);
                return false;
            }
            slot = target;
        }
        // Swap the game glider for the mod's copy that opens by itself (same durability).
        ItemStack held = h.getItemStack(slot);
        String copy = held == null ? null : COPY.get(held.getItemId());
        if (copy != null) {
            h.setItemStackForSlot(slot, withId(held, copy), false);
            setReady(self, commands, 1f);
        }
        hotbar.setActiveSlot((byte) slot, self, commands);
        player.getPacketHandler().writeNoCache(new SetActiveSlot(InventoryComponent.HOTBAR_SECTION_ID, (byte) slot));
        if (copy != null) USING.put(player.getUuid(), new Use(System.nanoTime()));
        else player.sendMessage(Message.raw("[PogoJump] Left click to open your glider."));
        return true;
    }

    private static void setReady(Ref<EntityStore> self, ComponentAccessor<EntityStore> access, float value) {
        try {
            int index = EntityStatType.getAssetMap().getIndex(READY_STAT);
            EntityStatMap stats = access.getComponent(self, EntityStatMap.getComponentType());
            if (stats != null && index >= 0) stats.setStatValue(index, value);
        } catch (RuntimeException ex) {
            PogoLog.log("[PogoJump] pogo > glider: could not set " + READY_STAT + ": " + ex);
        }
    }

    /** Turns every copy in this player's hotbar and storage back into the game's glider. */
    private static int restore(Ref<EntityStore> self, ComponentAccessor<EntityStore> access) {
        int n = 0;
        var hotbar = access.getComponent(self, InventoryComponent.Hotbar.getComponentType());
        var storage = access.getComponent(self, InventoryComponent.Storage.getComponentType());
        for (var inv : new ItemContainer[] { hotbar == null ? null : hotbar.getInventory(), storage == null ? null : storage.getInventory() }) {
            if (inv == null) continue;
            for (short i = 0; i < inv.getCapacity(); i++) {
                ItemStack stack = inv.getItemStack(i);
                String back = ItemStack.isEmpty(stack) ? null : original(stack.getItemId());
                if (back != null && inv.setItemStackForSlot(i, withId(stack, back), false).succeeded()) n++;
            }
        }
        return n;
    }

    /** Every tick for players using the copy (turn it back once they stop), once a second for everyone
     *  else (turn back any copy left over). */
    public static final class Open extends EntityTickingSystem<EntityStore> {
        @Nonnull @Override public Query<EntityStore> getQuery() {
            return Query.and(PlayerRef.getComponentType(), InventoryComponent.Hotbar.getComponentType());
        }
        @Override public void tick(float dt, int index, @Nonnull ArchetypeChunk<EntityStore> chunk,
            @Nonnull Store<EntityStore> store, @Nonnull CommandBuffer<EntityStore> commands) {
            PlayerRef player = chunk.getComponent(index, PlayerRef.getComponentType());
            if (player == null) return;
            UUID id = player.getUuid();
            Ref<EntityStore> self = chunk.getReferenceTo(index);
            long now = System.nanoTime();
            Use use = USING.get(id);
            if (use == null) {
                Long last = SWEPT_AT.get(id);
                if (last != null && now - last < 1_000_000_000L) return;
                SWEPT_AT.put(id, now);
                if (restore(self, commands) > 0) PogoLog.log("[PogoJump] " + id + " pogo > glider: leftover glider copy turned back");
                return;
            }
            MovementStatesComponent ms = chunk.getComponent(index, MovementStatesComponent.getComponentType());
            var states = ms == null ? null : ms.getMovementStates();
            boolean gliding = states != null && states.gliding;
            boolean grounded = states != null && states.onGround;
            ItemStack inHand = InventoryComponent.getItemInHand(commands, self);
            boolean holding = !ItemStack.isEmpty(inHand) && original(inHand.getItemId()) != null;
            if (gliding && !use.glided) {
                use.glided = true;
                setReady(self, commands, 0f);
                PogoLog.log("[PogoJump] " + id + " pogo > glider: gliding");
            }
            boolean opening = !use.glided && now - use.since < OPEN_GIVE_UP_NANOS;
            if (holding && !grounded && (gliding || opening)) return;   // still in use
            USING.remove(id);
            setReady(self, commands, 0f);
            restore(self, commands);
            if (!use.glided && holding && !grounded)
                player.sendMessage(Message.raw("[PogoJump] Left click to open your glider."));
        }
    }
}
