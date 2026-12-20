package minefantasy.mf2.block.tileentity;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.StatCollector;

import minefantasy.mf2.api.crafting.engineer.IBombComponent;
import minefantasy.mf2.api.knowledge.ResearchLogic;
import minefantasy.mf2.api.recipe.CraftPlan;
import minefantasy.mf2.api.recipe.RecipeId;
import minefantasy.mf2.item.gadget.ItemBomb;
import minefantasy.mf2.item.gadget.ItemExplodingArrow;
import minefantasy.mf2.item.list.ToolListMF;
import minefantasy.mf2.knowledge.KnowledgeListMF;
import minefantasy.mf2.network.NetworkUtils;

public class TileEntityBombBench extends TileEntityAssemblyBench {

    public static final int CASE_SLOT = 0;
    public static final int POWDER_SLOT = 1;
    public static final int FILLING_SLOT = 2;
    public static final int FUSE_SLOT = 3;
    public static final int SPARE_SLOT = OUTPUT_SLOT + 1;

    private static final RecipeId ASSEMBLY = RecipeId.of("minefantasy2", "bomb_bench/assembly");

    public TileEntityBombBench() {
        super(SPARE_SLOT + 1, 2);
    }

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

    public boolean tryCraft(EntityPlayer user, boolean pressUsed) {
        boolean sticky = !pressUsed && ResearchLogic.hasInfoUnlocked(user, KnowledgeListMF.stickybomb)
                && user.getHeldItem() != null
                && user.getHeldItem().getItem() == Items.slime_ball;
        if (!worldObj.isRemote && sticky && applySlime(user)) {
            NetworkUtils.afterBlockUse(user);
            return true;
        }
        return assemble(user, pressUsed);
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

    /**
     * Takes one of each component and puts the result into the output, the components' containers into the spare slot;
     * all of it or nothing, if the output is taken by something else or a component is no longer there.
     */
    @Override
    protected CraftPlan assembly(ItemStack result) {
        boolean isArrow = isProjectile();
        CraftPlan.Builder plan = CraftPlan.builder(ASSEMBLY, 0, OUTPUT_SLOT).returns(SPARE_SLOT);
        for (int slot = 0; slot < OUTPUT_SLOT; slot++) {
            ItemStack part = getStackInSlot(slot);
            if (part != null && !(isArrow && slot == FUSE_SLOT)) {
                plan.consume(slot, part, 1, part, null);
            }
        }
        return plan.output(result).build();
    }

    private boolean isProjectile() {
        return isMatch(CASE_SLOT, "arrow") || isMatch(CASE_SLOT, "bolt");
    }

    @Override
    protected ItemStack findResult() {
        String type = getComponentType(getStackInSlot(CASE_SLOT));
        if (type == null || !isMatch(POWDER_SLOT, "powder")
                || (getStackInSlot(FILLING_SLOT) != null && !isMatch(FILLING_SLOT, "filling")))
            return null;
        Item design = getDesignCrafted(type);
        byte powder = getComponentTier(getStackInSlot(POWDER_SLOT));
        if (design == null || powder < 0) return null;
        byte filling = getComponentTier(getStackInSlot(FILLING_SLOT));
        if (isProjectile()) return ItemExplodingArrow.createBombArrow(design, powder, filling);
        if (!isMatch(FUSE_SLOT, "fuse")) return null;
        byte fuse = getComponentTier(getStackInSlot(FUSE_SLOT));
        if (fuse < 0) return null;
        return ItemBomb
                .createExplosive(design, getComponentTier(getStackInSlot(CASE_SLOT)), filling, fuse, powder, 1, false);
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
        return isMatch(getStackInSlot(slot), type);
    }

    @Override
    public String getInventoryName() {
        return "gui.bombcraftmf.name";
    }

    @Override
    public boolean isItemValidForSlot(int slot, ItemStack item) {
        switch (slot) {
            case CASE_SLOT:
                return isMatch(item, "bolt") || isMatch(item, "arrow")
                        || isMatch(item, "bombcase")
                        || isMatch(item, "minecase");
            case POWDER_SLOT:
                return isMatch(item, "powder");
            case FILLING_SLOT:
                return isMatch(item, "filling");
            case FUSE_SLOT:
                return isMatch(item, "fuse");
            default:
                return false;
        }
    }

    @Override
    public String getLocalisedName() {
        return StatCollector.translateToLocal("tile.bombBench.name");
    }
}
