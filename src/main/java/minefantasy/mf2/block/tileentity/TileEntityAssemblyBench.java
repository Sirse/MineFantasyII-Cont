package minefantasy.mf2.block.tileentity;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import minefantasy.mf2.api.crafting.IBasicMetre;
import minefantasy.mf2.api.helpers.ToolHelper;
import minefantasy.mf2.api.recipe.CraftInventory;
import minefantasy.mf2.api.recipe.CraftPlan;
import minefantasy.mf2.api.rpg.SkillList;

/** Four component slots, followed by the product and any container returns. */
public abstract class TileEntityAssemblyBench extends TileEntityStation implements IBasicMetre {

    public static final int OUTPUT_SLOT = 4;
    private static final float ASSEMBLY_TIME = 25F;

    private final CraftState craft = new CraftState();
    private final int experience;
    private ItemStack[] inv;
    public float progress;
    public float maxProgress = ASSEMBLY_TIME;
    public boolean hasRecipe;

    protected TileEntityAssemblyBench(int slotCount, int experience) {
        inv = new ItemStack[slotCount];
        this.experience = experience;
    }

    protected abstract ItemStack findResult();

    protected abstract CraftPlan assembly(ItemStack result);

    @Override
    public void updateEntity() {
        if (!worldObj.isRemote) syncData();
    }

    public void syncData() {
        sendState(false);
    }

    @Override
    public void onInventoryChanged() {
        if (worldObj != null && !worldObj.isRemote) refreshProject();
    }

    private CraftPlan refreshProject() {
        ItemStack result = findResult();
        CraftPlan plan = result == null ? null : assembly(result);
        if (!craft.follow(plan) && progress != 0) {
            progress = 0;
            saveLater();
        }
        hasRecipe = plan != null;
        return plan;
    }

    /** A crossbow needs its own slot. Stackable products are checked by the plan. */
    protected boolean needsEmptyOutput() {
        return false;
    }

    /** Only the bomb press can work without a player. */
    final boolean assemble(EntityPlayer user, boolean press) {
        if (!press && !"spanner".equalsIgnoreCase(ToolHelper.getCrafterTool(user.getHeldItem()))) return false;
        if (worldObj.isRemote) return findResult() != null;
        CraftPlan plan = refreshProject();
        if (plan == null) return false;
        if (needsEmptyOutput() && inv[OUTPUT_SLOT] != null) return true;
        CraftInventory inventory = CraftInventory.of(this);
        if (!plan.canApplySpilling(inventory)) return true;

        float work = maxProgress;
        if (!press) {
            work = progress + GridProject.hit(user, ToolHelper.getCrafterEfficiency(user.getHeldItem()));
            ToolHelper.wearCrafterTool(user);
            worldObj.playSoundEffect(xCoord + 0.5, yCoord, zCoord + 0.5, "minefantasy2:block.twistbolt", 0.25F, 1.0F);
        }
        saveLater();
        if (work < maxProgress) {
            progress = work;
            return true;
        }

        List<ItemStack> spill = new ArrayList<>();
        if (plan.apply(inventory, spill)) {
            GridProject.drop(this, spill);
            worldObj.playSoundEffect(xCoord + 0.5, yCoord, zCoord + 0.5, "random.door_open", 0.35F, 0.5F);
            if (user != null) SkillList.engineering.addXP(user, experience);
        }
        progress = 0;
        return true;
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        super.readFromNBT(nbt);

        inv = InventorySlots.read(nbt, "Items", inv.length);
        craft.read(nbt);
        maxProgress = ASSEMBLY_TIME;
        float work = nbt.getFloat("progress");
        progress = work > 0 && work < maxProgress ? work : 0F;
        hasRecipe = nbt.getBoolean("hasRecipe");
    }

    @Override
    public void writeToNBT(NBTTagCompound nbt) {
        super.writeToNBT(nbt);

        InventorySlots.write(nbt, "Items", inv);
        craft.write(nbt);
        nbt.setFloat("progress", progress);
        nbt.setFloat("maxProgress", maxProgress);
        nbt.setBoolean("hasRecipe", hasRecipe);
    }

    @Override
    public int getMetreScale(int size) {
        return (int) Math.min(size, size / maxProgress * progress);
    }

    @Override
    public boolean shouldShowMetre() {
        return true;
    }

    @Override
    protected ItemStack[] slots() {
        return inv;
    }

    @Override
    protected NBTTagCompound describe() {
        NBTTagCompound state = new NBTTagCompound();
        state.setFloat("Progress", progress);
        state.setFloat("MaxProgress", maxProgress);
        state.setBoolean("HasRecipe", hasRecipe);
        return state;
    }

    @Override
    public void show(NBTTagCompound state) {
        progress = state.getFloat("Progress");
        maxProgress = state.getFloat("MaxProgress");
        hasRecipe = state.getBoolean("HasRecipe");
    }

    @Override
    public Role role(int slot) {
        return slot >= OUTPUT_SLOT && slot < inv.length ? Role.OUTPUT : Role.INPUT;
    }
}
