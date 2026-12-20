package minefantasy.mf2.block.tileentity;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.ISidedInventory;
import net.minecraft.item.ItemStack;

import minefantasy.mf2.api.helpers.Drops;
import minefantasy.mf2.api.helpers.PlayerModeHelper;
import minefantasy.mf2.api.helpers.SafeStacks;
import minefantasy.mf2.api.recipe.CraftInventory;
import minefantasy.mf2.api.recipe.CraftPlan;
import minefantasy.mf2.api.recipe.ProcessRecipe;
import minefantasy.mf2.api.recipe.RecipeEntry;
import minefantasy.mf2.api.recipe.RecipeRegistry;
import minefantasy.mf2.network.NetworkUtils;

/**
 * A station with an inventory. The station keeps its slots in an array of its own and names it through
 * {@link #slots()}; this handles the slots and calls {@link #onInventoryChanged()} after each change made through the
 * inventory, so the station can take up the work its slots now make. What automation may do with each slot follows from
 * its {@link Role}.
 */
public abstract class TileEntityStation extends TileEntityShown implements ISidedInventory {

    protected final boolean canWorkHere(EntityPlayer player) {
        return player != null && worldObj != null
                && player.worldObj == worldObj
                && !isInvalid()
                && !PlayerModeHelper.isSpectator(player);
    }

    /** Bind the actual ingredient, including its amount and usage, before adding station-specific costs. */
    protected final CraftPlan.Builder processPlan(RecipeRegistry<ProcessRecipe> registry,
            RecipeEntry<ProcessRecipe> entry, int input, int output) {
        ProcessRecipe recipe = entry.getRecipe();
        return CraftPlan.builder(entry.getId(), registry.published().getGeneration(), output)
                .use(input, recipe.getInput(), getStackInSlot(input)).output(recipe.getOutput());
    }

    /** A spit or rack accepts one batch by hand, but its product can occupy a full stack. */
    protected final boolean applyInPlace(CraftPlan plan) {
        if (worldObj == null || worldObj.isRemote || plan == null) return false;
        List<ItemStack> spill = new ArrayList<>();
        if (!plan.apply(CraftInventory.of(this, 64), spill)) return false;
        GridProject.drop(this, spill);
        return true;
    }

    /** Pays a grid project while suppressing recipe resets caused by the payment itself. */
    protected final boolean payGrid(CraftPlan project, Consumer<Boolean> suppressReset) {
        List<ItemStack> spill = new ArrayList<>();
        boolean paid = payGrid(project, suppressReset, spill);
        GridProject.drop(this, spill);
        return paid;
    }

    /** Collect returns so a station can finish the product before any drop event fires. */
    protected final boolean payGrid(CraftPlan project, Consumer<Boolean> suppressReset, List<ItemStack> spill) {
        if (project == null || worldObj == null || worldObj.isRemote) return false;
        boolean paid;
        suppressReset.accept(true);
        try {
            paid = GridProject.pay(project, this, spill);
        } finally {
            suppressReset.accept(false);
        }
        onInventoryChanged();
        return paid;
    }

    /** A player inventory can accept only part of a stack and still report success. */
    protected final void takeFromStation(EntityPlayer player, int slot) {
        ItemStack stack = getStackInSlot(slot);
        if (worldObj.isRemote || stack == null || stack.stackSize <= 0 || player.worldObj != worldObj) return;
        ItemStack taken = decrStackSize(slot, stack.stackSize);
        if (taken == null) return;
        ItemStack refused = Drops.giveOrReturn(player, taken);
        if (refused != null) {
            // A join listener may have filled the slot or removed the station during the drop.
            if (!isInvalid() && worldObj.getTileEntity(xCoord, yCoord, zCoord) == this && getStackInSlot(slot) == null)
                setInventorySlotContents(slot, refused);
            else StationReturns.defer(this, refused);
        }
        NetworkUtils.afterBlockUse(player);
    }

    /** What a slot is for, as far as hoppers and other automation are concerned. */
    public enum Role {

        /** Takes items, as the station's filter allows; they are not taken back out. */
        INPUT,
        /** Gives out what the station makes or returns; nothing is put in. */
        OUTPUT,
        /** An item worked in place, such as a piece heating or food cooking: it goes in and comes back out. */
        WORK,
        /** Not for automation at all, such as a result the station only shows. */
        NONE;

