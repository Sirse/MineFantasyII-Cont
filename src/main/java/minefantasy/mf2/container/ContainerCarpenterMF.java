package minefantasy.mf2.container;

import net.minecraft.entity.player.InventoryPlayer;

import minefantasy.mf2.block.tileentity.TileEntityCarpenterMF;

public class ContainerCarpenterMF extends ContainerGridBench {

    public ContainerCarpenterMF(InventoryPlayer user, TileEntityCarpenterMF tile) {
        super(user, tile, false);
        if (user != null) {
            trackInt(tile::getToolTierNeeded, tile::setToolTier);
            trackInt(tile::getCarpenterTierNeeded, tile::setRequiredCarpenter);
        }
    }

    public ContainerCarpenterMF(TileEntityCarpenterMF tile) {
        this(null, tile);
    }
}
