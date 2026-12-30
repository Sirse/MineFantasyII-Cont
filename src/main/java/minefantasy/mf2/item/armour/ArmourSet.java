package minefantasy.mf2.item.armour;

import java.util.List;

import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;

import minefantasy.mf2.api.armour.ArmourDesign;

/** Four forged pieces in registration order. Equipment slots run in the opposite direction. */
public final class ArmourSet {

    public final ItemCustomArmour helmet, chest, legs, boots;

    public ArmourSet(String style, String name, ArmourDesign design, float rating, CreativeTabs tab) {
        helmet = piece(style, name, design, rating, tab, "helmet", 0);
        chest = piece(style, name, design, rating, tab, "chest", 1);
        legs = piece(style, name, design, rating, tab, "legs", 2);
        boots = piece(style, name, design, rating, tab, "boots", 3);
    }

    private static ItemCustomArmour piece(String style, String name, ArmourDesign design, float rating,
            CreativeTabs tab, String part, int slot) {
        String texture = name + (slot == 2 ? "_layer_2" : "_layer_1");
        ItemCustomArmour piece = new ItemCustomArmour(style, name + "_" + part, design, slot, texture, 0);
        piece.modifyRating(rating).setCreativeTab(tab);
        return piece;
    }

    public void addTo(List<ItemStack> list, String metal) {
        list.add(helmet.construct(metal));
        list.add(chest.construct(metal));
        list.add(legs.construct(metal));
        list.add(boots.construct(metal));
    }

    public void equip(EntityLivingBase mob, String metal) {
        mob.setCurrentItemOrArmor(1, boots.construct(metal));
        mob.setCurrentItemOrArmor(2, legs.construct(metal));
        mob.setCurrentItemOrArmor(3, chest.construct(metal));
        mob.setCurrentItemOrArmor(4, helmet.construct(metal));
    }
}
