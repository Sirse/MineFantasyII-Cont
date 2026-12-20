package minefantasy.mf2.container;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

import minefantasy.mf2.block.tileentity.TileEntityCrossbowBench;

public class ContainerCrossbowBench extends ContainerAssemblyBench {

    public ContainerCrossbowBench(InventoryPlayer user, TileEntityCrossbowBench tile) {
        super(tile);

        addSlotToContainer(new SlotFiltered(tile, TileEntityCrossbowBench.STOCK_SLOT, 77, 74));
        addSlotToContainer(new SlotFiltered(tile, TileEntityCrossbowBench.MECHANISM_SLOT, 77, 48));
        addSlotToContainer(new SlotFiltered(tile, TileEntityCrossbowBench.MOD_SLOT, 52, 48));
        addSlotToContainer(new SlotFiltered(tile, TileEntityCrossbowBench.MUZZLE_SLOT, 100, 30));

        addSlotToContainer(new SlotOutput(tile, TileEntityCrossbowBench.OUTPUT_SLOT, 147, 48));

        bindPlayer(user);
    }

    @Override
    protected void onPostTransfer(EntityPlayer player, Slot slot, ItemStack moved) {
        tile.markDirty();
    }

}
