package minefantasy.mf2.block.tileentity;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;

import minefantasy.mf2.api.crafting.GridRecipe;
import minefantasy.mf2.api.crafting.IQualityBalance;
import minefantasy.mf2.api.crafting.MFRecipeKeys;
import minefantasy.mf2.api.crafting.MFRecipes;
import minefantasy.mf2.api.crafting.Requirements;
import minefantasy.mf2.api.crafting.anvil.CraftingManagerAnvil;
import minefantasy.mf2.api.crafting.exotic.SpecialForging;
import minefantasy.mf2.api.heating.Heatable;
import minefantasy.mf2.api.heating.IHotItem;
import minefantasy.mf2.api.helpers.PlayerModeHelper;
import minefantasy.mf2.api.helpers.PlayerStorage;
import minefantasy.mf2.api.helpers.SafeStacks;
import minefantasy.mf2.api.helpers.Sounds;
import minefantasy.mf2.api.helpers.ToolHelper;
import minefantasy.mf2.api.knowledge.ResearchLogic;
import minefantasy.mf2.api.recipe.CheckResult;
import minefantasy.mf2.api.recipe.CraftPlan;
import minefantasy.mf2.api.recipe.Diagnosis;
import minefantasy.mf2.api.recipe.RecipeId;
import minefantasy.mf2.api.rpg.Skill;
import minefantasy.mf2.container.ContainerAnvilMF;
import minefantasy.mf2.knowledge.KnowledgeListMF;
import minefantasy.mf2.mechanics.PlayerTickHandlerMF;

