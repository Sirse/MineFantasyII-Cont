package minefantasy.mf2.item.archery;

import net.minecraft.item.ItemStack;

/**
 * This class is an example used to fire custom arrows.
 */
public class ArrowFirerMF extends BowArrowHandler {

    @Override
    boolean accepts(ItemStack arrow) {
        return arrow.getItem() instanceof ItemArrowMF
                && "arrow".equalsIgnoreCase(((ItemArrowMF) arrow.getItem()).getAmmoType(arrow));
    }
}