        boolean takesIn() {
            return this == INPUT || this == WORK;
        }

        boolean givesOut() {
            return this == OUTPUT || this == WORK;
        }
    }

    /** The array the station keeps its slots in. */
    protected abstract ItemStack[] slots();

    /** What the slot is for; every slot takes input unless the station says otherwise. */
    public Role role(int slot) {
        return Role.INPUT;
    }

    /** Whether the item may go into the slot; by default whatever the slot's role lets in. */
    @Override
    public boolean isItemValidForSlot(int slot, ItemStack item) {
        return role(slot).takesIn();
    }

    @Override
    public int[] getAccessibleSlotsFromSide(int side) {
        int count = 0;
        for (int slot = 0; slot < getSizeInventory(); slot++) {
            if (role(slot) != Role.NONE) count++;
        }
        int[] open = new int[count];
        for (int slot = 0, i = 0; slot < getSizeInventory(); slot++) {
            if (role(slot) != Role.NONE) open[i++] = slot;
        }
        return open;
    }

    @Override
    public boolean canInsertItem(int slot, ItemStack item, int side) {
        return role(slot).takesIn() && isItemValidForSlot(slot, item);
    }

    @Override
    public boolean canExtractItem(int slot, ItemStack item, int side) {
        return role(slot).givesOut();
    }

    /** Called after a slot changed through the inventory; nothing by default. */
    public void onInventoryChanged() {}

    /** Transfer one recipe batch from the selected slot. The client only predicts whether the click is handled. */
    protected final boolean placeBatch(EntityPlayer player, ItemStack held, int amount) {
        int selected = player.inventory.currentItem;
        if (selected < 0 || selected >= 9
                || held == null
                || held != player.getHeldItem()
                || amount <= 0
                || held.stackSize < amount
                || getStackInSlot(0) != null)
            return false;
        if (!worldObj.isRemote) {
            ItemStack paid = player.inventory.decrStackSize(selected, amount);
            setInventorySlotContents(0, paid);
        }
        return true;
    }

    protected final boolean canFitOutput(int slot, ItemStack result) {
        return result != null && result.stackSize > 0
                && result.stackSize <= SafeStacks.room(getStackInSlot(slot), result, getInventoryStackLimit());
    }

    /** Burn one unit. A stacked fuel keeps its slot and returns just one container to the world. */
    protected final void spendFuel(int slot) {
        ItemStack container = SafeStacks.containerOf(getStackInSlot(slot));
        if (decrStackSize(slot, 1) == null || container == null) return;
        if (getStackInSlot(slot) == null) setInventorySlotContents(slot, container);
        else StationReturns.drop(this, container);
    }

    @Override
    public int getSizeInventory() {
        return slots().length;
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        return slots()[slot];
    }

    /**
     * Marks the chunk for saving after state changed in place, such as fuel burned or an item heated, without the
     * neighbour and comparator updates of {@link #markDirty()}: cheap enough for every tick.
     */
    protected void saveLater() {
        if (worldObj != null) {
            worldObj.markTileEntityChunkModified(xCoord, yCoord, zCoord, this);
        }
    }

    @Override
    public ItemStack decrStackSize(int slot, int amount) {
        ItemStack taken = InventorySlots.take(slots(), slot, amount);
        if (taken != null) {
            onInventoryChanged();
            markDirty();
        }
        return taken;
    }

    @Override
    public ItemStack getStackInSlotOnClosing(int slot) {
        return InventorySlots.takeAll(slots(), slot);
    }

    @Override
    public void setInventorySlotContents(int slot, ItemStack stack) {
        slots()[slot] = stack;
        onInventoryChanged();
        // Marked for saving here, whoever changed the slot: a window, a hopper or the station itself
        markDirty();
    }

    @Override
    public boolean hasCustomInventoryName() {
        return false;
    }

    @Override
    public int getInventoryStackLimit() {
        return 64;
    }

    /** The station still stands here, and the player is within reach of it. */
    @Override
    public boolean isUseableByPlayer(EntityPlayer player) {
        return worldObj != null && worldObj.getTileEntity(xCoord, yCoord, zCoord) == this
                && player.getDistanceSq(xCoord + 0.5D, yCoord + 0.5D, zCoord + 0.5D) <= 64D;
    }

    @Override
    public void openInventory() {}

    @Override
    public void closeInventory() {}
}
