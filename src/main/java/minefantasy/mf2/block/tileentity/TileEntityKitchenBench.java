package minefantasy.mf2.block.tileentity;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTankInfo;
import net.minecraftforge.fluids.IFluidHandler;

import minefantasy.mf2.api.crafting.GridRecipe;
import minefantasy.mf2.api.crafting.MFRecipes;
import minefantasy.mf2.api.crafting.Requirements;
import minefantasy.mf2.api.crafting.kitchen.CraftingManagerKitchen;
import minefantasy.mf2.api.helpers.FluidContainers;
import minefantasy.mf2.api.helpers.PlayerModeHelper;
import minefantasy.mf2.api.helpers.Sounds;
import minefantasy.mf2.api.helpers.ToolHelper;
import minefantasy.mf2.api.recipe.RecipeId;
import minefantasy.mf2.api.rpg.RPGElements;
import minefantasy.mf2.config.ConfigKitchen;
import minefantasy.mf2.container.ContainerKitchenBench;

public class TileEntityKitchenBench extends TileEntityGridBench implements IFluidHandler {

    public float dirtyProgress;
    public float dirtyMax = ConfigKitchen.dirtyProgressMax;
    /** The water of one wash: a jug's worth. Forge counts a water bottle as a whole bucket. */
    private static final int WASH_WATER = 250;
    private int washWater;
    private static final RecipeId UNLISTED = RecipeId.of("minefantasy2", "kitchen/unlisted");

    public TileEntityKitchenBench() {
        super(MFRecipes.KITCHEN, UNLISTED);
        setContainer(new ContainerKitchenBench(this));
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        super.readFromNBT(nbt);
        dirtyProgress = nbt.getFloat("DirtyProgress");
        washWater = Math.max(0, Math.min(WASH_WATER - 1, nbt.getInteger("WashWater")));
        if (!Float.isFinite(dirtyProgress) || dirtyProgress < 0) dirtyProgress = 0;
    }

    @Override
    public void writeToNBT(NBTTagCompound nbt) {
        super.writeToNBT(nbt);
        nbt.setFloat("DirtyProgress", dirtyProgress);
        nbt.setInteger("WashWater", washWater);
    }

    @Override
    public String getInventoryName() {
        return "gui.kitchenbench.name";
    }

    @Override
    public void updateEntity() {
        if (!worldObj.isRemote) {
            dirtyMax = ConfigKitchen.dirtyProgressMax;
        }
        super.updateEntity();
    }

    public void setContainer(ContainerKitchenBench container) {
        bindMatrix(container);
    }

    @Override
    protected GridRecipe.Found find(InventoryCrafting matrix) {
        return CraftingManagerKitchen.getInstance().find(matrix);
    }

    @Override
    protected boolean acceptsTool(String type) {
        return !ToolHelper.isHands(type) || ToolHelper.isHands(getToolNeeded());
    }

    /**
     * Right-click interaction: crafting hits with the proper tool, washing with a water container.
     */
    public boolean interact(EntityPlayer user) {
        if (user == null || PlayerModeHelper.isSpectator(user)) {
            return false;
        }
        ItemStack held = user.getHeldItem();

        // A portable tank can finish a portion started by a pipe. Registry containers empty whole.
        int minimum = WASH_WATER - washWater;
        if (FluidContainers.amountIn(held, FluidRegistry.WATER) >= minimum) {
            int room = waterNeeded();
            if (!worldObj.isRemote && room > 0) {
                int poured = FluidContainers.drainHeld(
                        user,
                        FluidRegistry.WATER,
                        minimum,
                        FluidContainers.keepsOwn(held) ? room : Integer.MAX_VALUE);
                if (poured > 0) acceptWater(Math.min(room, poured));
            }
            return true;
        }
        return work(user);
    }

    private static float washStrength() {
        return ConfigKitchen.dirtyProgressMax * ConfigKitchen.washStrengthFraction;
    }

    /** How many portions of {@link #WASH_WATER} clean the bench. */
    private int washesNeeded() {
        if (dirtyProgress <= 0F) {
            return 0;
        }
        float strength = washStrength();
        return strength <= 0F ? 1 : (int) Math.ceil(dirtyProgress / strength);
    }

