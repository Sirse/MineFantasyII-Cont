package minefantasy.mf2.block.tileentity;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.StatCollector;

import minefantasy.mf2.api.crafting.GridRecipe;
import minefantasy.mf2.api.crafting.MFRecipeKeys;
import minefantasy.mf2.api.crafting.Requirements;
import minefantasy.mf2.api.helpers.Sounds;
import minefantasy.mf2.api.helpers.ToolHelper;
import minefantasy.mf2.api.knowledge.ResearchLogic;
import minefantasy.mf2.api.recipe.CheckResult;
import minefantasy.mf2.api.recipe.CraftPlan;
import minefantasy.mf2.api.recipe.Diagnosis;
import minefantasy.mf2.api.recipe.RecipeId;
import minefantasy.mf2.api.recipe.RecipeRegistry;
import minefantasy.mf2.api.rpg.Skill;

/** Shared 4x4 work grid, project binding and server-side work cycle. */
public abstract class TileEntityGridBench extends TileEntityStation
        implements GridProject.Bench, CraftBench, Diagnosis.Source {

    public static final int OUTPUT_SLOT = GridRecipe.Grid.BENCH.width * GridRecipe.Grid.BENCH.height;
    private final RecipeRegistry<GridRecipe> recipes;
    private final RecipeId fallback;
    public final int width = GridRecipe.Grid.BENCH.width;
    public final int height = GridRecipe.Grid.BENCH.height;
    public float progressMax;
    public float progress;
    private ItemStack[] inventory = new ItemStack[OUTPUT_SLOT + 5];
    private int ticksExisted;
    private InventoryCrafting craftMatrix;
    private String toolTypeRequired = ToolHelper.HANDS;
    private String craftSound = "step.wood";
    private String researchRequired = "";
    protected Skill skillUsed;
    protected GridRecipe activeRecipe;
    private boolean refreshedThisTick;
    private boolean refreshPending;
    ItemStack recipe;
    /** The craft the grid holds, worked out in full; the HUD, the save and finishing all read it. */
    CraftPlan project;
    /** The project the progress belongs to, kept across saves, and what watchers last got. */
    private final CraftState craft = new CraftState();

    protected TileEntityGridBench(RecipeRegistry<GridRecipe> recipes, RecipeId fallback) {
        this.recipes = recipes;
        this.fallback = fallback;
    }

    protected final void bindMatrix(Container container) {
        craftMatrix = new InventoryCrafting(container, width, height);
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        super.readFromNBT(nbt);
        craft.read(nbt);

        inventory = InventorySlots.read(nbt, "Items", inventory.length);
        progress = nbt.getFloat("Progress");
        progressMax = nbt.getFloat("ProgressMax");
        if (!Float.isFinite(progress) || progress < 0 || !Float.isFinite(progressMax) || progressMax <= 0) {
            progress = progressMax = 0;
        }
        activeRecipe = null;
        skillUsed = null;
        recipe = null;
        project = null;
        refreshedThisTick = false;
        refreshPending = progressMax > 0 || hasInputs();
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
        nbt.setString("toolTypeRequired", toolTypeRequired);
        nbt.setString("craftSound", craftSound);
        nbt.setString("researchRequired", researchRequired);
    }

    @Override
    public void updateEntity() {
        ++ticksExisted;
        super.updateEntity();
        if (!worldObj.isRemote) {

            // onInventoryChanged already refreshes the recipe; this is only a fallback poll, so skip it while the
            // grid is empty and nothing is cached. Idle benches otherwise rescanned the whole recipe list forever.
            if (refreshPending || (ticksExisted % 20 == 0 && (hasInputs() || recipe != null || progress > 0))) {
                updateCraftingData();
            }
            if (progress > 0 && !canCraft()) {
                progress = 0;
                saveLater();
                syncData();
            }
        }
        refreshedThisTick = false;
    }

    public void onInventoryChanged() {
        if (refreshedThisTick) {
            refreshPending = true;
        } else {
            refreshedThisTick = true;
            updateCraftingData();
        }
    }

    protected abstract boolean acceptsTool(String type);

    protected abstract GridRecipe.Found find(InventoryCrafting matrix);

    protected ItemStack repair(InventoryCrafting matrix) {
        return null;
    }

    protected int benchTier() {
        return 0;
    }

    protected boolean isDirty() {
        return false;
    }

    protected String getUseSound() {
        return getCraftingSound();
    }

    protected final boolean work(EntityPlayer user) {
        String type = ToolHelper.getCrafterTool(user.getHeldItem());
        if (worldObj.isRemote) return acceptsTool(type);

        // A second slot edit in the same tick may have skipped onInventoryChanged.
        CraftPlan previous = project;
        refreshProject();
        boolean accepted = acceptsTool(type);
        if (accepted) {
            if ((previous == null || previous.sameAs(project)) && requirementProblem(user) == null) {
                float efficiency = ToolHelper.getCrafterEfficiency(user.getHeldItem());
                if (ToolHelper.isCraftingTool(type) && type.equalsIgnoreCase(toolTypeRequired)) {
                    ToolHelper.wearCrafterTool(user);
                }
                Sounds.at(this, getUseSound(), 1F, 1F);
                progress += GridProject.hit(user, efficiency);
                saveLater();
                if (progress >= progressMax) {
                    craftItem(user);
                    return true;
                }
            } else {
                Sounds.at(this, "step.stone", 1.25F, 1.5F);
            }
        }
        syncData();
        return accepted;
    }

    void craftItem(EntityPlayer user) {
        if (GridProject.stillMakes(this) && canCraft()) {
            finish(user, project.getProduct());
        }
        progress = 0;
        saveLater();
        updateCraftingData();
    }

    protected boolean finish(EntityPlayer user, ItemStack result) {
        return GridProject
                .finishBench(this, project, value -> refreshedThisTick = value, result, OUTPUT_SLOT, user, skillUsed);
    }

    private boolean hasInputs() {
        for (int a = 0; a < OUTPUT_SLOT; a++) {
            if (inventory[a] != null) {
                return true;
            }
        }
        return false;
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
        return StatCollector.translateToLocal("gui.noproject");
    }

    public String getToolNeeded() {
        return toolTypeRequired;
    }

    public String getCraftingSound() {
        return craftSound;
    }

    public void setCraftingSound(String sound) {
        this.craftSound = sound;
    }

    private void copyGrid() {
        for (int i = 0; i < OUTPUT_SLOT; i++) craftMatrix.setInventorySlotContents(i, inventory[i]);
    }

    public ItemStack getResult() {
        if (ticksExisted <= 1 || craftMatrix == null) return null;
        copyGrid();
        ItemStack repaired = repair(craftMatrix);
        if (repaired != null) return repaired;
        GridRecipe.Found found = find(craftMatrix);
        return found == null ? null : found.getMatch().getResult();
    }

    /** Works out the project for the grid as it is now; null when it makes nothing. */
    private CraftPlan buildProject(GridRecipe.Match match, RecipeId id) {
        if (recipe == null) {
            return null;
        }
        int returns = getSizeInventory() - 4;
        CraftPlan.Builder plan = CraftPlan.builder(
                id == null ? fallback : id,
                recipes.published().getGeneration(),
                returns,
                returns + 1,
                returns + 2,
                returns + 3);
        GridProject.addGrid(plan, this, OUTPUT_SLOT, match == null ? null : match.getAmounts(), false);
        if (match == null) {
            GridProject.requireRepair(plan, ToolHelper.HANDS);
        } else {
            GridProject.require(plan, match);
        }
        return plan.product(recipe).build();
    }

    /** Shows the project on the station: the HUD and the work checks read these. */
    protected void display(CraftPlan plan) {
        if (plan == null) {
            progressMax = 0;
            toolTypeRequired = ToolHelper.HANDS;
            researchRequired = "";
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
                recipes.published().all(),
                recipe -> recipe.matches(craftMatrix),
                entry -> null,
                entry -> requirementProblem(player)).getCandidates() : new ArrayList<>();
        if (candidates.isEmpty() && recipe != null && project != null) {
            candidates.add(new Diagnosis.Candidate(project.getRecipeId(), 0, requirementProblem(player)));
        }
        if (candidates.isEmpty()) {
            return Diagnosis.problem(recipes.getStation(), CheckResult.Reason.of("no_match"));
        }
        return Diagnosis.of(recipes.getStation(), candidates);
    }

    /** How the project's requirements judge the player and this bench; null without a project. */
    private Requirements.Verdict verdict(EntityPlayer player) {
        return project == null ? null : Requirements.of(project).check(getRules(), player, benchTier());
    }

    /** What stops the player crafting the project, or null. */
    private CheckResult.Reason requirementProblem(EntityPlayer player) {
        Requirements.Verdict verdict = verdict(player);
        if (verdict == null) {
            return CheckResult.Reason.NO_RECIPE;
        }
        if (isDirty()) return CheckResult.Reason.DIRTY;
        if (!verdict.allows()) {
            return verdict.getRefusal();
        }
        return canCraft() ? null : CheckResult.Reason.OUTPUT_FULL;
    }

    @Override
    public CheckResult.Reason getWorkProblem(EntityPlayer player) {
        if (project != null && project.getGeneration() != recipes.published().getGeneration()) {
            return CheckResult.Reason.of("checking");
        }
        return requirementProblem(player);
    }

    public void updateCraftingData() {
        if (worldObj.isRemote) return;
        refreshProject();
        syncData();
    }

    private void refreshProject() {
        refreshPending = false;
        copyGrid();
        ItemStack repair = repair(craftMatrix);
        GridRecipe.Found found = repair == null ? find(craftMatrix) : null;
        GridRecipe.Match match = found == null ? null : found.getMatch();
        activeRecipe = match == null ? null : match.getRecipe();
        recipe = repair != null ? repair : match == null ? null : match.getResult();
        skillUsed = activeRecipe == null ? null : activeRecipe.getSkill();
        craftSound = activeRecipe == null ? craftSound : activeRecipe.getSound();
        project = buildProject(match, found == null ? null : found.getId());
        display(project);

        // Progress belongs to one project: another recipe, material, requirement or input starts over
        boolean carriesOn = craft.follow(project);
        if (progress > 0 && (!canCraft() || !carriesOn)) {
            progress = 0;
            saveLater();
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
    }

    public boolean canCraft() {
        if (isDirty()) {
            return false;
        }
        return progressMax > 0 && recipe != null && canFitOutput(OUTPUT_SLOT, recipe);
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

    public String getResearchNeeded() {
        return researchRequired;
    }

    public boolean doesPlayerKnowCraft(EntityPlayer user) {
        if (getResearchNeeded().isEmpty()) {
            return true;
        }
        return ResearchLogic.hasInfoUnlocked(user, getResearchNeeded());
    }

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
        return slot >= OUTPUT_SLOT ? Role.OUTPUT : Role.INPUT;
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
