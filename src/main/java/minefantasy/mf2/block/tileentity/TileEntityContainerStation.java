package minefantasy.mf2.block.tileentity;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import minefantasy.mf2.api.recipe.CraftInventory;
import minefantasy.mf2.api.recipe.CraftPlan;

/** Lets hoppers take the containers a recipe left in input slots, never an ingredient or a catalyst. */
public abstract class TileEntityContainerStation extends TileEntityStation {

    private final ItemStack[] returned;

    private ItemStack pending;
    private int pendingSlot;

    TileEntityContainerStation(int inputs) {
        returned = new ItemStack[inputs];
    }

    protected final boolean applyWithReturns(CraftPlan plan) {
        List<ItemStack> spill = new ArrayList<>();
        ItemStack[] before = slots().clone();
        if (!plan.apply(CraftInventory.of(this), spill)) return false;
        for (int i = 0; i < returned.length; i++) {
            ItemStack current = getStackInSlot(i);
            if (current != before[i]) returned[i] = plan.returnsContainer(i, current) ? current : null;
        }
        GridProject.drop(this, spill);
        return true;
    }

    @Override
    public boolean canExtractItem(int slot, ItemStack item, int side) {
        return super.canExtractItem(slot, item, side) || isReturned(slot, item);
    }

    // A hopper takes one, then either marks the inventory dirty on success or restores a copy
    // of the original stack on failure. Keep the return available for that immediate rollback.
    @Override
    public ItemStack decrStackSize(int slot, int amount) {
        ItemStack original = getStackInSlot(slot);
        ItemStack backup = isReturned(slot, original) && amount == 1 ? original.copy() : null;
        ItemStack taken = super.decrStackSize(slot, amount);
        if (slot < returned.length && getStackInSlot(slot) == null) returned[slot] = null;
        pendingSlot = slot;
        pending = backup;
        return taken;
    }

    @Override
    public void markDirty() {
        pending = null;
        super.markDirty();
    }

    @Override
    public void setInventorySlotContents(int slot, ItemStack stack) {
        if (slot < returned.length) {
            boolean restored = pending != null && pendingSlot == slot && ItemStack.areItemStacksEqual(stack, pending);
            if (restored) returned[slot] = stack;
            else if (returned[slot] != stack) returned[slot] = null;
        }
        super.setInventorySlotContents(slot, stack);
    }

    protected final boolean isReturned(int slot, ItemStack stack) {
        return slot >= 0 && slot < returned.length
                && stack != null
                && returned[slot] == getStackInSlot(slot)
                && ItemStack.areItemStacksEqual(stack, returned[slot]);
    }

    protected final void writeReturns(NBTTagCompound nbt, ItemStack[] slots) {
        int mask = 0;
        for (int slot = 0; slot < returned.length; slot++) {
            if (isReturned(slot, slots[slot])) mask |= 1 << slot;
        }
        nbt.setInteger("ReturnedContainers", mask);
    }

    protected final void readReturns(NBTTagCompound nbt, ItemStack[] slots) {
        pending = null;
        int mask = nbt.getInteger("ReturnedContainers");
        for (int slot = 0; slot < returned.length; slot++) {
            returned[slot] = (mask & (1 << slot)) != 0 ? slots[slot] : null;
        }
    }
}
