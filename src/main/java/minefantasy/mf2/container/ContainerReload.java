package minefantasy.mf2.container;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

import minefantasy.mf2.api.archery.AmmoMechanicsMF;
import minefantasy.mf2.api.archery.IAmmo;
import minefantasy.mf2.api.archery.IFirearm;

public class ContainerReload extends ContainerMF {

    private final InventoryBasic weaponInv;
    private final ItemStack weapon;
    private final InventoryPlayer owner;
    /**
     * Hotbar index the open weapon lives in. Hiding the slot is not enough: a number-key click addresses the player
     * inventory directly, so it has to be rejected explicitly.
     */
    private final int weaponHotbarIndex;
    /** Inside a click, including the retries a shift-click makes of itself. */
    private boolean clicking;

    public ContainerReload(InventoryPlayer playerInventory, ItemStack weapon) {
        this.owner = playerInventory;
        this.weapon = weapon;
        this.weaponHotbarIndex = playerInventory.currentItem;
        this.weaponInv = new InventoryBasic("reload", false, 1);
        weaponInv.setInventorySlotContents(0, AmmoMechanicsMF.getAmmo(weapon));

        addSlotToContainer(new SlotReload(this, weaponInv, 0, 79, 11));

        addPlayerMainInventory(playerInventory, 0, 66);
        addPlayerHotbarExcept(playerInventory, 0, 124, playerInventory.currentItem);
    }

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        if (player.inventory != owner || owner.currentItem != weaponHotbarIndex
                || player.isDead
                || weapon == null
                || weapon.stackSize != 1)
            return false;
        ItemStack held = player.getCurrentEquippedItem();
        // Client inventory sync can replace the stack. The server must still own the exact object being edited.
        return held == weapon || (player.worldObj.isRemote && ItemStack.areItemStacksEqual(held, weapon));
    }

    @Override
    public ItemStack slotClick(int slotId, int mouseButton, int modifier, EntityPlayer player) {
        // Mode 2 swaps with a hotbar slot through InventoryPlayer directly, bypassing the slot list. Letting it hit
        // the open weapon moves a copy of it into the inventory while this container keeps editing the original,
        // which duplicates the loaded ammo.
        if (!canInteractWith(player) || (modifier == 2 && mouseButton == weaponHotbarIndex)) {
            return null;
        }
        // A shift-click repeats itself through retrySlotClick; only the outer click reads the weapon, or the inner one
        // would overwrite what the outer one has moved but not yet written back
        boolean outer = !clicking;
        if (outer) {
            showLoaded();
        }
        clicking = true;
        ItemStack result;
        try {
            result = super.slotClick(slotId, mouseButton, modifier, player);
        } finally {
            clicking = !outer;
        }
        if (outer) saveLoaded();
        return result;
    }

    private void saveLoaded() {
        AmmoMechanicsMF.setAmmo(weapon, weaponInv.getStackInSlot(0));
    }

    /**
     * The window keeps its own copy of the loaded ammunition, but the weapon can change while it is open: the server
     * still takes shots and loading from an ammunition box. Writing a stale copy back would return shot arrows or drop
     * loaded ones, so the copy is read from the weapon again before every click and every sync.
     */
    private void showLoaded() {
        if (weapon != null) {
            weaponInv.setInventorySlotContents(0, AmmoMechanicsMF.getAmmo(weapon));
        }
    }

    @Override
    public void detectAndSendChanges() {
        showLoaded();
        super.detectAndSendChanges();
    }

    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        if (!canInteractWith(player)) {
            return null;
        }
        if (index < 0 || index >= inventorySlots.size()) {
            return null; // Invalid index
        }

        if (!clicking) showLoaded();
        ItemStack itemstack = null;
        Slot slot = (Slot) inventorySlots.get(index);

        if (slot != null && slot.getHasStack()) {
            ItemStack stackInSlot = slot.getStack();
            itemstack = stackInSlot.copy();

            if (index == 0) {
                if (!mergeItemStack(stackInSlot, 1, inventorySlots.size(), true)) return null;
            } else {
                if (canAccept(stackInSlot)) {
                    if (!mergeItemStack(stackInSlot, 0, 1, false)) return null;
                } else if (index < 28) {
                    if (!mergeItemStack(stackInSlot, 28, inventorySlots.size(), false)) return null;
                } else {
                    if (!mergeItemStack(stackInSlot, 1, 28, false)) return null;
                }
            }

            if (stackInSlot.stackSize == 0) slot.putStack(null);
            else slot.onSlotChanged();

            if (stackInSlot.stackSize == itemstack.stackSize) return null;

            slot.onPickupFromSlot(player, stackInSlot);
            if (!clicking) saveLoaded();
        }
        return itemstack;
    }

    public boolean canAccept(ItemStack ammo) {
        if (ammo != null && ammo.getItem() instanceof IAmmo) {
            String ammoType = ((IAmmo) ammo.getItem()).getAmmoType(ammo);
            if (weapon != null && weapon.getItem() instanceof IFirearm) {
                return ((IFirearm) weapon.getItem()).canAcceptAmmo(weapon, ammoType);
            }
            return ammoType.equalsIgnoreCase("arrow");
        }
        return false;
    }

    private static class SlotReload extends Slot {

        private final ContainerReload container;

        SlotReload(ContainerReload container, IInventory inventory, int id, int x, int y) {
            super(inventory, id, x, y);
            this.container = container;
        }

        @Override
        public boolean isItemValid(ItemStack item) {
            return container.canAccept(item);
        }
    }
}
