package minefantasy.mf2.block.tileentity;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.StatCollector;

import minefantasy.mf2.api.crafting.IBasicMetre;
import minefantasy.mf2.api.crafting.engineer.IBombComponent;
import minefantasy.mf2.api.helpers.ToolHelper;
import minefantasy.mf2.api.knowledge.ResearchLogic;
import minefantasy.mf2.api.recipe.CraftPlan;
import minefantasy.mf2.api.recipe.RecipeId;
import minefantasy.mf2.item.gadget.ItemBomb;
import minefantasy.mf2.item.gadget.ItemExplodingArrow;
import minefantasy.mf2.item.list.ToolListMF;
import minefantasy.mf2.knowledge.KnowledgeListMF;
import minefantasy.mf2.network.NetworkUtils;

public class TileEntityBombBench extends TileEntityStation implements IBasicMetre {

    public float progress;
    public float maxProgress = GridProject.ASSEMBLY_TIME;
    public boolean hasRecipe;
    private ItemStack[] inv = new ItemStack[6];
    private final CraftState craft = new CraftState();

    public static boolean isMatch(ItemStack item, String type) {
        String component = getComponentType(item);
        return component != null && component.equalsIgnoreCase(type);
    }

    public static String getComponentType(ItemStack item) {
        if (item != null && item.getItem() instanceof IBombComponent) {
            return ((IBombComponent) item.getItem()).getComponentType();
        }
        return null;
    }

    public static byte getComponentTier(ItemStack item) {
        if (item != null && item.getItem() instanceof IBombComponent) {
            return ((IBombComponent) item.getItem()).getTier();
        }
        return (byte) 0;
    }

    @Override
    public void updateEntity() {
        if (worldObj.isRemote) {
            return;
        }
        sendState(false);
    }

    public boolean tryCraft(EntityPlayer user, boolean pressUsed) {
        boolean sticky = !pressUsed && ResearchLogic.hasInfoUnlocked(user, KnowledgeListMF.stickybomb)
                && user.getHeldItem() != null
                && user.getHeldItem().getItem() == Items.slime_ball;
        if (!worldObj.isRemote && sticky && applySlime(user)) {
            NetworkUtils.afterBlockUse(user);
            return true;
        }
        if (!pressUsed && !"spanner".equalsIgnoreCase(ToolHelper.getCrafterTool(user.getHeldItem()))) return false;
        if (worldObj.isRemote) return findResult() != null;
        CraftPlan plan = refreshProject();
        if (plan == null) return false;
        progress = GridProject.assemble(this, user, plan, progress, maxProgress, pressUsed, 2);
        return true;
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

    /**
     * Coats the bombs in the output with slime from the hand, a ball for each bomb: the whole stack or, without slime
     * enough in hand, none of it and nothing spent.
     */
    private boolean applySlime(EntityPlayer user) {
        ItemStack res = getStackInSlot(OUTPUT_SLOT);
        ItemStack slime = user.getHeldItem();
        if (res == null || !(res.getItem() instanceof ItemBomb)
                || !res.hasTagCompound()
                || res.getTagCompound().hasKey("stickyBomb")) {
            return false;
        }
        if (slime == null || slime.getItem() != Items.slime_ball || slime.stackSize < res.stackSize) {
            return false;
        }
        slime.stackSize -= res.stackSize;
        if (slime.stackSize <= 0) {
            user.inventory.setInventorySlotContents(user.inventory.currentItem, null);
        }
        res.getTagCompound().setBoolean("stickyBomb", true);
        markDirty();
        return true;
    }

    private static final RecipeId ASSEMBLY = RecipeId.of("minefantasy2", "bomb_bench/assembly");
    private static final int OUTPUT_SLOT = 4, SPARE_SLOT = 5;

    /**
     * Takes one of each component and puts the result into the output, the components' containers into the spare slot;
     * all of it or nothing, if the output is taken by something else or a component is no longer there.
     */
    private CraftPlan assembly(ItemStack result) {
        boolean isArrow = isMatch(0, "arrow") || isMatch(0, "bolt");
        CraftPlan.Builder plan = CraftPlan.builder(ASSEMBLY, 0, OUTPUT_SLOT).returns(SPARE_SLOT);
        for (int slot = 0; slot < 4; slot++) {
            ItemStack part = inv[slot];
            if (part != null && !(isArrow && slot == 3)) {
                plan.consume(slot, part, 1, part, null);
            }
        }
        return plan.output(result).build();
    }

    public void syncData() {
        sendState(false);
    }

    private ItemStack findResult() {
        boolean isArrow = isMatch(0, "arrow") || isMatch(0, "bolt");
        if (inv[2] != null && !isMatch(2, "filling")) return null;
        if (!isMatch(1, "powder") || (!isArrow && !isMatch(3, "fuse"))) {
            return null;
        }
        byte caseTier = -1;
        byte filling = 0;
        byte fuse = -1;
        byte powder = -1;
        Item design = null;
        String com0 = getComponentType(inv[0]);
        String com1 = getComponentType(inv[1]);
        String com2 = getComponentType(inv[2]);
        String com3 = getComponentType(inv[3]);
        if (com0 != null) {
            caseTier = getComponentTier(inv[0]);
            String type = com0;
            design = getDesignCrafted(type);
        }
        if (com1 != null) {
            if (com1.equalsIgnoreCase("powder")) {
                powder = getComponentTier(inv[1]);
            } else {
                return null;
            }
        } else return null;
        if (com2 != null) {
            if (com2.equalsIgnoreCase("filling")) {
                filling = getComponentTier(inv[2]);
            } else {
                return null;
            }
        }
        if (isArrow || com3 != null) {
            if (!isArrow) {
                if (com3.equalsIgnoreCase("fuse")) {
                    fuse = getComponentTier(inv[3]);
                } else {
                    return null;
                }
            }
        } else return null;

        if (design != null && isArrow && powder > -1) {
            return ItemExplodingArrow.createBombArrow(design, powder, filling);
        } else if (design != null && fuse > -1 && powder > -1) {
            return ItemBomb.createExplosive(design, caseTier, filling, fuse, powder, 1, false);
        }
        return null;
    }

    private Item getDesignCrafted(String type) {
        if (type.equalsIgnoreCase("bombcase")) {
            return ToolListMF.bomb_custom;
        }
        if (type.equalsIgnoreCase("minecase")) {
            return ToolListMF.mine_custom;
        }
        if (type.equalsIgnoreCase("arrow")) {
            return ToolListMF.exploding_arrow;
        }
        if (type.equalsIgnoreCase("bolt")) {
            return ToolListMF.exploding_bolt;
        }
        return null;
    }

    private boolean isMatch(int slot, String type) {
        return isMatch(inv[slot], type);
    }

    // INVENORY

    @Override
    public String getInventoryName() {
        return "gui.bombcraftmf.name";
    }

    @Override
    public boolean isItemValidForSlot(int slot, ItemStack item) {
        if (this.isMatch(item, "bolt") || this.isMatch(item, "arrow")
                || this.isMatch(item, "bombcase")
                || this.isMatch(item, "minecase")) {
            return slot == 0;
        }
        if (this.isMatch(item, "powder")) {
            return slot == 1;
        }
        if (this.isMatch(item, "filling")) {
            return slot == 2;
        }
        if (this.isMatch(item, "fuse")) {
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
        return StatCollector.translateToLocal("tile.bombBench.name");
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
        return slot == OUTPUT_SLOT || slot == SPARE_SLOT ? Role.OUTPUT : Role.INPUT;
    }
}
