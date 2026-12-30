package minefantasy.mf2.block.tileentity;

import java.util.Random;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import minefantasy.mf2.api.crafting.GridRecipe;
import minefantasy.mf2.api.crafting.MFRecipeKeys;
import minefantasy.mf2.api.crafting.MFRecipes;
import minefantasy.mf2.api.crafting.Requirements;
import minefantasy.mf2.api.crafting.carpenter.CraftingManagerCarpenter;
import minefantasy.mf2.api.helpers.PlayerModeHelper;
import minefantasy.mf2.api.helpers.ToolHelper;
import minefantasy.mf2.api.recipe.CraftPlan;
import minefantasy.mf2.api.recipe.RecipeId;
import minefantasy.mf2.container.ContainerCarpenterMF;
import minefantasy.mf2.item.armour.ItemArmourMF;
import minefantasy.mf2.item.armour.ItemCustomArmour;

public class TileEntityCarpenterMF extends TileEntityGridBench {

    private int tier;
    private Random rand = new Random();
    private static final RecipeId REPAIR = RecipeId.of("minefantasy2", "carpenter/repair");
    private int hammerTierRequired;
    private int carpenterTierRequired;

    public TileEntityCarpenterMF() {
        this(0);
    }

    public TileEntityCarpenterMF(int tier) {
        super(MFRecipes.CARPENTER, REPAIR);
        this.tier = tier;
        setContainer(new ContainerCarpenterMF(this));
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        super.readFromNBT(nbt);
        tier = nbt.getInteger("tier");
    }

    @Override
    public void writeToNBT(NBTTagCompound nbt) {
        super.writeToNBT(nbt);
        nbt.setInteger("tier", tier);
    }

    @Override
    public String getInventoryName() {
        return "gui.carpentermf.name";
    }

    public void setContainer(ContainerCarpenterMF container) {
        bindMatrix(container);
    }

    @Override
    protected int benchTier() {
        return tier;
    }

    @Override
    protected GridRecipe.Found find(InventoryCrafting matrix) {
        return CraftingManagerCarpenter.getInstance().find(matrix);
    }

    @Override
    protected ItemStack repair(InventoryCrafting matrix) {
        return CraftingManagerCarpenter.getInstance().findRepairResult(matrix);
    }

    public boolean tryCraft(EntityPlayer user) {
        return user != null && !PlayerModeHelper.isSpectator(user) && work(user);
    }

    @Override
    protected boolean acceptsTool(String type) {
        return !ToolHelper.NOTHING.equalsIgnoreCase(type);
    }

    @Override
    protected String getUseSound() {
        String craftSound = getCraftingSound();
        if (craftSound.equalsIgnoreCase("engineering")) {
            if (rand.nextInt(5) == 0) {
                return "random.click";
            }
            if (rand.nextInt(20) == 0) {
                return "random.door_open";
            }
            return "step.wood";
        }
        return craftSound;
    }

    @Override
    protected boolean finish(EntityPlayer user, ItemStack result) {
        // A repair already has its combined durability and the better piece's colour.
        if (result.getItem() instanceof ItemCustomArmour && REPAIR.equals(project.getRecipeId())) {
            return super.finish(user, result);
        }
        return super.finish(user, result.getItem() instanceof ItemArmourMF ? modifyArmour(result) : result);
    }

    private ItemStack modifyArmour(ItemStack result) {
        ItemArmourMF item = (ItemArmourMF) result.getItem();
        boolean canColour = item.canColour();
        int colour = -1;
        for (int a = 0; a < OUTPUT_SLOT; a++) {
            ItemStack slot = getStackInSlot(a);
            if (slot != null && slot.getItem() instanceof ItemArmor) {
                ItemArmor slotitem = (ItemArmor) slot.getItem();
                if (canColour && slotitem.hasColor(slot)) {
                    colour = slotitem.getColor(slot);
                }
                if (result.isItemStackDamageable()) {
                    result.setItemDamage(slot.getItemDamage());
                }
            }
        }
        if (colour != -1 && canColour) {
            item.func_82813_b(result, colour);
        }
        return result;
    }

    public int getToolTierNeeded() {
        return this.hammerTierRequired;
    }

    public int getCarpenterTierNeeded() {
        return this.carpenterTierRequired;
    }

    @Override
    public Requirements.Rules getRules() {
        return Requirements.CARPENTER;
    }

    @Override
    protected void display(CraftPlan plan) {
        super.display(plan);
        hammerTierRequired = plan == null ? 0 : plan.require(MFRecipeKeys.TOOL_TIER, 0);
        carpenterTierRequired = plan == null ? 0 : plan.require(MFRecipeKeys.TIER, 0);
    }

    @Override
    protected NBTTagCompound describe() {
        NBTTagCompound nbt = super.describe();
        nbt.setInteger(CraftHud.TOOL_TIER, hammerTierRequired);
        nbt.setInteger("CarpenterTier", carpenterTierRequired);
        return nbt;
    }

    @Override
    public void show(NBTTagCompound state) {
        super.show(state);
        hammerTierRequired = state.getInteger(CraftHud.TOOL_TIER);
        carpenterTierRequired = state.getInteger("CarpenterTier");
    }

    public void setToolTier(int tier) {
        hammerTierRequired = tier;
    }

    public void setRequiredCarpenter(int tier) {
        carpenterTierRequired = tier;
    }

    @Override
    public int getBenchTierNeeded() {
        return getCarpenterTierNeeded();
    }
}
