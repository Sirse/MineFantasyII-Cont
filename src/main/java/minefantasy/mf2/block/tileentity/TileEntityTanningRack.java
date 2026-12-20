package minefantasy.mf2.block.tileentity;

import java.util.Random;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import minefantasy.mf2.api.crafting.MFRecipeKeys;
import minefantasy.mf2.api.crafting.MFRecipes;
import minefantasy.mf2.api.crafting.Requirements;
import minefantasy.mf2.api.helpers.Sounds;
import minefantasy.mf2.api.helpers.ToolHelper;
import minefantasy.mf2.api.recipe.CheckResult;
import minefantasy.mf2.api.recipe.CraftInventory;
import minefantasy.mf2.api.recipe.CraftPlan;
import minefantasy.mf2.api.recipe.Diagnosis;
import minefantasy.mf2.api.recipe.Input;
import minefantasy.mf2.api.recipe.ProcessRecipe;
import minefantasy.mf2.api.recipe.RecipeEntry;
import minefantasy.mf2.api.rpg.RPGElements;
import minefantasy.mf2.api.rpg.SkillList;
import minefantasy.mf2.block.crafting.BlockEngineerTanner;
import minefantasy.mf2.block.list.BlockListMF;
import minefantasy.mf2.item.list.ComponentListMF;
import minefantasy.mf2.mechanics.ProtectionHelper;

public class TileEntityTanningRack extends TileEntityBatchStation implements Diagnosis.Source {

    public String tex = "";
    /** The rack's own tier; it does not limit what the rack tans. */
    public int tier = 0;
    public String toolType = "knife";
    /** The tool tier the hide on the rack needs. */
    public int toolTier = -1;
    public float prevAcTime;
    public float acTime;
    private int tempTicksExisted = 0;
    Random rand = new Random();

    public TileEntityTanningRack() {
        this(0, "Basic");
    }

    public TileEntityTanningRack(int tier, String tex) {
        super(2);
        this.tier = tier;
        this.tex = tex;
    }

    @Override
    public void updateEntity() {
        super.updateEntity();
        prevAcTime = acTime;
        ++tempTicksExisted;
        if (tempTicksExisted == 10) {
            blockMetadata = worldObj.getBlockMetadata(xCoord, yCoord, zCoord);
        }
        if (acTime > 0) {
            acTime = Math.max(0F, acTime - 0.05F);
            if (!worldObj.isRemote) saveLater();
        }
    }

    public boolean interact(EntityPlayer player, boolean leftClick, boolean leverPull) {
        if (!beginInteraction(player)) return false;
        if (leverPull && !isAutomated()) return worldObj.isRemote;
        if (leverPull && acTime > 0) return true;

        ItemStack held = player.getHeldItem();
        String tool = ToolHelper.getCrafterTool(held);
        boolean hasTool = ToolHelper.isCraftingTool(tool);
        if (items[0] != null && (leverPull || hasTool || toolType.equalsIgnoreCase(tool))) {
            if (worldObj.isRemote) return leverPull || toolType.equalsIgnoreCase(tool);
            boolean handled = work(player, tool, leverPull);
            if (!isInvalid()) sendState(false);
            if (handled) return true;
        }
        if (leftClick || hasTool) return false;
        if (items[0] == null) {
            RecipeEntry<ProcessRecipe> entry = held == null || held.getItem() instanceof ItemBlock ? null
                    : MFRecipes.find(MFRecipes.TANNING, held);
            if (entry == null || !placeBatch(player, held, entry.getRecipe().getInput().getAmount())) return false;
        } else if (!worldObj.isRemote) {
            takeBatch(player);
        }
        if (!worldObj.isRemote) Sounds.at(this, "mob.horse.leather", 1F, 1F);
        return true;
    }

    private boolean work(EntityPlayer player, String tool, boolean leverPull) {
        boolean wasWorking = craft.isRunning();
        CraftPlan active = currentPlan();
        if (active == null) return wasWorking || craft.isRunning();
        if (!active.canApplySpilling(CraftInventory.of(this, 64))) return true;
        Requirements required = Requirements.of(active);
        if (!leverPull && !required.getTool().equalsIgnoreCase(tool)) return false;
        if (!leverPull && !required.check(Requirements.TANNING, player, 0).allows()) return true;

        if (leverPull) {
            acTime = 1F;
            syncAnimation();
            Sounds.at(this, "tile.piston.out", 0.75F, 0.85F);
            progress += 100F;
        } else {
            progress += GridProject.toolHit(player, 1F, ToolHelper.isCraftingTool(tool));
        }
        saveLater();
        Sounds.at(this, "shears".equalsIgnoreCase(required.getTool()) ? "mob.sheep.shear" : "dig.cloth", 1F, 1F);
        if (progress >= active.require(MFRecipeKeys.TIME, 0F) && finish(active)) {
            if (RPGElements.isSystemActive) SkillList.artisanry.addXP(player, 1);
            tryBreakRack(player);
        }
        return true;
    }

    /** The completed hide belongs to the player even when protection prevents the rack breaking. */
    private void tryBreakRack(EntityPlayer player) {
        if (isInvalid() || !isShabbyRack() || rand.nextInt(10) != 0) return;
        if (!ProtectionHelper.canBreak(player, worldObj, xCoord, yCoord, zCoord)
                || worldObj.getTileEntity(xCoord, yCoord, zCoord) != this
                || !isShabbyRack()
                || !worldObj.setBlockToAir(xCoord, yCoord, zCoord))
            return;

        int scraps = rand.nextInt(10);
        if (scraps > 0) Sounds.at(this, "mob.zombie.woodbreak", 1F, 1.5F);
        for (int i = 0; i < scraps; i++) {
            InventorySlots.drop(worldObj, xCoord, yCoord, zCoord, ComponentListMF.plank.construct("ScrapWood"));
        }
    }

