package minefantasy.mf2.container;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;

import minefantasy.mf2.block.tileentity.TileEntityAssemblyBench;

/** Assembly windows put all station slots before the player inventory. */
abstract class ContainerAssemblyBench extends ContainerMF {

    protected final TileEntityAssemblyBench tile;

    ContainerAssemblyBench(TileEntityAssemblyBench tile) {
        this.tile = tile;
    }

    protected final void bindPlayer(InventoryPlayer inventory) {
        shiftClicks(tile.getSizeInventory(), 0, TileEntityAssemblyBench.OUTPUT_SLOT);
        addPlayerInventory(inventory, 0, 126);
        trackFloat(() -> tile.progress, value -> tile.progress = value);
    }

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        return stillUsable(tile, player);
    }
}
