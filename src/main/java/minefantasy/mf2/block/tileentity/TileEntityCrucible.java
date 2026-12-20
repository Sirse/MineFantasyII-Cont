package minefantasy.mf2.block.tileentity;

import java.util.Arrays;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.BlockEndPortalFrame;
import net.minecraft.block.material.Material;
import net.minecraft.init.Blocks;
import net.minecraft.inventory.ISidedInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;

import minefantasy.mf2.api.crafting.IHeatUser;
import minefantasy.mf2.api.crafting.MFRecipes;
import minefantasy.mf2.api.crafting.Requirements;
import minefantasy.mf2.api.heating.AmbientTemperature;
import minefantasy.mf2.api.helpers.SafeStacks;
import minefantasy.mf2.api.helpers.Sounds;
import minefantasy.mf2.api.helpers.Tiles;
import minefantasy.mf2.api.recipe.CheckResult;
import minefantasy.mf2.api.recipe.CraftPlan;
import minefantasy.mf2.api.recipe.RecipeEntry;
import minefantasy.mf2.api.refine.Alloy;
import minefantasy.mf2.api.refine.AlloyRecipes;
import minefantasy.mf2.api.refine.SmokeMechanics;
import minefantasy.mf2.block.list.BlockListMF;
import minefantasy.mf2.block.refining.BlockCrucible;
import minefantasy.mf2.block.tileentity.blastfurnace.TileEntityBlastFH;

public class TileEntityCrucible extends TileEntityContainerStation implements ISidedInventory, IHeatUser {

    // Constants
    private static final int GRID_SLOT_COUNT = 9;
    private static final int OUTPUT_SLOT = GRID_SLOT_COUNT;
    private static final int INVENTORY_SIZE = OUTPUT_SLOT + 1;
    private static final float BASE_PROGRESS_MAX = 400F;
    private static final float ADVANCED_PROGRESS_MAX = 2000F;
    private static final float SMELT_TEMPERATURE_THRESHOLD = 600F;
    /** Config multiplier of how long a smelt takes. */
    public static float smeltTime = 1F;

    private final int[] gridSlots = new int[] { 0, 1, 2, 3, 4, 5, 6, 7, 8 };
    private final int[] outputSlots = new int[] { OUTPUT_SLOT };
    private final int[] allSlots = new int[] { 0, 1, 2, 3, 4, 5, 6, 7, 8, 9 };

    private int cachedTier = -1;
    private boolean cachedCoated;

    public float progress = 0;
    public float progressMax = BASE_PROGRESS_MAX;
    public float temperature;
    private ItemStack[] inventory = new ItemStack[INVENTORY_SIZE];
    private final Random rand = new Random();
    private ItemStack cachedRecipeOutput;
    private final CraftState craft = new CraftState();
    private int[] cachedRequiredAmounts;
    private long cachedRecipeVersion = -1;
    /**
     * Set whenever the contents change before a world is available (NBT load); cleared on the next server tick
     */
    private boolean recipeCacheDirty = true;

    public TileEntityCrucible() {
        super(GRID_SLOT_COUNT);
    }

    @Override
    public void updateEntity() {
        super.updateEntity();

        if (!worldObj.isRemote && recipeCacheDirty) updateCachedRecipe();

        if (cachedTier < 0) {
            refreshStructureCache();
        }

        if (worldObj.isRemote) {
            if (this.getTier() >= 2 && rand.nextInt(8) == 0) {
                spawnStructureParticles();
            }
            return;
        }

        float workingHeat = getWorkingHeat();
        boolean wasHot = workingHeat > 0;
        this.temperature = getTemperature(workingHeat);
        this.progressMax = ((getTier() >= 2) ? ADVANCED_PROGRESS_MAX : BASE_PROGRESS_MAX) * smeltTime;

        float before = progress;
        if (wasHot && canSmelt(workingHeat)) {
            updateSmelting(workingHeat);
        } else {
            progress = 0;
        }

        if (before != progress) saveLater();

        if (progress > 0 && rand.nextInt(4) == 0
                && !SmokeMechanics.isOutside(worldObj, xCoord, yCoord, zCoord)
                && this.getTier() < 2) {
            SmokeMechanics.emitSmokeIndirect(worldObj, xCoord, yCoord, zCoord, 1);
        }

        // Mythic and master crucibles are lit by their coating, when used, not by heat
        Block block = worldObj.getBlock(xCoord, yCoord, zCoord);
        if (getTier() < 2 && block instanceof BlockCrucible && ((BlockCrucible) block).isActive != wasHot) {
            BlockCrucible.updateFurnaceBlockState(wasHot, worldObj, xCoord, yCoord, zCoord);
        }
    }

