package minefantasy.mf2.container;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

import minefantasy.mf2.block.tileentity.TileEntityBombBench;

public class ContainerBombBench extends ContainerAssemblyBench {

    public ContainerBombBench(InventoryPlayer playerInv, TileEntityBombBench tile) {
        super(tile);

        addSlotToContainer(new SlotFiltered(tile, TileEntityBombBench.CASE_SLOT, 77, 74));
        addSlotToContainer(new SlotFiltered(tile, TileEntityBombBench.POWDER_SLOT, 77, 48));
        addSlotToContainer(new SlotFiltered(tile, TileEntityBombBench.FILLING_SLOT, 52, 23));
        addSlotToContainer(new SlotFiltered(tile, TileEntityBombBench.FUSE_SLOT, 102, 23));

        addSlotToContainer(new SlotOutput(tile, TileEntityBombBench.OUTPUT_SLOT, 147, 48));
        addSlotToContainer(new SlotOutput(tile, TileEntityBombBench.SPARE_SLOT, 147, 75));

        bindPlayer(playerInv);
        trackFloat(() -> tile.maxProgress, v -> tile.maxProgress = v);
        trackInt(() -> tile.hasRecipe ? 1 : 0, v -> tile.hasRecipe = v == 1);
    }

    @Override
    protected void onPostTransfer(EntityPlayer player, Slot slot, ItemStack moved) {
        tile.onInventoryChanged();
    }
}