public class TileEntityAnvilMF extends TileEntityStation
        implements GridProject.Bench, CraftBench, IQualityBalance, Diagnosis.Source {

    private final Random rand = new Random();
    public int tier;
    public float progressMax;
    public float progress;
    public String texName = "";
    public float qualityBalance = 0F;
    public float thresholdPosition = 0.1F;
    public float leftHit = 0F;
    public float rightHit = 0F;
    private ItemStack[] inventory;
    private int ticksExisted;
    private ContainerAnvilMF syncAnvil;
    private InventoryCrafting craftMatrix;
    private String toolTypeRequired = "hammer";
    private String researchRequired = "";
    private boolean outputHot = false;
    private Skill skillUsed;
    private boolean resetRecipe = false;
    private boolean craftingDataDirty;
    private boolean isFakeAnvil = false;
    ItemStack recipe;
    private long checkedGeneration;
    /** The craft the grid holds, worked out in full; the HUD, the save and finishing all read it. */
    CraftPlan project;
    /** The project the progress belongs to, kept across saves, and what watchers last got. */
    private final CraftState craft = new CraftState();
    private static final RecipeId REPAIR = RecipeId.of("minefantasy2", "anvil/repair");
    private int hammerTierRequired;
    private int anvilTierRequired;
    /** How wide the hit window stays on an anvil below the recipe's tier; a lower anvil still works, only harder */
    public static float LOW_TIER_HIT_WINDOW = 0.25F;

    public TileEntityAnvilMF() {
        this(0, "Iron");
    }

    public TileEntityAnvilMF(int tier, String name) {
        inventory = new ItemStack[GridRecipe.Grid.ANVIL.width * GridRecipe.Grid.ANVIL.height + 1];
        this.tier = tier;
        texName = name;
        setContainer(new ContainerAnvilMF(this));
    }

    public TileEntityAnvilMF setDisplay() {
        isFakeAnvil = true;
        return this;
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        super.readFromNBT(nbt);
        craft.read(nbt);
        tier = nbt.getInteger("tier");
        inventory = InventorySlots.read(nbt, "Items", inventory.length);
        progress = nbt.getFloat("Progress");
        progressMax = nbt.getFloat("ProgressMax");
        recipe = null;
        project = null;
        resetRecipe = false;
        craftingDataDirty = true;
        toolTypeRequired = nbt.getString("toolTypeRequired");
        researchRequired = nbt.getString("researchRequired");
        texName = nbt.getString("TextureName");
        outputHot = nbt.getBoolean("outputHot");
        qualityBalance = nbt.getFloat("Quality");
        leftHit = nbt.getFloat("leftHit");
        rightHit = nbt.getFloat("rightHit");
        if (!Float.isFinite(progress) || progress < 0
                || !Float.isFinite(progressMax)
                || progressMax <= 0
                || !Float.isFinite(qualityBalance)
                || Math.abs(qualityBalance) >= 1F) {
            progress = progressMax = qualityBalance = 0;
        }
        if (!Float.isFinite(leftHit) || leftHit < 0) leftHit = 0;
        if (!Float.isFinite(rightHit) || rightHit < 0) rightHit = 0;
    }

    @Override
    public void writeToNBT(NBTTagCompound nbt) {
        super.writeToNBT(nbt);
        craft.write(nbt);
        nbt.setInteger("tier", tier);

        InventorySlots.write(nbt, "Items", inventory);

        nbt.setFloat("Progress", progress);
        nbt.setFloat("ProgressMax", progressMax);
        nbt.setString("toolTypeRequired", toolTypeRequired);
        nbt.setString("researchRequired", researchRequired);
        nbt.setString("TextureName", texName);
        nbt.setBoolean("outputHot", outputHot);
        nbt.setFloat("Quality", qualityBalance);
        nbt.setFloat("leftHit", leftHit);
        nbt.setFloat("rightHit", rightHit);
    }

    @Override
    public String getInventoryName() {
        return "gui.anvilmf.name";
    }

    @Override
    public void updateEntity() {
        ++ticksExisted;
        if (!worldObj.isRemote && (leftHit == 0 || rightHit == 0)) {
            reassignHitValues();
        }
        super.updateEntity();
        if (!worldObj.isRemote) {
            if (!isFakeAnvil) {
                long generation = MFRecipes.ANVIL.published().getGeneration();
                if (craftingDataDirty || (checkedGeneration != generation && hasInputs())) updateCraftingData();
                checkedGeneration = generation;
            }
            updateThreshold();
        }
        resetRecipe = false;
    }

    private boolean hasInputs() {
        for (int i = 0; i < inventory.length - 1; i++) {
            if (inventory[i] != null) return true;
        }
        return false;
    }

    public void onInventoryChanged() {
        if (!resetRecipe) {
            updateCraftingData();
            resetRecipe = true;
        } else {
            craftingDataDirty = true;
        }
    }

    public boolean tryCraft(EntityPlayer user, boolean rightClick) {
        if (!canWorkHere(user)) return false;

        String toolType = ToolHelper.getCrafterTool(user.getHeldItem());
        boolean hammer = ToolHelper.isHammer(toolType);
        if (worldObj.isRemote) return hammer;
        CraftPlan previous = project;
        refreshProject();
        if (hammer) {
            Requirements.Verdict verdict = verdict(user);
            if ((previous == null || previous.sameAs(project)) && verdict != null && verdict.allows() && canCraft()) {
                float work = GridProject.toolHit(user, rightClick ? 0.75F : 1F, true);
                saveLater();
                float mod = 1.0F;
                if (verdict.isToolWeak()) {
                    mod = 2.0F;
                    if (rand.nextInt(5) == 0) {
                        reassignHitValues();
                    }
                }
                if (rightClick) {
                    this.qualityBalance += (rightHit * mod);
                } else {
                    this.qualityBalance -= (leftHit * mod);
                }
                if (qualityBalance >= 1.0F || qualityBalance <= -1.0F) {
                    // The ruined work is paid for and gone: this hit does not go on to finish the next one
                    ruinCraft();
                    updateCraftingData();
                    return true;
                }

                Sounds.at(this, "minefantasy2:block.anvilsucceed", 0.25F, rightClick ? 1.2F : 1.0F);
                progress += work;
                if (progress >= progressMax) {
                    craftItem(user);
                }
            } else {
                Sounds.at(this, "minefantasy2:block.anvilfail", 0.25F, 1.0F);
            }
        }
        syncData();
        return hammer;
    }

    private void resetWork() {
        progress = qualityBalance = 0;
        reassignHitValues();
        saveLater();
    }

    private void ruinCraft() {
        boolean paid = payGrid(project, value -> resetRecipe = value);
        resetWork();
        if (!paid) return;
        worldObj.playSoundEffect(xCoord + 0.5, yCoord + 0.8, zCoord + 0.5, "random.break", 1.0F, 0.8F);
    }

    public boolean doesPlayerKnowCraft(EntityPlayer user) {
        return getResearchNeeded().isEmpty() || ResearchLogic.hasInfoUnlocked(user, getResearchNeeded());
    }

    void craftItem(EntityPlayer lastHit) {
        if (!canWorkHere(lastHit)) return;
        if (!GridProject.stillMakes(this)) {
            resetWork();
            return;
        }
        List<ItemStack> returns = new ArrayList<>();
        if (this.canCraft()) {
            // Payment refreshes the grid, so capture the product, its heat and the skill first.
            ItemStack product = project.getProduct();
            ItemStack output = inventory[getSizeInventory() - 1];
            Item dragon = SpecialForging.getItemDesign(output) == null ? SpecialForging.getDragonCraft(product) : null;
            TileEntityForge forge = dragon == null ? null : heartedForge(lastHit);
            ItemStack result = AnvilFinish.finish(
                    this,
                    product,
                    lastHit.getCommandSenderName(),
                    forge == null ? null : dragon,
                    project.require(MFRecipeKeys.HOT_OUTPUT, false));
            Skill skill = skillUsed;
            int xp = (int) (project.require(MFRecipeKeys.TIME, 0F) / 10F / (1.0F + getAbsoluteBalance())) + 1;
            if (payGrid(project, value -> resetRecipe = value, returns)) {
                placeResult(result);
                if (skill != null) skill.addXP(lastHit, xp);
                if (forge != null) {
                    forge.dragonHeartPower = 0;
                    forge.saveLater();
                    worldObj.createExplosion(lastHit, forge.xCoord, forge.yCoord, forge.zCoord, 1F, false);
                    PlayerTickHandlerMF.spawnDragon(lastHit);
                    PlayerTickHandlerMF.addDragonEnemyPts(lastHit, 2);
                }
            }
        }
        resetWork();
        updateCraftingData();
        for (ItemStack stack : returns) {
            PlayerStorage.insert(lastHit, stack);
            if (stack.stackSize > 0) StationReturns.drop(this, stack);
        }
    }

    private void placeResult(ItemStack result) {
        int outputSlot = getSizeInventory() - 1;

        if (inventory[outputSlot] == null || SpecialForging.getItemDesign(inventory[outputSlot]) != null) {
            inventory[outputSlot] = result;
        } else {
            if (SafeStacks.sameKind(inventory[outputSlot], result)) {
                if (inventory[outputSlot].stackSize + result.stackSize <= getStackSize(inventory[outputSlot])) {
                    inventory[outputSlot].stackSize += result.stackSize;
                } else {
                    StationReturns.drop(this, result);
                }
            } else {
                StationReturns.drop(this, result);
            }
        }
    }

    /**
     * A forge within four blocks holding a dragon heart, for a player who has learned dragonforging; null for none. The
     * craft that finds it takes that one heart.
     */
    TileEntityForge heartedForge(EntityPlayer player) {
        if (player == null || !ResearchLogic.hasInfoUnlocked(player, KnowledgeListMF.smeltDragonforge)) {
            return null;
        }
        for (int x = -4; x <= 4; x++) {
            for (int y = -4; y <= 4; y++) {
                for (int z = -4; z <= 4; z++) {
                    TileEntity tile = worldObj.getTileEntity(xCoord + x, yCoord + y, zCoord + z);
                    if (tile instanceof TileEntityForge && ((TileEntityForge) tile).dragonHeartPower > 0) {
                        return (TileEntityForge) tile;
                    }
                }
            }
        }
        return null;
    }

    public void syncData() {
        sendState(false);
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
        return "gui.noproject";
    }

    public String getResearchNeeded() {
        return researchRequired;
    }

    public String getToolNeeded() {
        return toolTypeRequired;
    }

    public int getToolTierNeeded() {
        return this.hammerTierRequired;
    }

    public int getAnvilTierNeeded() {
        return this.anvilTierRequired;
    }

    private boolean canFitResult(ItemStack result) {
        ItemStack resSlot = inventory[getSizeInventory() - 1];
        if (resSlot != null && result != null) {
            String design = SpecialForging.getItemDesign(resSlot);
            if (design != null) {
                return resSlot.stackSize == 1 && SpecialForging.getSpecialCraft(design, result) != null;
            }
            int maxStack = getStackSize(resSlot);
            if (resSlot.stackSize + result.stackSize > maxStack) {
                return false;
            }
            if (resSlot.getItem() instanceof IHotItem) {
                ItemStack heated = Heatable.getItem(resSlot);
                if (heated != null) {
                    resSlot = heated;
                }
            }
            return SafeStacks.sameKind(resSlot, result);
        }
        return true;
    }

    private int getStackSize(ItemStack slot) {
        if (slot == null) return 0;

        if (slot.getItem() instanceof IHotItem) {
            ItemStack held = Heatable.getItem(slot);
            if (held != null) return held.getMaxStackSize();
        }
        return slot.getMaxStackSize();
    }

    // CRAFTING CODE
    public ItemStack getResult() {
        if (syncAnvil == null || craftMatrix == null) {
            return null;
        }

        if (ticksExisted <= 1) return null;

        for (int a = 0; a < getSizeInventory() - 1; a++) {
            craftMatrix.setInventorySlotContents(a, inventory[a]);
        }

        return CraftingManagerAnvil.getInstance().findMatchingRecipe(craftMatrix);
    }

    /** Works out the project for the grid as it is now; null when it makes nothing. */
    private CraftPlan buildProject(GridRecipe.Match match, RecipeId id) {
        if (recipe == null) {
            return null;
        }
        CraftPlan.Builder plan = CraftPlan.builder(id == null ? REPAIR : id, checkedGeneration, getSizeInventory() - 1);
        // The smith takes the containers. Keep both the grid and the design/result slot free of empty pots.
        return GridProject.build(plan.returns(), this, GridRecipe.Grid.ANVIL, match, recipe);
    }

    /** Shows the project on the station: the HUD and the hit checks read these. */
    private void show(CraftPlan plan) {
        if (plan == null) {
            progressMax = 0;
            toolTypeRequired = "hammer";
            hammerTierRequired = anvilTierRequired = 0;
            researchRequired = "";
            outputHot = false;
            return;
        }
        progressMax = plan.require(MFRecipeKeys.TIME, 0F);
        toolTypeRequired = plan.require(MFRecipeKeys.TOOL, "hammer");
        hammerTierRequired = plan.require(MFRecipeKeys.TOOL_TIER, 0);
        anvilTierRequired = plan.require(MFRecipeKeys.TIER, 0);
        researchRequired = plan.require(MFRecipeKeys.RESEARCH, "");
        outputHot = plan.require(MFRecipeKeys.HOT_OUTPUT, false);
    }

    /**
     * Every recipe matching the grid, in lookup order: the first is crafted unless the player or the bench stops it,
     * the rest are shadowed by it.
     */
    @Override
    public Diagnosis diagnose(EntityPlayer player) {
        updateCraftingData();
        List<Diagnosis.Candidate> candidates = craftMatrix != null && findRepair() == null ? Diagnosis.walk(
                MFRecipes.ANVIL.published().all(),
                recipe -> recipe.matches(craftMatrix),
                entry -> null,
                entry -> requirementProblem(player)).getCandidates() : new ArrayList<>();
        if (candidates.isEmpty() && recipe != null && project != null) {
            candidates.add(new Diagnosis.Candidate(project.getRecipeId(), 0, requirementProblem(player)));
        }
        if (candidates.isEmpty()) {
            return Diagnosis.problem("anvil", CheckResult.Reason.of("no_match"));
        }
        return Diagnosis.of("anvil", candidates);
    }

    /** How the project's requirements judge the player and this anvil; null without a project. */
    private Requirements.Verdict verdict(EntityPlayer player) {
        return project == null ? null : Requirements.of(project).check(Requirements.ANVIL, player, tier);
    }

    /** What stops the player crafting the project, or null; a penalty means it only works harder. */
    private CheckResult.Reason requirementProblem(EntityPlayer player) {
        Requirements.Verdict verdict = verdict(player);
        if (verdict == null) {
            return CheckResult.Reason.NO_RECIPE;
        }
        if (!verdict.allows()) {
            return verdict.getRefusal();
        }
        return canCraft() ? verdict.getPenalty() : CheckResult.Reason.OUTPUT_FULL;
    }

    @Override
    public Requirements.Rules getRules() {
        return Requirements.ANVIL;
    }

    @Override
    public CheckResult.Reason getWorkProblem(EntityPlayer player) {
        if (project != null && project.getGeneration() != MFRecipes.ANVIL.published().getGeneration()) {
            return CheckResult.Reason.of("checking");
        }
        return requirementProblem(player);
    }

    private ItemStack findRepair() {
        return craftMatrix == null ? null : CraftingManagerAnvil.getInstance().findRepairResult(craftMatrix);
    }

    public void updateCraftingData() {
        if (worldObj.isRemote) return;
        refreshProject();
        syncData();
    }

    private void refreshProject() {
        craftingDataDirty = false;
        checkedGeneration = MFRecipes.ANVIL.published().getGeneration();
        if (craftMatrix != null) {
            for (int a = 0; a < getSizeInventory() - 1; a++) {
                craftMatrix.setInventorySlotContents(a, inventory[a]);
            }
        }
        ItemStack repair = findRepair();
        GridRecipe.Found found = repair != null || craftMatrix == null ? null
                : CraftingManagerAnvil.getInstance().find(craftMatrix);
        GridRecipe.Match match = found == null ? null : found.getMatch();
        GridRecipe activeRecipe = match == null ? null : match.getRecipe();
        skillUsed = activeRecipe == null ? null : activeRecipe.getSkill();
        recipe = repair != null ? repair : match == null ? null : match.getResult();
        project = buildProject(match, found == null ? null : found.getId());
        show(project);

        // Progress belongs to one project: another recipe, material, requirement or input starts over
        boolean carriesOn = craft.follow(project);
        if ((progress > 0 || qualityBalance != 0) && (!canCraft() || !carriesOn)) {
            resetWork();
        }
    }

    /**
     * What watchers are shown of the station: the description packet and the state packet carry the same, and
     * {@link #show} reads it back.
     */
    @Override
    protected NBTTagCompound describe() {
        NBTTagCompound nbt = new NBTTagCompound();
        CraftHud.write(nbt, progress, progressMax, toolTypeRequired, researchRequired, recipe);
        nbt.setFloat("QualityBalance", qualityBalance);
        nbt.setFloat("ThresholdPosition", thresholdPosition);
        nbt.setFloat("LeftHit", leftHit);
        nbt.setFloat("RightHit", rightHit);
        nbt.setInteger(CraftHud.TOOL_TIER, hammerTierRequired);
        nbt.setInteger("AnvilTier", anvilTierRequired);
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
        qualityBalance = state.getFloat("QualityBalance");
        thresholdPosition = state.getFloat("ThresholdPosition");
        leftHit = state.getFloat("LeftHit");
        rightHit = state.getFloat("RightHit");
        hammerTierRequired = state.getInteger(CraftHud.TOOL_TIER);
        anvilTierRequired = state.getInteger("AnvilTier");
    }

    public boolean canCraft() {
        if (progressMax > 0 && recipe instanceof ItemStack) {
            return this.canFitResult(recipe);
        }
        return false;
    }

    public boolean isOutputHot() {
        return this.outputHot;
    }

    public void setContainer(ContainerAnvilMF container) {
        syncAnvil = container;
        craftMatrix = new InventoryCrafting(syncAnvil, GridRecipe.Grid.ANVIL.width, GridRecipe.Grid.ANVIL.height);
    }

    public boolean shouldRenderCraftMetre() {
        return hasProject();
    }

    public int getProgressBar(int i) {
        if (progressMax <= 0.0F) {
            return 0;
        }
        return Math.max(0, Math.min(i, (int) Math.ceil((i * progress) / progressMax)));
    }

    public String getTextureName() {
        return texName;
    }

    @Override
    public float getMarkerPosition() {
        return qualityBalance;
    }

    @Override
    public boolean shouldShowMetre() {
        // Hit quality only means something while there is a project to hit
        return hasProject();
    }

    @Override
    public float getThresholdPosition() {
        return thresholdPosition;
    }

    @Override
    public float getSuperThresholdPosition() {
        return thresholdPosition / 3.5F;
    }

    float getAbsoluteBalance() {
        return qualityBalance < 0 ? -qualityBalance : qualityBalance;
    }

    private void updateThreshold() {
        float modifier = 1.0F;
        if (tier < anvilTierRequired) {
            modifier *= LOW_TIER_HIT_WINDOW;
        }

        float baseThreshold = worldObj.difficultySetting.getDifficultyId() >= 2 ? 7.5F : 10F;
        thresholdPosition = (baseThreshold / 100F) * modifier;
    }

    public void upset(EntityPlayer user) {
        if (worldObj.isRemote || user == null || PlayerModeHelper.isSpectator(user) || progress <= 0) return;
        refreshProject();
        if (progress > 0 && canCraft()) {
            Sounds.at(this, "minefantasy2:block.anvilsucceed", 0.25F, 0.75F);
            progress -= progressMax / 10F;
            saveLater();
            if (progress < 0) ruinCraft();
        }
        syncData();
    }

    private void reassignHitValues() {
        if (!worldObj.isRemote) {
            leftHit = 0.1F + (0.01F * rand.nextInt(11));
            rightHit = 0.1F + (0.01F * rand.nextInt(11));
        }
    }

    // region client sync: the server shows the project; its packets and container fill these on the client

    public void setHammerUsed(int tier) {
        hammerTierRequired = tier;
    }

    public void setRequiredAnvil(int tier) {
        anvilTierRequired = tier;
    }

    public void setHotOutput(boolean hot) {
        outputHot = hot;
    }

    public int getRecipeHammer() {
        return hammerTierRequired;
    }

    public int getRecipeAnvil() {
        return anvilTierRequired;
    }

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
        return slot == getSizeInventory() - 1 ? Role.OUTPUT : Role.INPUT;
    }

    @Override
    public float getProgress() {
        return progress;
    }

    @Override
    public float getProgressMax() {
        return progressMax;
    }

    @Override
    public int getBenchTierNeeded() {
        return getAnvilTierNeeded();
    }

    @Override
    public boolean isBenchSufficient() {
        return tier >= getAnvilTierNeeded();
    }
}