    private void updateSmelting(float workingHeat) {
        progress += (workingHeat / SMELT_TEMPERATURE_THRESHOLD);
        if (progress >= progressMax) {
            progress = 0;
            if (smeltItem(workingHeat) && isAuto()) {
                onAutoSmelt();
            }
        }
    }

    private void onAutoSmelt() {
        Sounds.at(this, "random.fizz", 1.0F, 1.0F);
        Sounds.at(this, "random.piston.out", 1.0F, 1.0F);
    }

    public void smeltItem() {
        if (!worldObj.isRemote) smeltItem(getWorkingHeat());
    }

    private boolean smeltItem(float workingHeat) {
        if (!canSmelt(workingHeat)) {
            return false;
        }

        // The grid pays what the alloy owes per slot; containers go back to their slot or drop off the crucible
        CraftPlan plan = resolvePlan();
        if (!craft.holds(plan)) {
            progress = 0;
            craft.follow(plan);
            saveLater();
            return false;
        }
        if (!applyWithReturns(plan)) return false;
        onInventoryChanged();
        return true;
    }

    private void spawnStructureParticles() {
        spawnParticle(-3, 0, 0);
        spawnParticle(3, 0, 0);
        spawnParticle(0, 0, -3);
        spawnParticle(0, 0, 3);
    }

    private void spawnParticle(int x, int y, int z) {
        this.worldObj
                .spawnParticle("portal", xCoord + x + 0.5D, yCoord + y + 0.5D, zCoord + z + 0.5D, 0.0D, -0.5D, 0.0D);
    }

    private boolean canSmelt(float workingHeat) {
        ensureRecipeIsCurrent();
        return smeltingProblem(workingHeat) == null;
    }

    /** The furnace owns the overflow. Never mutate its stack or expose an input slot to the transfer. */
    public ItemStack acceptBlastOutput(ItemStack result) {
        if (worldObj.isRemote || result == null || result.getItem() == null || result.stackSize <= 0) return result;
        ItemStack existing = getStackInSlot(OUTPUT_SLOT);
        int moved = Math.min(result.stackSize, SafeStacks.room(existing, result, getInventoryStackLimit()));
        if (moved == 0) return result;
        ItemStack merged = existing == null ? result.copy() : existing.copy();
        merged.stackSize = moved + (existing == null ? 0 : existing.stackSize);
        setInventorySlotContents(OUTPUT_SLOT, merged);
        if (moved == result.stackSize) return null;
        ItemStack remainder = result.copy();
        remainder.stackSize -= moved;
        return remainder;
    }

    /** Reads the last recipe lookup; a reload waits for the next normal station update. */
    public ItemStack getShownResult() {
        return !recipeCacheDirty && cachedRecipeVersion == AlloyRecipes.getVersion() && cachedRecipeOutput != null
                ? cachedRecipeOutput.copy()
                : null;
    }

    /** HUD inspection must not rebuild the recipe or scan the structure. */
    public CheckResult.Reason getWorkProblem() {
        if (recipeCacheDirty || cachedTier < 0 || cachedRecipeVersion != AlloyRecipes.getVersion()) {
            return CheckResult.Reason.of("checking");
        }
        if (!hasRequiredStructure()) {
            return CheckResult.Reason.of("not_built");
        }
        return cachedRecipeOutput == null ? CheckResult.Reason.NO_RECIPE : smeltingProblem(sourceHeat());
    }

    private CheckResult.Reason smeltingProblem(float workingHeat) {
        if (cachedRecipeOutput == null) {
            return CheckResult.Reason.NO_RECIPE;
        }
        if (workingHeat <= 0) {
            return CheckResult.Reason.of("no_heat");
        }
        for (int slot = 0; slot < GRID_SLOT_COUNT; slot++) {
            if (inventory[slot] != null && inventory[slot].stackSize < getRequiredAmount(slot)) {
                return CheckResult.Reason.MISSING_INPUT;
            }
        }
        return canFitOutput(OUTPUT_SLOT, cachedRecipeOutput) ? null : CheckResult.Reason.OUTPUT_FULL;
    }

