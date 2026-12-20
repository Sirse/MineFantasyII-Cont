package minefantasy.mf2.block.tileentity;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.StatCollector;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTankInfo;
import net.minecraftforge.fluids.IFluidHandler;

import minefantasy.mf2.api.crafting.GridRecipe;
import minefantasy.mf2.api.crafting.MFRecipeKeys;
import minefantasy.mf2.api.crafting.MFRecipes;
import minefantasy.mf2.api.crafting.Requirements;
import minefantasy.mf2.api.crafting.kitchen.CraftingManagerKitchen;
import minefantasy.mf2.api.helpers.FluidContainers;
import minefantasy.mf2.api.helpers.PlayerModeHelper;
import minefantasy.mf2.api.helpers.Sounds;
import minefantasy.mf2.api.helpers.ToolHelper;
import minefantasy.mf2.api.knowledge.ResearchLogic;
import minefantasy.mf2.api.recipe.CheckResult;
import minefantasy.mf2.api.recipe.CraftPlan;
import minefantasy.mf2.api.recipe.Diagnosis;
import minefantasy.mf2.api.recipe.RecipeId;
import minefantasy.mf2.api.rpg.RPGElements;
import minefantasy.mf2.api.rpg.Skill;
import minefantasy.mf2.config.ConfigKitchen;
import minefantasy.mf2.container.ContainerKitchenBench;

