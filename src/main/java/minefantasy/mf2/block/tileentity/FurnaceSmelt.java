package minefantasy.mf2.block.tileentity;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import minefantasy.mf2.api.crafting.MFRecipes;
import minefantasy.mf2.api.recipe.CraftPlan;
import minefantasy.mf2.api.recipe.RunningCraft;

/** One independent furnace batch. Only its earned work and recipe binding survive a reload. */
final class FurnaceSmelt {

    private static final int CACHE_TICKS = 20;
    private final RunningCraft running = new RunningCraft();
    private int work;

    private CraftPlan plan;
    private ItemStack input;
    private long time = -1;
    private long generation;
    private boolean built;
    private int tier;

    CraftPlan lookup(TileEntityBigFurnace furnace, int slot, int output) {
        long now = furnace.getWorldObj().getTotalWorldTime();
        long current = MFRecipes.BIG_FURNACE.published().getGeneration();
        ItemStack stack = furnace.getStackInSlot(slot);
        if (time < 0 || now < time
                || now - time >= CACHE_TICKS
                || generation != current
                || built != furnace.built
                || tier != furnace.getTier()
                || !ItemStack.areItemStacksEqual(input, stack)) {
            plan = furnace.buildPlanFor(slot, output);
            input = stack == null ? null : stack.copy();
            time = now;
            generation = current;
            built = furnace.built;
            tier = furnace.getTier();
        }
        return plan;
    }

    boolean holds(CraftPlan current) {
        return running.holds(current);
    }

    boolean bind(CraftPlan current) {
        if (current == null ? !running.isRunning() : holds(current)) return false;
        running.start(current);
        work = 0;
        return true;
    }

    int work() {
        return work;
    }

    void advance(int heat) {
        work += heat;
    }

    void read(NBTTagCompound nbt, String key, int limit) {
        time = -1;
        NBTTagCompound saved = nbt.getCompoundTag(key);
        running.read(saved);
        work = running.isRunning() ? Math.max(0, Math.min(limit, saved.getInteger("Work"))) : 0;
    }

    void write(NBTTagCompound nbt, String key) {
        if (!running.isRunning()) {
            nbt.removeTag(key);
            return;
        }
        NBTTagCompound saved = new NBTTagCompound();
        running.write(saved);
        saved.setInteger("Work", work);
        nbt.setTag(key, saved);
    }
}