    void updateCachedRecipe() {
        recipeCacheDirty = false;
        if (!craft.follow(resolvePlan()) && progress != 0) {
            progress = 0;
            saveLater();
        }
    }

    private CraftPlan resolvePlan() {
        ItemStack[] inputs = Arrays.copyOf(inventory, GRID_SLOT_COUNT);

        RecipeEntry<Alloy> entry = AlloyRecipes.find(inputs);
        Alloy alloy = entry == null ? null : entry.getRecipe();
        if (alloy != null && Requirements.CRUCIBLE.stationFits(getTier(), alloy.getLevel())) {
            this.cachedRecipeOutput = alloy.getRecipeOutput();
            this.cachedRequiredAmounts = alloy.getRequiredAmounts(inputs);
        } else {
            this.cachedRecipeOutput = null;
            this.cachedRequiredAmounts = null;
        }
        this.cachedRecipeVersion = AlloyRecipes.getVersion();
        if (cachedRecipeOutput == null) return null;
        CraftPlan.Builder plan = CraftPlan
                .builder(entry.getId(), MFRecipes.ALLOY.published().getGeneration(), OUTPUT_SLOT);
        GridProject.addGrid(plan, this, GRID_SLOT_COUNT, cachedRequiredAmounts, false);
        return plan.output(cachedRecipeOutput).build();
    }

    /**
     * The cache only refreshes on inventory changes, so a script reload could leave a loaded crucible smelting a recipe
     * that no longer exists. Comparing a registry stamp costs one int per tick instead of a full rescan.
     */
    private void ensureRecipeIsCurrent() {
        if (recipeCacheDirty || cachedRecipeVersion != AlloyRecipes.getVersion()) {
            updateCachedRecipe();
        }
    }

    private int getRequiredAmount(int slot) {
        if (cachedRequiredAmounts != null && slot >= 0 && slot < cachedRequiredAmounts.length) {
            return Math.max(1, cachedRequiredAmounts[slot]);
        }
        return 1;
    }

    @Override
    public Block getBlockType() {
        if (worldObj == null) {
            return Blocks.air;
        }
        return super.getBlockType();
    }

    public int getTier() {
        if (cachedTier < 0) {
            refreshStructureCache();
        }
        return Math.max(0, cachedTier);
    }

    @Override
    public void updateContainingBlockInfo() {
        super.updateContainingBlockInfo();
        cachedTier = -1;
    }

    /** Called by the block when a neighbour changes, so an added or removed firebrick counts at once */
    public void onNeighborChanged() {
        refreshStructureCache();
    }

    private void refreshStructureCache() {
        Block block = this.getBlockType();
        if (block == null || block == Blocks.air) {
            // Chunk not loaded/ready yet: retry next tick instead of caching a bogus tier
            cachedTier = -1;
            cachedCoated = false;
            return;
        }
        cachedTier = block instanceof BlockCrucible ? ((BlockCrucible) block).tier : 0;
        cachedCoated = cachedTier < 2 && computeCoated();
    }

    public boolean isAuto() {
        Block block = this.getBlockType();
        if (block instanceof BlockCrucible) {
            return ((BlockCrucible) block).isAuto;
        }
        return false;
    }

    public float getTemperature() {
        return getTemperature(getWorkingHeat());
    }

    private float getTemperature(float workingHeat) {
        if (workingHeat <= 0) return getAmbientTemperature();
        if (getTier() >= 2) return workingHeat;
        Material material = worldObj.getBlock(xCoord, yCoord - 1, zCoord).getMaterial();
        if (material == Material.fire || material == Material.lava) return workingHeat;
        return Math.max(getAmbientTemperature(), workingHeat);
    }

    private boolean hasRequiredStructure() {
        return getTier() < 1 || isCoated();
    }

    /** Processing speed uses source heat, never a difference from the current weather. */
    public float getWorkingHeat() {
        return hasRequiredStructure() ? sourceHeat() : 0F;
    }