public class TileEntityKitchenBench extends TileEntityStation
        implements GridProject.Bench, CraftBench, Diagnosis.Source, IFluidHandler {

    public final int width = 4;
    public final int height = 4;
    public float progressMax;
    public float progress;
    public float dirtyProgress;
    public float dirtyMax = ConfigKitchen.dirtyProgressMax;
    private float pendingDirtyAmount;
    private ItemStack[] inventory;
    private Random rand = new Random();
    private int ticksExisted;
    private ContainerKitchenBench syncBench;
    private InventoryCrafting craftMatrix;
    /** The water of one wash: a jug's worth. Forge counts a water bottle as a whole bucket. */
    private static final int WASH_WATER = 250;
    private int washWater;
    private String toolTypeRequired = ToolHelper.HANDS;
    private String craftSound = "step.wood";
    private String researchRequired = "";
    private Skill skillUsed;
    private boolean resetRecipe = false;
    ItemStack recipe;
    private GridRecipe activeRecipe;
    /** The id of the recipe the grid holds, as the lookup found it. */
    private RecipeId activeId;
    /** The project read from the save, checked on the first recipe update after loading. */
    /** The craft the grid holds, worked out in full; the HUD, the save and finishing all read it. */
    CraftPlan project;
    /** The project the progress belongs to, kept across saves, and what watchers last got. */
    private final CraftState craft = new CraftState();
    private static final RecipeId UNLISTED = RecipeId.of("minefantasy2", "kitchen/unlisted");

    public TileEntityKitchenBench() {
        inventory = new ItemStack[width * height + 5];
        setContainer(new ContainerKitchenBench(this));
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        super.readFromNBT(nbt);
        craft.read(nbt);

        inventory = InventorySlots.read(nbt, "Items", inventory.length);
        progress = nbt.getFloat("Progress");
        progressMax = nbt.getFloat("ProgressMax");
        dirtyProgress = nbt.getFloat("DirtyProgress");
        washWater = Math.max(0, Math.min(WASH_WATER - 1, nbt.getInteger("WashWater")));
        toolTypeRequired = nbt.getString("toolTypeRequired");
        craftSound = nbt.getString("craftSound");
        researchRequired = nbt.getString("researchRequired");
    }

    @Override
    public void writeToNBT(NBTTagCompound nbt) {
        super.writeToNBT(nbt);
        craft.write(nbt);

        InventorySlots.write(nbt, "Items", inventory);

        nbt.setFloat("Progress", progress);
        nbt.setFloat("ProgressMax", progressMax);
        nbt.setFloat("DirtyProgress", dirtyProgress);
        nbt.setInteger("WashWater", washWater);
        nbt.setString("toolTypeRequired", toolTypeRequired);
        nbt.setString("craftSound", craftSound);
        nbt.setString("researchRequired", researchRequired);
    }

    @Override
    public String getInventoryName() {
        return "gui.kitchenbench.name";
    }

    @Override
    public void updateEntity() {
        ++ticksExisted;
        if (!worldObj.isRemote) {
            dirtyMax = ConfigKitchen.dirtyProgressMax;
        }
        // onInventoryChanged already refreshes the recipe; this is only a fallback poll, so skip it while the
        // grid is empty and nothing is cached. Idle benches otherwise rescanned the whole recipe list forever.
        if (!worldObj.isRemote && ticksExisted % 20 == 0
                && (hasInputs() || recipe != null || activeRecipe != null || progress > 0)) {
            updateCraftingData();
        }
        resetRecipe = false;
    }

    public void onInventoryChanged() {
        if (!resetRecipe) {
            updateCraftingData();
            resetRecipe = true;
        }
    }

    /**
     * Right-click interaction: crafting hits with the proper tool, washing with a water container.
     */
    public boolean interact(EntityPlayer user) {
        if (PlayerModeHelper.isSpectator(user)) {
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

        String toolType = ToolHelper.getCrafterTool(held);
        float efficiency = ToolHelper.getCrafterEfficiency(held);
        if (!ToolHelper.isHands(toolType) || recipeRequiresHands()) {
            if (worldObj.isRemote) {
                return true;
            }
            boolean dirty = isDirty();
            // Only the tool the recipe works with wears: food, armour or a bottle in hand is no spoon
            if (!dirty && !recipeRequiresHands() && toolType.equalsIgnoreCase(toolTypeRequired)) {
                ToolHelper.wearCrafterTool(user);
            }

            if (dirty) {
                Sounds.at(this, "step.stone", 1.25F, 1.5F);
            } else if (isAllowed(verdict(user)) && canCraft()) {
                Sounds.at(this, getCraftingSound(), 1.0F, 1.0F);

                progress += GridProject.hit(user, efficiency);
                saveLater();
                if (progress >= progressMax) {
                    craftItem(user);
                }
            } else {
                Sounds.at(this, "step.stone", 1.25F, 1.5F);
            }
            updateCraftingData();
            return true;
        }
        updateCraftingData();
        return false;
    }

    private boolean recipeRequiresHands() {
        return ToolHelper.isHands(toolTypeRequired);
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

    public boolean isDirty() {
        return dirtyProgress >= dirtyMax;
    }

    public float getDirtyMax() {
        return dirtyMax;
    }

    public void setDirtyMax(float max) {
        dirtyMax = max;
    }

    void craftItem(EntityPlayer user) {
        if (!GridProject.stillMakes(this)) {
            progress = 0;
            return;
        }
        if (this.canCraft() && !isDirty()) {
            float dirt = dirtFor(user);
            ItemStack result = project.getProduct();
            if (GridProject.finishBench(
                    this,
                    project,
                    value -> resetRecipe = value,
                    result,
                    getOutputSlotNum(),
                    user,
                    skillUsed)) {
                dirtyProgress += dirt;
                saveLater();
            }
        }
        onInventoryChanged();
        progress = 0;
    }

    /**
     * More provisioning skill means less mess.
     */
    private float dirtFor(EntityPlayer user) {
        float amount = pendingDirtyAmount;
        if (amount <= 0 || skillUsed == null || user == null) return amount;
        float maxLevel = skillUsed.getMaxLevel();
        float level = RPGElements.getLevel(user, skillUsed);
        float levelMod = maxLevel > 0 ? (level / maxLevel) : 0F;
        float reduction = amount / ConfigKitchen.dirtyProgressSkillModifier * levelMod;
        return Math.max(0F, amount - reduction);
    }

    private int getOutputSlotNum() {
        return getSizeInventory() - 5;
    }

    private boolean hasInputs() {
        for (int a = 0; a < getOutputSlotNum(); a++) {
            if (inventory[a] != null) {
                return true;
            }
        }
        return false;
    }

    /** Result as the server last sent it; clients never run the recipe lookup themselves */
    ItemStack clientResult;

    /** The recipe result, or on the client the copy the server synced for display */
    public ItemStack getShownResult() {
        return worldObj != null && worldObj.isRemote ? clientResult : recipe;
    }

    /** True while the grid holds a recipe; getResultName always returns text, even with nothing to make */
    public boolean hasProject() {
        ItemStack result = getShownResult();
        return result != null && result.getItem() != null;
    }

    public String getResultName() {
        ItemStack result = getShownResult();
        if (hasProject() && result.getDisplayName() != null) {
            return result.getDisplayName();
        }
        return StatCollector.translateToLocal("gui.noproject");
    }

    public String getToolNeeded() {
        return toolTypeRequired;
    }

    public String getCraftingSound() {
        return craftSound;
    }

    public int getToolTierNeeded() {
        return 0;
    }

    @Override
    public int getBenchTierNeeded() {
        return -1;
    }

    // CRAFTING CODE
    public ItemStack getResult() {
        if (syncBench == null || craftMatrix == null) {
            return null;
        }
        if (ticksExisted <= 1) return null;

        for (int a = 0; a < getOutputSlotNum(); a++) {
            craftMatrix.setInventorySlotContents(a, inventory[a]);
        }
        GridRecipe.Found found = CraftingManagerKitchen.getInstance().find(craftMatrix);
        GridRecipe.Match match = found == null ? null : found.getMatch();
        return match == null ? null : match.getResult();
    }

    /** Works out the project for the grid as it is now; null when it makes nothing. */
    private CraftPlan buildProject(GridRecipe.Match match) {
        if (recipe == null) {
            return null;
        }
        RecipeId id = activeId;
        int returns = getSizeInventory() - 4;
        CraftPlan.Builder plan = CraftPlan.builder(
                id == null ? UNLISTED : id,
                MFRecipes.KITCHEN.published().getGeneration(),
                returns,
                returns + 1,
                returns + 2,
                returns + 3);
        GridProject.addGrid(plan, this, getOutputSlotNum(), match == null ? null : match.getAmounts(), false);
        if (match == null) {
            GridProject.requireRepair(plan, ToolHelper.HANDS);
        } else {
            GridProject.require(plan, match);
        }
        return plan.product(recipe).build();
    }

    /** Shows the project on the station: the HUD and the work checks read these. */
    private void show(CraftPlan plan) {
        if (plan == null) {
            return;
        }
        progressMax = plan.require(MFRecipeKeys.TIME, 0F);
        toolTypeRequired = plan.require(MFRecipeKeys.TOOL, ToolHelper.HANDS);
        researchRequired = plan.require(MFRecipeKeys.RESEARCH, "");
    }

    /**
     * Every recipe matching the grid, in lookup order: the first is crafted unless the player or the bench stops it,
     * the rest are shadowed by it.
     */
    @Override
    public Diagnosis diagnose(EntityPlayer player) {
        updateCraftingData();
        List<Diagnosis.Candidate> candidates = craftMatrix != null ? Diagnosis.walk(
                MFRecipes.KITCHEN.published().all(),
                recipe -> recipe.matches(craftMatrix),
                entry -> null,
                entry -> requirementProblem(player)).getCandidates() : new ArrayList<>();
        if (candidates.isEmpty() && recipe != null && project != null) {
            candidates.add(new Diagnosis.Candidate(project.getRecipeId(), 0, requirementProblem(player)));
        }
        if (candidates.isEmpty()) {
            return Diagnosis.problem("kitchen", CheckResult.Reason.of("no_match"));
        }
        return Diagnosis.of("kitchen", candidates);
    }

    /** How the project's requirements judge the player; null without a project. The bench has no tier. */
    private Requirements.Verdict verdict(EntityPlayer player) {
        return project == null ? null : Requirements.of(project).check(Requirements.KITCHEN, player, 0);
    }

    private static boolean isAllowed(Requirements.Verdict verdict) {
        return verdict != null && verdict.allows();
    }

    /** What stops the player crafting the project, or null. */
    private CheckResult.Reason requirementProblem(EntityPlayer player) {
        Requirements.Verdict verdict = verdict(player);
        if (verdict == null) {
            return CheckResult.Reason.NO_RECIPE;
        }
        if (isDirty()) {
            return CheckResult.Reason.DIRTY;
        }
        if (!verdict.allows()) {
            return verdict.getRefusal();
        }
        return canCraft() ? null : CheckResult.Reason.OUTPUT_FULL;
    }

    @Override
    public Requirements.Rules getRules() {
        return Requirements.KITCHEN;
    }

    @Override
    public CheckResult.Reason getWorkProblem(EntityPlayer player) {
        if (project != null && project.getGeneration() != MFRecipes.KITCHEN.published().getGeneration()) {
            return CheckResult.Reason.of("checking");
        }
        return requirementProblem(player);
    }

    public void updateCraftingData() {
        if (!worldObj.isRemote) {
            if (craftMatrix != null) {
                for (int a = 0; a < getOutputSlotNum(); a++) {
                    craftMatrix.setInventorySlotContents(a, inventory[a]);
                }
            }
            GridRecipe.Found found = craftMatrix == null ? null
                    : CraftingManagerKitchen.getInstance().find(craftMatrix);
            GridRecipe.Match match = found == null ? null : found.getMatch();
            activeRecipe = match == null ? null : match.getRecipe();
            activeId = found == null ? null : found.getId();
            recipe = match == null ? null : match.getResult();
            skillUsed = activeRecipe == null ? null : activeRecipe.getSkill();
            craftSound = activeRecipe == null ? craftSound : activeRecipe.getSound();
            pendingDirtyAmount = activeRecipe == null ? 0F : activeRecipe.getDirtyAmount();

            project = buildProject(match);
            show(project);

            // Progress belongs to one project: another recipe, material, requirement or input starts over
            boolean carriesOn = craft.follow(project);
            if (progress > 0 && (!canCraft() || isDirty() || !carriesOn)) {
                progress = 0;
                saveLater();
            }
            if (progress > progressMax) progress = progressMax - 1;
            syncData();
        }
    }

    public void syncData() {
        sendState(false);
    }

    /**
     * What watchers are shown of the station: the description packet and the state packet carry the same, and
     * {@link #show} reads it back.
     */
    @Override
    protected NBTTagCompound describe() {
        NBTTagCompound nbt = new NBTTagCompound();
        CraftHud.write(nbt, progress, progressMax, toolTypeRequired, researchRequired, recipe);
        nbt.setFloat("DirtyProgress", dirtyProgress);
        nbt.setFloat("DirtyMax", dirtyMax);
        return nbt;
    }

    @Override
    public void show(NBTTagCompound state) {
        CraftHud hud = CraftHud.read(state);
        progress = hud.progress;
        progressMax = hud.progressMax;
        toolTypeRequired = hud.tool;
        researchRequired = hud.research;
        clientResult = hud.result;
        dirtyProgress = state.getFloat("DirtyProgress");
        dirtyMax = state.getFloat("DirtyMax");
    }

    public boolean canCraft() {
        if (isDirty()) {
            return false;
        }
        return progressMax > 0 && recipe != null && canFitOutput(getOutputSlotNum(), recipe);
    }

    public boolean shouldRenderCraftMetre() {
        return recipe != null;
    }

    public int getProgressBar(int i) {
        if (progressMax <= 0.0F) {
            return 0;
        }
        return Math.max(0, Math.min(i, (int) Math.ceil((i * progress) / progressMax)));
    }

    public int getDirtyBar(int i) {
        float max = dirtyMax;
        if (max <= 0) {
            return 0;
        }
        return (int) Math.ceil((i * dirtyProgress) / max);
    }

    public void setCraftingSound(String sound) {
        this.craftSound = sound;
    }

    public String getResearchNeeded() {
        return researchRequired;
    }

    public boolean doesPlayerKnowCraft(EntityPlayer user) {
        if (getResearchNeeded().isEmpty()) {
            return true;
        }
        return ResearchLogic.hasInfoUnlocked(user, getResearchNeeded());
    }

    public void setContainer(ContainerKitchenBench container) {
        syncBench = container;
        craftMatrix = new InventoryCrafting(syncBench, width, height);
    }

    // region client sync: the server shows the project; its packets and container fill these on the client

    // endregion

    @Override
    public CraftPlan currentProject() {
        return project;
    }

    @Override
    protected ItemStack[] slots() {
        return inventory;
    }

    @Override
    public Role role(int slot) {
        // The output, then the slots the containers come back to
        return slot >= getSizeInventory() - 5 ? Role.OUTPUT : Role.INPUT;
    }

    @Override
    public float getProgress() {
        return progress;
    }

    @Override
    public float getProgressMax() {
        return progressMax;
    }
}