    /** Washes the bench with this many portions of water. */
    private void wash(int portions) {
        if (portions <= 0) {
            return;
        }
        dirtyProgress = Math.max(0F, dirtyProgress - washStrength() * portions);
        Sounds.at(this, "random.splash", 0.75F, 1.0F);
        updateCraftingData();
        markDirty();
    }

    private int waterNeeded() {
        long remaining = (long) washesNeeded() * WASH_WATER - washWater;
        return (int) Math.min(Integer.MAX_VALUE, Math.max(0L, remaining));
    }

    private void acceptWater(int amount) {
        long total = (long) washWater + amount;
        washWater = (int) (total % WASH_WATER);
        int portions = (int) (total / WASH_WATER);
        if (portions > 0) wash(portions);
        else markDirty();
    }

    // region IFluidHandler: accumulates water while dirty, no more than cleans it

    @Override
    public int fill(ForgeDirection from, FluidStack resource, boolean doFill) {
        if (resource == null || resource.getFluid() != FluidRegistry.WATER || resource.amount <= 0) {
            return 0;
        }
        int accepted = Math.min(resource.amount, waterNeeded());
        if (accepted > 0 && doFill && !worldObj.isRemote) acceptWater(accepted);
        return accepted;
    }

    @Override
    public FluidStack drain(ForgeDirection from, FluidStack resource, boolean doDrain) {
        return null;
    }

    @Override
    public FluidStack drain(ForgeDirection from, int maxDrain, boolean doDrain) {
        return null;
    }

    @Override
    public boolean canFill(ForgeDirection from, Fluid fluid) {
        return fluid == FluidRegistry.WATER;
    }

    @Override
    public boolean canDrain(ForgeDirection from, Fluid fluid) {
        return false;
    }

    @Override
    public FluidTankInfo[] getTankInfo(ForgeDirection from) {
        return new FluidTankInfo[] { new FluidTankInfo(
                washWater == 0 ? null : new FluidStack(FluidRegistry.WATER, washWater),
                (int) Math.min(Integer.MAX_VALUE, Math.max(washWater, (long) washesNeeded() * WASH_WATER))) };
    }

    // endregion

    @Override
    public boolean isDirty() {
        return dirtyProgress >= dirtyMax;
    }

    public float getDirtyMax() {
        return dirtyMax;
    }

    public void setDirtyMax(float max) {
        dirtyMax = max;
    }

    @Override
    protected boolean finish(EntityPlayer user, ItemStack result) {
        float dirt = dirtFor(user);
        if (!super.finish(user, result)) return false;
        dirtyProgress += dirt;
        saveLater();
        return true;
    }

    /**
     * More provisioning skill means less mess.
     */
    private float dirtFor(EntityPlayer user) {
        float amount = activeRecipe == null ? 0F : activeRecipe.getDirtyAmount();
        if (amount <= 0 || skillUsed == null || user == null) return amount;
        float maxLevel = skillUsed.getMaxLevel();
        float level = RPGElements.getLevel(user, skillUsed);
        float levelMod = maxLevel > 0 ? (level / maxLevel) : 0F;
        float reduction = amount / ConfigKitchen.dirtyProgressSkillModifier * levelMod;
        return Math.max(0F, amount - reduction);
    }

    public int getToolTierNeeded() {
        return 0;
    }

    @Override
    public int getBenchTierNeeded() {
        return -1;
    }

    @Override
    public Requirements.Rules getRules() {
        return Requirements.KITCHEN;
    }

    @Override
    protected NBTTagCompound describe() {
        NBTTagCompound nbt = super.describe();
        nbt.setFloat("DirtyProgress", dirtyProgress);
        nbt.setFloat("DirtyMax", dirtyMax);
        return nbt;
    }

    @Override
    public void show(NBTTagCompound state) {
        super.show(state);
        dirtyProgress = state.getFloat("DirtyProgress");
        dirtyMax = state.getFloat("DirtyMax");
    }

    public int getDirtyBar(int i) {
        float max = dirtyMax;
        if (max <= 0) {
            return 0;
        }
        return (int) Math.ceil((i * dirtyProgress) / max);
    }

}