    private float sourceHeat() {
        if (getTier() >= 2) return 5000F;
        Material material = worldObj.getBlock(xCoord, yCoord - 1, zCoord).getMaterial();
        if (material == Material.fire) return 250F;
        if (material == Material.lava) return 750F;
        TileEntityForge forge = Tiles.get(worldObj, xCoord, yCoord - 1, zCoord, TileEntityForge.class);
        return forge == null ? 0F : Math.min(forge.getWorkingHeat(), 2500F);
    }

    private float getAmbientTemperature() {
        return AmbientTemperature.get(worldObj, xCoord, yCoord, zCoord);
    }

    public boolean isCoated() {
        if (cachedTier < 0) {
            refreshStructureCache();
        }
        // The eyes sit in frames out of neighbour reach, and inserting one notifies nobody: read them every time
        if (cachedTier >= 2) return computeCoated();
        return cachedCoated;
    }

    private boolean computeCoated() {
        if (this.getTier() >= 2) {
            return isEnderAlter(-1, -1, -3) && isEnderAlter(-1, -1, 3)
                    && isEnderAlter(-3, -1, -1)
                    && isEnderAlter(3, -1, -1)
                    && isEnderAlter(1, -1, -3)
                    && isEnderAlter(1, -1, 3)
                    && isEnderAlter(-3, -1, 1)
                    && isEnderAlter(3, -1, 1);
        }
        return isFirebrick(0, 0, -1) && isFirebrick(0, 0, 1) && isFirebrick(-1, 0, 0) && isFirebrick(1, 0, 0);
    }

    private boolean isFirebrick(int x, int y, int z) {
        return worldObj.getBlock(xCoord + x, yCoord + y, zCoord + z) == BlockListMF.firebricks;
    }

    private boolean isEnderAlter(int x, int y, int z) {
        Block block = worldObj.getBlock(xCoord + x, yCoord + y, zCoord + z);
        int meta = worldObj.getBlockMetadata(xCoord + x, yCoord + y, zCoord + z);
        return block == Blocks.end_portal_frame && BlockEndPortalFrame.isEnderEyeInserted(meta);
    }

    @Override
    public void writeToNBT(NBTTagCompound nbt) {
        super.writeToNBT(nbt);
        craft.write(nbt);
        nbt.setFloat("progress", progress);
        nbt.setFloat("progressMax", progressMax);

        writeReturns(nbt, inventory);
        InventorySlots.write(nbt, "Items", inventory);
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        super.readFromNBT(nbt);
        craft.read(nbt);
        progress = nbt.getFloat("progress");
        progressMax = nbt.getFloat("progressMax");

        inventory = InventorySlots.read(nbt, "Items", inventory.length);
        readReturns(nbt, inventory);
        // The world is assigned after readFromNBT, so the recipe cannot be resolved yet: just mark the cache
        // stale and let the first server tick rebuild it.
        recipeCacheDirty = true;
    }

    public void onInventoryChanged() {
        if (worldObj == null) {
            // Called from readFromNBT before the tile is added to the world
            recipeCacheDirty = true;
            return;
        }
        if (!worldObj.isRemote) {
            updateCachedRecipe();
        }
    }

    @Override
    public String getInventoryName() {
        return "gui.crucible.name";
    }

    @Override
    public boolean isItemValidForSlot(int slot, ItemStack item) {
        return slot >= 0 && slot < GRID_SLOT_COUNT;
    }

    private boolean isBlastOutput() {
        if (worldObj == null) {
            return false;
        }
        return Tiles.is(worldObj, xCoord, yCoord + 1, zCoord, TileEntityBlastFH.class);
    }

    @Override
    public int[] getAccessibleSlotsFromSide(int side) {
        if (isBlastOutput() || side == 0 && isAuto()) {
            return allSlots;
        }
        return side == 0 ? outputSlots : gridSlots;
    }

    @Override
    public boolean canInsertItem(int slot, ItemStack item, int side) {
        return !(side == 0 && isAuto()) && !isBlastOutput()
                && isItemValidForSlot(slot, item)
                && !isReturned(slot, inventory[slot]);
    }

    @Override
    public boolean canExtractItem(int slot, ItemStack item, int side) {
        return isAuto() && (slot == OUTPUT_SLOT || isReturned(slot, item));
    }

    @Override
    public boolean canAccept(TileEntity tile) {
        return tile instanceof TileEntityForge;
    }

    @Override
    protected ItemStack[] slots() {
        return inventory;
    }
}
