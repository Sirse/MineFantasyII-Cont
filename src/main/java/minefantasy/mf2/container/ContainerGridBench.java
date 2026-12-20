package minefantasy.mf2.container;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Slot;

import minefantasy.mf2.block.tileentity.TileEntityGridBench;

abstract class ContainerGridBench extends ContainerMF {

    private final TileEntityGridBench tile;

    protected ContainerGridBench(InventoryPlayer user, TileEntityGridBench tile, boolean allowSurplus) {
        this.tile = tile;
        for (int x = 0; x < tile.width; x++) {
            for (int y = 0; y < tile.height; y++) {
                int slot = y * tile.width + x;
                this.addSlotToContainer(new SlotFiltered(tile, slot, 44 + x * 18, 54 + y * 18));
            }
        }

        int outputIndex = TileEntityGridBench.OUTPUT_SLOT;
        this.addSlotToContainer(new SlotOutput(tile, outputIndex, 174, 80));

        for (int y = 0; y < 4; y++) {
            int slot = outputIndex + 1 + y;
            this.addSlotToContainer(
                    allowSurplus ? new Slot(tile, slot, 3, 54 + y * 18) : new SlotFiltered(tile, slot, 3, 54 + y * 18));
        }

        if (user != null) {
            addPlayerInventory(user, 0, 158);
            // Only the kitchen lets players store surplus ingredients in the return slots.
            shiftClicks(tile.getSizeInventory(), 0, allowSurplus ? tile.getSizeInventory() : outputIndex);

            trackFloat(() -> tile.progress, value -> tile.progress = value);
            trackFloat(() -> tile.progressMax, value -> tile.progressMax = value);
        }
    }

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        return stillUsable(tile, player);
    }
}
