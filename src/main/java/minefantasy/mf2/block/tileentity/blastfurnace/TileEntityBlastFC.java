package minefantasy.mf2.block.tileentity.blastfurnace;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.ISidedInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;

import minefantasy.mf2.api.crafting.MFRecipes;
import minefantasy.mf2.api.crafting.MineFantasyFuels;
import minefantasy.mf2.api.helpers.SafeStacks;
import minefantasy.mf2.api.recipe.CheckResult;
import minefantasy.mf2.api.recipe.CraftPlan;
import minefantasy.mf2.api.recipe.ProcessRecipe;
import minefantasy.mf2.api.recipe.RecipeEntry;
import minefantasy.mf2.api.refine.ISmokeCarrier;
import minefantasy.mf2.api.refine.SmokeMechanics;
import minefantasy.mf2.block.list.BlockListMF;
import minefantasy.mf2.block.tileentity.InventorySlots;
import minefantasy.mf2.block.tileentity.TileEntityStation;
import minefantasy.mf2.mechanics.ActionOwner;
import minefantasy.mf2.util.MFLogUtil;

public class TileEntityBlastFC extends TileEntityStation implements ISidedInventory, ISmokeCarrier {

    public int ticksExisted;
    public boolean isBuilt = false;
    /** Not saved: the bricks may change while the chunk is unloaded, so the first tick looks at them again */
    private boolean builtChecked;
    public int fireTime;
    private final ActionOwner owner = new ActionOwner();
    public int tempUses;
    protected ItemStack[] items = new ItemStack[2];
    protected int smokeStorage;
    protected Random rand = new Random();

    public static boolean isCarbon(ItemStack item) {
        return MineFantasyFuels.isCarbon(item);
    }

    public static boolean isFlux(ItemStack item) {
        return true;
    }

    public static boolean isInput(ItemStack item) {
        return MFRecipes.accepts(MFRecipes.BLAST_FURNACE, item);
    }

    protected static ItemStack getResult(ItemStack input) {
        RecipeEntry<ProcessRecipe> entry = MFRecipes.find(MFRecipes.BLAST_FURNACE, input);
        return entry == null ? null : entry.getRecipe().getOutput();
    }

    /** Reads the shaft's next product without spending carbon charges or checking its surrounding blocks. */
    public CheckResult inspectWork() {
        if (getSizeInventory() < 2) return CheckResult.failure(CheckResult.Reason.MISSING_INPUT);
        if (!isBuilt) return CheckResult.failure(CheckResult.Reason.of("not_built"));
        ItemStack input = getStackInSlot(1);
        if (input == null) return CheckResult.failure(CheckResult.Reason.MISSING_INPUT);
        if (!hasCarbon()) {
            return CheckResult.failure(CheckResult.Reason.of("carbon", 0, 1));
        }
        CraftPlan plan = smeltPlan(input);
        return plan == null ? CheckResult.failure(CheckResult.Reason.NO_RECIPE) : CheckResult.success(plan);
    }

    private ItemStack cachedInput;
    private CraftPlan cachedPlan;
    private long cachedGeneration = -1;

    private boolean hasCarbon() {
        return tempUses > 0 || isCarbon(getStackInSlot(0));
    }

    /** The HUD uses the cached structure. Before starting or paying, check the actual bricks. */
    CraftPlan readyPlan() {
        ItemStack input = getStackInSlot(1);
        if (input == null || !hasCarbon()) return null;
        CraftPlan plan = smeltPlan(input);
        return plan != null && getIsBuilt() ? plan : null;
    }

    private CraftPlan smeltPlan(ItemStack input) {
        long generation = MFRecipes.BLAST_FURNACE.published().getGeneration();
        if (generation != cachedGeneration || !ItemStack.areItemStacksEqual(cachedInput, input)) {
            RecipeEntry<ProcessRecipe> entry = MFRecipes.find(MFRecipes.BLAST_FURNACE, input);
            cachedPlan = entry == null ? null
                    : CraftPlan.builder(entry.getId(), generation).use(1, entry.getRecipe().getInput(), input)
                            .product(entry.getRecipe().getOutput()).build();
            cachedInput = input.copy();
            cachedGeneration = generation;
        }
        return cachedPlan;
    }

    @Override
    public void updateEntity() {
        super.updateEntity();
        ++ticksExisted;
        if (!builtChecked) updateBuild();
        int dropFrequency = 5;

        if (!worldObj.isRemote && ticksExisted % dropFrequency == 0) {
            TileEntity neighbour = worldObj.getTileEntity(xCoord, yCoord - 1, zCoord);
            if (neighbour instanceof TileEntityBlastFC && !(neighbour instanceof TileEntityBlastFH)) {
                interact((TileEntityBlastFC) neighbour);
            }
        }
        if (ticksExisted % 200 == 0) {
            updateBuild();
        }
        if (smokeStorage > 0) {
            SmokeMechanics.emitSmokeFromCarrier(worldObj, xCoord, yCoord, zCoord, this, 5);
        }
        if (!worldObj.isRemote && smokeStorage > getMaxSmokeStorage() && rand.nextInt(1000) == 0) {
            explodeFromSmoke();
        }
    }

    /**
     * The blast of a furnace choked with smoke, attributed to its owner so protection weighs the owner's rights. With
     * no owner known no one's rights can be asked, so it neither breaks nor sets alight anything: vanilla sets fire
     * apart from breaking, so both are turned off.
     */
    public void explodeFromSmoke() {
        EntityPlayer cause = owner();
        boolean changesWorld = cause != null;
        worldObj.newExplosion(cause, xCoord + 0.5D, yCoord + 0.5D, zCoord + 0.5D, 5F, changesWorld, changesWorld);
    }

