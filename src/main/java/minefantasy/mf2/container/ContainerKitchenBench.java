package minefantasy.mf2.container;

import net.minecraft.entity.player.InventoryPlayer;

import minefantasy.mf2.block.tileentity.TileEntityKitchenBench;

public class ContainerKitchenBench extends ContainerGridBench {

    public ContainerKitchenBench(InventoryPlayer user, TileEntityKitchenBench tile) {
        super(user, tile, true);
        if (user != null) {
            trackFloat(() -> tile.dirtyProgress, value -> tile.dirtyProgress = value);
            trackFloat(tile::getDirtyMax, tile::setDirtyMax);
        }
    }

    public ContainerKitchenBench(TileEntityKitchenBench tile) {
        this(null, tile);
    }
}
