package minefantasy.mf2.item.archery;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import minefantasy.mf2.api.archery.IArrowHandler;
import minefantasy.mf2.api.archery.ISpecialBow;

abstract class BowArrowHandler implements IArrowHandler {

    abstract boolean accepts(ItemStack arrow);

    @Override
    public boolean onFireArrow(World world, ItemStack arrow, ItemStack bow, EntityPlayer user, float charge,
            boolean infinite) {
        if (world.isRemote || bow == null || arrow == null || !accepts(arrow) || charge < .1F) return false;
        float power = Math.min(1F, charge);
        float spread = 1F;
        if (bow.getItem() instanceof ISpecialBow) {
            ISpecialBow special = (ISpecialBow) bow.getItem();
            power *= special.getRange(bow);
            spread = special.getSpread(bow);
        }
        return ArrowShot.spawn(world, user, bow, arrow, spread, power, infinite);
    }
}