    /**
     * Records the builder, so the smoke-overload blast is attributed to the owner rather than to whoever happens to
     * stand nearby and protection plugins evaluate the right permissions. Called from the block on placement.
     */
    public void setOwner(EntityPlayer player) {
        owner.set(player);
        saveLater();
    }

    /**
     * The player the furnace acts for, whose rights protection weighs for what it does to the world: the owner when
     * online, otherwise a stand-in with the owner's profile, as machines act for absent owners. None when no owner is
     * known, and then the furnace changes nothing around it that needs rights.
     */
    public EntityPlayer owner() {
        return owner.resolve(worldObj, xCoord, yCoord, zCoord);
    }

    protected void interact(TileEntityBlastFC tile) {
        if (!tile.builtChecked) tile.updateBuild();
        if (!tile.isBuilt) return;

        ItemStack carbon = getStackInSlot(0);
        if (carbon != null && carbon.stackSize > 0 && tile.getStackInSlot(0) == null && isCarbon(carbon)) {
            tile.setInventorySlotContents(0, decrStackSize(0, 1));
        }

        ItemStack ore = getStackInSlot(1);
        if (ore == null || ore.stackSize <= 0) return;
        ItemStack below = tile.getStackInSlot(1);
        if (below != null
                && (!SafeStacks.sameKind(ore, below) || MFRecipes.find(MFRecipes.BLAST_FURNACE, below) != null))
            return;

        // Move one complete recipe, or finish a partial batch left in the lower chamber.
        int present = below == null ? 0 : below.stackSize;
        int limit = Math.min(tile.getInventoryStackLimit(), ore.getMaxStackSize());
        if (present < 0 || present >= limit) return;
        ItemStack batch = ore.copy();
        batch.stackSize = present + Math.min(limit - present, ore.stackSize);
        RecipeEntry<ProcessRecipe> entry = MFRecipes.find(MFRecipes.BLAST_FURNACE, batch);
        if (entry == null) return;
        batch.stackSize = entry.getRecipe().getInput().getAmount();
        int needed = batch.stackSize - present;
        if (needed <= 0 || needed > ore.stackSize) return;
        decrStackSize(1, needed);
        tile.setInventorySlotContents(1, batch);
    }

    public void updateBuild() {
        isBuilt = getIsBuilt();
        builtChecked = true;
    }

    protected boolean getIsBuilt() {
        return (isFirebrick(-1, 0, 0) && isFirebrick(1, 0, 0) && isFirebrick(0, 0, -1) && isFirebrick(0, 0, 1));
    }

    protected boolean isFirebrick(int x, int y, int z) {
        Block block = worldObj.getBlock(xCoord + x, yCoord + y, zCoord + z);
        if (block != null) {
            return block == BlockListMF.firebricks;
        }
        return false;
    }

    protected boolean isAir(int x, int y, int z) {
        return !worldObj.isBlockNormalCubeDefault(xCoord + x, yCoord + y, zCoord + z, false);
    }

    @Override
    public void writeToNBT(NBTTagCompound nbt) {
        super.writeToNBT(nbt);

        owner.writeToNBT(nbt);
        nbt.setInteger("fireTime", fireTime);
        nbt.setInteger("CarbonUses", tempUses);
        nbt.setInteger("ticksExisted", ticksExisted);
        nbt.setInteger("StoredSmoke", smokeStorage);
        InventorySlots.write(nbt, "Items", items);
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        super.readFromNBT(nbt);

        owner.readFromNBT(nbt);
        fireTime = nbt.getInteger("fireTime");
        tempUses = nbt.getInteger("CarbonUses");
        ticksExisted = nbt.getInteger("ticksExisted");
        smokeStorage = nbt.getInteger("StoredSmoke");
        items = InventorySlots.read(nbt, "Items", items.length);
    }

    @Override
    public String getInventoryName() {
        return "gui.blastfurnace.name";
    }

    @Override
    public boolean isItemValidForSlot(int slot, ItemStack item) {
        if (slot == 0) {
            return isCarbon(item);
        }
        return slot == 1 && isInput(item);
    }

    @Override
    public int[] getAccessibleSlotsFromSide(int side) {
        return side == 1 ? new int[] { 0, 1 } : new int[] {};
    }

    @Override
    public boolean canInsertItem(int slot, ItemStack item, int side) {
        return side == 1 && isItemValidForSlot(slot, item);
    }

    @Override
    public boolean canExtractItem(int slot, ItemStack item, int side) {
        return false;
    }

    @Override
    public int getSmokeValue() {
        return smokeStorage;
    }

    @Override
    public void setSmokeValue(int smoke) {
        smokeStorage = smoke;
    }

    @Override
    public int getMaxSmokeStorage() {
        return 10;
    }

    @Override
    public boolean canAbsorbIndirect() {
        return false;
    }

    public boolean shouldRemoveCarbon() {
        if (tempUses > 0) {
            --tempUses;
            saveLater();
            MFLogUtil.logDebug("Decr Carbon Uses: " + tempUses);
            return false;
        } else {
            int carb = MineFantasyFuels.getCarbon(getStackInSlot(0)) - 1;
            if (carb > 0) {
                tempUses = carb;
                saveLater();
                MFLogUtil.logDebug("Set Carbon Uses: " + tempUses);
            }
            return true;
        }
    }

    @Override
    protected ItemStack[] slots() {
        return items;
    }
}
