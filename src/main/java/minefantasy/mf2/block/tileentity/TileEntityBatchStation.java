package minefantasy.mf2.block.tileentity;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import minefantasy.mf2.api.crafting.MFRecipeKeys;
import minefantasy.mf2.api.recipe.CraftPlan;

/** A single batch is placed, worked and collected in slot zero. Other slots are previews only. */
public abstract class TileEntityBatchStation extends TileEntityStation {

    public ItemStack[] items;
    public float progress;
    public float maxProgress;
    final CraftState craft = new CraftState();
    private boolean refreshPending;
    private boolean finishing;

    protected TileEntityBatchStation(int size) {
        items = new ItemStack[size];
    }

    public abstract void updateRecipe();

    @Override
    public void updateEntity() {
        super.updateEntity();
        refreshBatch();
    }

    protected final boolean beginInteraction(EntityPlayer player) {
        if (!canWorkHere(player) || finishing) return false;
        refreshBatch();
        return true;
    }

    protected final void takeBatch(EntityPlayer player) {
        takeFromStation(player, 0);
        refreshBatch();
    }

    private void refreshBatch() {
        if (refreshPending && !finishing) updateRecipe();
    }

    protected final void bindBatch(CraftPlan plan) {
        refreshPending = false;
        maxProgress = plan == null ? 0F : plan.require(MFRecipeKeys.TIME, 0F);
        boolean wasRunning = craft.isRunning();
        if (!craft.follow(plan)) {
            if ((wasRunning || plan != null || progress != 0) && worldObj != null && !worldObj.isRemote) saveLater();
            progress = 0;
        }
        sendState(false);
    }

    /** Close this batch before spawning returns. A callback must not finish the same work twice. */
    protected final boolean finishBatch(CraftPlan plan) {
        if (finishing || worldObj == null || worldObj.isRemote || plan == null) return false;
        finishing = true;
        try {
            progress = 0;
            saveLater();
            return applyInPlace(plan);
        } finally {
            finishing = false;
            updateRecipe();
        }
    }

    /**
     * A hopper can restore the original stack immediately after taking one item. Wait for that rollback before
     * discarding work or sending an empty slot.
     */
    @Override
    public void onInventoryChanged() {
        refreshPending = worldObj != null && !worldObj.isRemote;
    }

    @Override
    public void setInventorySlotContents(int slot, ItemStack stack) {
        super.setInventorySlotContents(slot, stack);
        refreshBatch();
    }

    public int getProgressBar(int i) {
        if (maxProgress <= 0) return 0;
        return Math.max(0, Math.min(i, (int) (i / maxProgress * progress)));
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        super.readFromNBT(nbt);
        progress = nbt.getFloat("Progress");
        craft.read(nbt);
        refreshPending = false;
        maxProgress = nbt.getFloat("maxProgress");
        if (!Float.isFinite(maxProgress) || maxProgress < 0) maxProgress = 0;
        if (!craft.isRunning() || !Float.isFinite(progress) || progress < 0 || progress >= maxProgress) progress = 0;

        items = InventorySlots.read(nbt, "Items", items.length);
        if (items[0] == null) {
            craft.follow(null);
            progress = maxProgress = 0;
        }
    }

    @Override
    public void writeToNBT(NBTTagCompound nbt) {
        super.writeToNBT(nbt);
        nbt.setFloat("Progress", items[0] == null ? 0 : progress);
        craft.write(nbt);
        nbt.setFloat("maxProgress", items[0] == null ? 0 : maxProgress);

        InventorySlots.write(nbt, "Items", items);
    }

    @Override
    public int getInventoryStackLimit() {
        return 1;
    }

    @Override
    public boolean isItemValidForSlot(int slot, ItemStack item) {
        return false;
    }

    @Override
    protected ItemStack[] slots() {
        return items;
    }

    @Override
    public Role role(int slot) {
        return slot == 0 ? Role.WORK : Role.NONE;
    }
}