    /** The lever was pulled: the swing goes out once, then plays on its own on every side. */
    private void syncAnimation() {
        NBTTagCompound moment = new NBTTagCompound();
        moment.setFloat("Swing", acTime);
        sendMoment(moment);
    }

    public boolean isAutomated() {
        if (worldObj == null) {
            return tex.equalsIgnoreCase("metal");
        }
        return worldObj.getBlock(xCoord, yCoord, zCoord) instanceof BlockEngineerTanner;
    }

    /** The candidates for the item on the rack, in lookup order, checked against the tool the player holds. */
    @Override
    public Diagnosis diagnose(EntityPlayer player) {
        if (items[0] == null) {
            return Diagnosis.problem("tanning", CheckResult.Reason.MISSING_INPUT);
        }
        return Diagnosis.of(
                "tanning",
                Diagnosis.walk(
                        MFRecipes.TANNING.published().candidates(Input.lookupKeys(items[0])),
                        recipe -> true,
                        entry -> entry.getRecipe().getInput().explain(items[0]),
                        entry -> isAutomated() ? null
                                : requirements(entry.getRecipe()).check(Requirements.TANNING, player, 0).getRefusal())
                        .getCandidates());
    }

    private static Requirements requirements(ProcessRecipe recipe) {
        return new Requirements(recipe.get(MFRecipeKeys.TOOL, "knife"), recipe.get(MFRecipeKeys.TOOL_TIER, -1), 0, "");
    }

    @Override
    public void updateRecipe() {
        bind(plan(MFRecipes.find(MFRecipes.TANNING, items[0])));
    }

    private void bind(CraftPlan plan) {
        items[1] = plan == null ? null : plan.getProduct();
        toolTier = plan == null ? -1 : plan.require(MFRecipeKeys.TOOL_TIER, -1);
        toolType = plan == null ? "knife" : plan.require(MFRecipeKeys.TOOL, "knife");
        bindBatch(plan);
    }

    /** The work on the rack as the recipe asks for it now: what it takes from the rack and what it leaves there. */
    private CraftPlan plan(RecipeEntry<ProcessRecipe> entry) {
        if (entry == null || items[0] == null) {
            return null;
        }
        ProcessRecipe recipe = entry.getRecipe();
        return processPlan(MFRecipes.TANNING, entry, 0, 0).require(MFRecipeKeys.TIME, recipe.get(MFRecipeKeys.TIME, 0F))
                .require(MFRecipeKeys.TOOL, recipe.get(MFRecipeKeys.TOOL, "knife"))
                .require(MFRecipeKeys.TOOL_TIER, recipe.get(MFRecipeKeys.TOOL_TIER, -1)).build();
    }

    /**
     * The work as the recipe asks for it now, if it is still the work the progress belongs to. A reload may have
     * replaced or removed the recipe since the item went on the rack; then the work restarts instead of paying out the
     * old result.
     */
    CraftPlan currentPlan() {
        CraftPlan plan = plan(MFRecipes.find(MFRecipes.TANNING, items[0]));
        if (craft.holds(plan)) {
            return plan;
        }
        bind(plan);
        return null;
    }

    /** Inspection does not call currentPlan: that method restarts work after a changed recipe. */
    public CraftPlan getShownPlan() {
        CraftPlan plan = plan(MFRecipes.find(MFRecipes.TANNING, items[0]));
        return craft.holds(plan) ? plan : null;
    }

    public boolean hasWorkProject() {
        return craft.isRunning();
    }

    /** Pays for the work and leaves the product on the rack; returned containers without room drop off it. */
    boolean finish(CraftPlan plan) {
        return worldObj != null && !worldObj.isRemote
                && plan != null
                && plan.sameAs(currentPlan())
                && finishBatch(plan);
    }

    public boolean doesPlayerKnowCraft(EntityPlayer thePlayer) {
        return true;
    }

    public String getResultName() {
        if (items[1] != null) {
            return items[1].getDisplayName();
        }
        return "";
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        super.readFromNBT(nbt);
        acTime = swing(nbt.getFloat("acTime"));
        prevAcTime = acTime;
        tex = nbt.getString("tex");
        tier = nbt.getInteger("tier");
        toolType = nbt.getString("toolType");
        toolTier = nbt.getInteger("ToolTier");

        if (items[0] == null) items[1] = null;
    }

    @Override
    public void writeToNBT(NBTTagCompound nbt) {
        super.writeToNBT(nbt);
        nbt.setFloat("acTime", acTime);
        nbt.setString("tex", tex);
        nbt.setInteger("tier", tier);
        nbt.setString("toolType", toolType);
        nbt.setInteger("ToolTier", toolTier);

    }

    @Override
    public String getInventoryName() {
        return "tile.tanner.name";
    }

    private boolean isShabbyRack() {
        return worldObj.getBlock(xCoord, yCoord, zCoord) == BlockListMF.tanner;
    }

    @Override
    protected NBTTagCompound describe() {
        NBTTagCompound state = new NBTTagCompound();
        writeToNBT(state);
        // The swing runs down on its own every tick; carried, it would make every tick a new state
        state.removeTag("acTime");
        return state;
    }

    private static float swing(float value) {
        return Float.isFinite(value) ? Math.min(1F, Math.max(0F, value)) : 0F;
    }

    @Override
    public void show(NBTTagCompound state) {
        if (state.hasKey("Swing")) {
            acTime = prevAcTime = swing(state.getFloat("Swing"));
            return;
        }
        float swing = acTime;
        readFromNBT(state);
        acTime = prevAcTime = swing;
    }
}
