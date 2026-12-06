package dev.moxinatdel.pogojump;

import com.hypixel.hytale.component.ComponentAccessor;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.server.core.inventory.InventoryComponent;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.inventory.container.ItemContainer;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

import java.util.ArrayList;
import java.util.List;

/**
 * 0.3.28 TEST: mid-air Space via a hidden 5th armour slot.
 *
 * The game client only tells the server about Space when it really jumps. Armour with
 * ExtraJumpCount (like the Rocket Boots) lets the client jump in mid-air, and then it reports it
 * (MovementStates.extraJumpsUsed goes up). So while riding, the player's armour inventory gets a
 * 5th slot holding an invisible "jump charm" with lots of extra jumps. Getting off removes it and
 * shrinks the armour back to the normal 4 slots.
 *
 * Unknown until tested in game: whether the client reads extra jumps from a 5th armour slot, and
 * whether the inventory screen copes with it.
 */
final class PogoJumpCharm {
    static final String CHARM_ID = "PogoJump_JumpCharm";
    static final short NORMAL_CAPACITY = InventoryComponent.DEFAULT_ARMOR_CAPACITY;   // 4
    static final short CHARM_SLOT = NORMAL_CAPACITY;                                  // the hidden 5th

    private PogoJumpCharm() {}

    static boolean isCharm(ItemStack item) {
        return !ItemStack.isEmpty(item) && CHARM_ID.equals(item.getItemId());
    }

    /** Adds the 5th slot and puts the charm in it. Returns a short description for the log. */
    static String give(Ref<EntityStore> rider, ComponentAccessor<EntityStore> access) {
        try {
            InventoryComponent.Armor armor = access.getComponent(rider, InventoryComponent.Armor.getComponentType());
            if (armor == null) return "no armour inventory";
            short before = armor.getInventory().getCapacity();
            if (before <= CHARM_SLOT) {
                List<ItemStack> spill = new ArrayList<>();
                armor.ensureCapacity((short) (CHARM_SLOT + 1), spill);
                if (!spill.isEmpty()) return "growing the armour spilled " + spill.size() + " item(s) - aborted";
            }
            ItemContainer c = armor.getInventory();
            if (!isCharm(c.getItemStack(CHARM_SLOT))
                && !c.setItemStackForSlot(CHARM_SLOT, new ItemStack(CHARM_ID, 1), false).succeeded()) {
                return "couldn't place the charm in slot 5";
            }
            armor.markDirty();
            armor.setOutdatedEquipment(true);
            return "armour slots " + before + " -> " + c.getCapacity() + ", charm in slot 5";
        } catch (RuntimeException e) {
            return "failed: " + e;
        }
    }

    /** 0.3.33: makes the hidden 5th slot (empty) without the charm. The charm itself only goes in
     *  next to walls (see set), because a mid-air jump away from a wall stops your fall and eats
     *  your momentum. */
    static String prepare(Ref<EntityStore> rider, ComponentAccessor<EntityStore> access) {
        try {
            InventoryComponent.Armor armor = access.getComponent(rider, InventoryComponent.Armor.getComponentType());
            if (armor == null) return "no armour inventory";
            short before = armor.getInventory().getCapacity();
            if (before <= CHARM_SLOT) {
                List<ItemStack> spill = new ArrayList<>();
                armor.ensureCapacity((short) (CHARM_SLOT + 1), spill);
                if (!spill.isEmpty()) return "growing the armour spilled " + spill.size() + " item(s) - aborted";
                armor.markDirty();
                armor.setOutdatedEquipment(true);
            }
            return "armour slots " + before + " -> " + armor.getInventory().getCapacity() + " (charm only by walls)";
        } catch (RuntimeException e) {
            return "failed: " + e;
        }
    }

    /** 0.3.33: puts the charm in the 5th slot (on) or empties it (off), keeping the slot. */
    static boolean set(Ref<EntityStore> rider, ComponentAccessor<EntityStore> access, boolean on) {
        try {
            InventoryComponent.Armor armor = access.getComponent(rider, InventoryComponent.Armor.getComponentType());
            if (armor == null) return false;
            ItemContainer c = armor.getInventory();
            if (c.getCapacity() <= CHARM_SLOT) {
                if (!on) return true;
                if (prepare(rider, access).startsWith("failed") || c.getCapacity() <= CHARM_SLOT) return false;
            }
            boolean has = isCharm(c.getItemStack(CHARM_SLOT));
            if (has == on) return true;
            if (on && !ItemStack.isEmpty(c.getItemStack(CHARM_SLOT))) return false;   // never overwrite anything
            if (!c.setItemStackForSlot(CHARM_SLOT, on ? new ItemStack(CHARM_ID, 1) : ItemStack.EMPTY, false).succeeded()) return false;
            armor.markDirty();
            armor.setOutdatedEquipment(true);
            return true;
        } catch (RuntimeException e) {
            System.out.println("[PogoJump] jump charm " + (on ? "on" : "off") + " failed: " + e);
            return false;
        }
    }

    /** Removes every charm and shrinks the armour back to 4 slots if the extra slots are empty.
     *  Returns how many charms were removed (0 = nothing to do). */
    static int take(Ref<EntityStore> rider, ComponentAccessor<EntityStore> access) {
        try {
            InventoryComponent.Armor armor = access.getComponent(rider, InventoryComponent.Armor.getComponentType());
            if (armor == null) return 0;
            ItemContainer c = armor.getInventory();
            int removed = 0;
            for (short i = 0; i < c.getCapacity(); i++) {
                if (isCharm(c.getItemStack(i)) && c.setItemStackForSlot(i, ItemStack.EMPTY, false).succeeded()) removed++;
            }
            if (c.getCapacity() > NORMAL_CAPACITY) {
                boolean extraEmpty = true;
                for (short i = NORMAL_CAPACITY; i < c.getCapacity(); i++) {
                    if (!ItemStack.isEmpty(c.getItemStack(i))) { extraEmpty = false; break; }
                }
                if (extraEmpty) {
                    List<ItemStack> spill = new ArrayList<>();
                    armor.ensureCapacity(NORMAL_CAPACITY, spill);
                    if (removed == 0) removed = -1;   // only the empty slot was left over
                }
            }
            if (removed != 0) {
                armor.markDirty();
                armor.setOutdatedEquipment(true);
            }
            return removed;
        } catch (RuntimeException e) {
            System.out.println("[PogoJump] jump charm cleanup failed: " + e);
            return 0;
        }
    }
}
