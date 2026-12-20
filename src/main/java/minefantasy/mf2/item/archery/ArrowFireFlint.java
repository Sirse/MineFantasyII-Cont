package minefantasy.mf2.item.archery;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

public class ArrowFireFlint extends BowArrowHandler {

    @Override
    boolean accepts(ItemStack arrow) {
        return arrow.getItem() == Items.arrow;
    }
}
