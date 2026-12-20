package minefantasy.mf2.api.helpers;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;

/** Automatic transfers use the hotbar and backpack. Backhand appends equipment to mainInventory. */
public final class PlayerStorage {

    private PlayerStorage() {}

    static int size(EntityPlayer player) {
        return Math.min(36, player.inventory.mainInventory.length);
    }

    private static int find(EntityPlayer player, ItemStack required) {
        if (required == null || required.getItem() == null || required.stackSize <= 0) return -1;
        for (int i = 0; i < size(player); i++) {
            ItemStack stack = player.inventory.mainInventory[i];
            if (stack != null && stack.stackSize >= required.stackSize
                    && required.isItemEqual(stack)
                    && (!required.hasTagCompound() || ItemStack.areItemStackTagsEqual(required, stack)))
                return i;
        }
        return -1;
    }

    public static boolean has(EntityPlayer player, ItemStack required) {
        return find(player, required) >= 0;
    }

    public static boolean consume(EntityPlayer player, ItemStack required) {
        if (player.worldObj.isRemote || PlayerModeHelper.isSpectator(player)) return false;
        int slot = find(player, required);
        if (slot < 0) return false;
        player.inventory.decrStackSize(slot, required.stackSize);
        player.inventory.markDirty();
        return true;
    }

    /** Pick up exactly one item or leave the source untouched. */
    public static boolean pickUpOne(EntityPlayer player, ItemStack stack) {
        if (player.worldObj.isRemote || PlayerModeHelper.isSpectator(player)
                || stack == null
                || stack.getItem() == null
                || stack.stackSize != 1)
            return false;
        ItemStack rest = stack.copy();
        insert(player, rest);
        return rest.stackSize == 0;
    }

    /** Reduce the caller's private copy by the number inserted. */
    public static void insert(EntityPlayer player, ItemStack rest) {
        if (player.worldObj.isRemote || rest == null || rest.getItem() == null) return;
        ItemStack[] slots = player.inventory.mainInventory;
        for (int pass = 0; pass < 2 && rest.stackSize > 0; pass++) {
            for (int i = 0; i < size(player) && rest.stackSize > 0; i++) {
                ItemStack current = slots[i];
                if (pass == 0 ? current == null : current != null) continue;
                if (current != null && !rest.isStackable()) continue;
                int moved = Math
                        .min(rest.stackSize, SafeStacks.room(current, rest, player.inventory.getInventoryStackLimit()));
                if (moved <= 0) continue;
                if (current == null) player.inventory.setInventorySlotContents(i, rest.splitStack(moved));
                else {
                    current.stackSize += moved;
                    rest.stackSize -= moved;
                }
                slots[i].animationsToGo = 5;
                player.inventory.markDirty();
            }
        }
    }
}
