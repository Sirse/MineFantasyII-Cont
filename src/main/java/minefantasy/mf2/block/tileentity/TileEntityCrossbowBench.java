package minefantasy.mf2.block.tileentity;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.StatCollector;

import minefantasy.mf2.api.crafting.engineer.ICrossbowPart;
import minefantasy.mf2.api.recipe.CraftPlan;
import minefantasy.mf2.api.recipe.RecipeId;
import minefantasy.mf2.item.list.ToolListMF;

public class TileEntityCrossbowBench extends TileEntityAssemblyBench {

    public static final int STOCK_SLOT = 0;
    public static final int MECHANISM_SLOT = 1;
    public static final int MOD_SLOT = 2;
    public static final int MUZZLE_SLOT = 3;

    private static final RecipeId ASSEMBLY = RecipeId.of("minefantasy2", "crossbow_bench/assembly");

    public TileEntityCrossbowBench() {
        super(OUTPUT_SLOT + 1, 10);
    }

    private static ICrossbowPart getCrossbowPart(ItemStack item) {
        if (item != null && item.getItem() instanceof ICrossbowPart) {
            return (ICrossbowPart) item.getItem();
        }
        return null;
    }

    public static boolean isMatch(ItemStack item, String var) {
        ICrossbowPart part = getCrossbowPart(item);
        return part != null && var != null && var.equalsIgnoreCase(part.getComponentType());
    }

    public boolean tryCraft(EntityPlayer user) {
        return assemble(user, false);
    }

    @Override
    protected boolean needsEmptyOutput() {
        return true;
    }

    @Override
    protected CraftPlan assembly(ItemStack result) {
        CraftPlan.Builder builder = CraftPlan.builder(ASSEMBLY, 0, OUTPUT_SLOT);
        GridProject.addGrid(builder, this, OUTPUT_SLOT, null, false);
        return builder.output(result).build();
    }

    @Override
    protected ItemStack findResult() {
        for (int slot = 0; slot < OUTPUT_SLOT; slot++) {
            ItemStack part = getStackInSlot(slot);
            if (part != null && (part.stackSize <= 0 || !isItemValidForSlot(slot, part))) return null;
        }
        ICrossbowPart stock = getCrossbowPart(getStackInSlot(STOCK_SLOT));
        ICrossbowPart head = getCrossbowPart(getStackInSlot(MECHANISM_SLOT));
        ICrossbowPart mod = getCrossbowPart(getStackInSlot(MOD_SLOT));
        ICrossbowPart muzzle = getCrossbowPart(getStackInSlot(MUZZLE_SLOT));

        if (stock == null || head == null) return null;

        return ToolListMF.crossbow_custom.constructCrossbow(stock, head, mod, muzzle);
    }

    @Override
    public String getInventoryName() {
        return "gui.crossbowcraftmf.name";
    }

    @Override
    public boolean isItemValidForSlot(int slot, ItemStack item) {
        switch (slot) {
            case STOCK_SLOT:
                return isMatch(item, "stock");
            case MECHANISM_SLOT:
                return isMatch(item, "mechanism");
            case MOD_SLOT:
                return isMatch(item, "mod");
            case MUZZLE_SLOT:
                return isMatch(item, "muzzle");
            default:
                return false;
        }
    }

    @Override
    public String getLocalisedName() {
        return StatCollector.translateToLocal("tile.crossbowBench.name");
    }
}
