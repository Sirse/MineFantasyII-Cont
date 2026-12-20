package minefantasy.mf2.block.tileentity;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.StatCollector;

import minefantasy.mf2.api.crafting.IBasicMetre;
import minefantasy.mf2.api.crafting.engineer.ICrossbowPart;
import minefantasy.mf2.api.helpers.ToolHelper;
import minefantasy.mf2.api.recipe.CraftPlan;
import minefantasy.mf2.api.recipe.RecipeId;
import minefantasy.mf2.item.list.ToolListMF;

public class TileEntityCrossbowBench extends TileEntityStation implements IBasicMetre {

    public float progress;
    public float maxProgress = GridProject.ASSEMBLY_TIME;
    public boolean hasRecipe;
    /**
     * Stock, Head, Mod, Muzzle, Result
     */
    private ItemStack[] inv = new ItemStack[5];
    private static final RecipeId ASSEMBLY = RecipeId.of("minefantasy2", "crossbow_bench/assembly");
    private final CraftState craft = new CraftState();

    private static ICrossbowPart getCrossbowPart(ItemStack item) {
        if (item != null && item.getItem() instanceof ICrossbowPart) {
            return (ICrossbowPart) item.getItem();
        }
        return null;
    }

    public static boolean isMatch(ItemStack item, String var) {
        ICrossbowPart part = getCrossbowPart(item);
        if (part != null) {
            return part.getComponentType().equalsIgnoreCase(var);
        }
        return false;
    }

    @Override
    public void updateEntity() {
        if (worldObj.isRemote) {
            return;
        }
        sendState(false);
    }

    @Override
    public void onInventoryChanged() {
        if (worldObj != null && !worldObj.isRemote) refreshProject();
    }

    private CraftPlan refreshProject() {
        ItemStack result = findResult();
        CraftPlan plan = null;
        if (result != null) {
            CraftPlan.Builder builder = CraftPlan.builder(ASSEMBLY, 0, 4);
            GridProject.addGrid(builder, this, 4, null, false);
            plan = builder.output(result).build();
        }
        if (!craft.follow(plan) && progress != 0) {
            progress = 0;
            saveLater();
        }
        hasRecipe = plan != null;
        return plan;
    }

    public boolean tryCraft(EntityPlayer user) {
        if (!"spanner".equalsIgnoreCase(ToolHelper.getCrafterTool(user.getHeldItem()))) return false;
        if (worldObj.isRemote) return findResult() != null;
        CraftPlan plan = refreshProject();
        if (plan == null) return false;
        if (inv[4] != null) return true;

        progress = GridProject.assemble(this, user, plan, progress, maxProgress, false, 10);
        return true;
    }

    public void syncData() {
        sendState(false);
    }

    // INVENORY

    private ItemStack findResult() {
        for (int slot = 0; slot < 4; slot++) {
            if (inv[slot] != null && (inv[slot].stackSize <= 0 || !isItemValidForSlot(slot, inv[slot]))) return null;
        }
        ICrossbowPart stock = getCrossbowPart(inv[0]);
        ICrossbowPart head = getCrossbowPart(inv[1]);
        ICrossbowPart mod = getCrossbowPart(inv[2]);
        ICrossbowPart muzzle = getCrossbowPart(inv[3]);

        if (stock == null || head == null) return null;

        return ToolListMF.crossbow_custom.constructCrossbow(stock, head, mod, muzzle);
    }

    @Override
    public String getInventoryName() {
        return "gui.crossbowcraftmf.name";
    }

    @Override
    public boolean isItemValidForSlot(int slot, ItemStack item) {
        if (this.isMatch(item, "stock")) {
            return slot == 0;
        }
        if (this.isMatch(item, "mechanism")) {
            return slot == 1;
        }
        if (this.isMatch(item, "mod")) {
            return slot == 2;
        }
        if (this.isMatch(item, "muzzle")) {
            return slot == 3;
        }
        return false;
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        super.readFromNBT(nbt);

        inv = InventorySlots.read(nbt, "Items", inv.length);
        craft.read(nbt);
        maxProgress = GridProject.ASSEMBLY_TIME;
        progress = GridProject.assemblyProgress(nbt);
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
    public String getLocalisedName() {
        return StatCollector.translateToLocal("tile.crossbowBench.name");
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
        return slot == 4 ? Role.OUTPUT : Role.INPUT;
    }
}
