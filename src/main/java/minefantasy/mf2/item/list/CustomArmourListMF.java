package minefantasy.mf2.item.list;

import net.minecraft.creativetab.CreativeTabs;

import minefantasy.mf2.api.armour.ArmourDesign;
import minefantasy.mf2.item.armour.ArmourSet;
import minefantasy.mf2.item.armour.ItemArmourMF;

public class CustomArmourListMF {

    public static ArmourSet scale, chain, splint, plate;

    public static ItemArmourMF standard_scale_helmet, standard_scale_chest, standard_scale_legs, standard_scale_boots;
    public static ItemArmourMF standard_chain_helmet, standard_chain_chest, standard_chain_legs, standard_chain_boots;
    public static ItemArmourMF standard_splint_helmet, standard_splint_chest, standard_splint_legs,
            standard_splint_boots;
    public static ItemArmourMF standard_plate_helmet, standard_plate_chest, standard_plate_legs, standard_plate_boots;

    public static void load() {
        String design = "standard";
        CreativeTabs tab = CreativeTabMF.tabArmour;
        scale = new ArmourSet(design, "scale", ArmourDesign.SCALEMAIL, 1F, tab);
        standard_scale_helmet = scale.helmet;
        standard_scale_chest = scale.chest;
        standard_scale_legs = scale.legs;
        standard_scale_boots = scale.boots;

        chain = new ArmourSet(design, "chain", ArmourDesign.CHAINMAIL, 1F, tab);
        standard_chain_helmet = chain.helmet;
        standard_chain_chest = chain.chest;
        standard_chain_legs = chain.legs;
        standard_chain_boots = chain.boots;

        splint = new ArmourSet(design, "splint", ArmourDesign.SPLINTMAIL, 1F, tab);
        standard_splint_helmet = splint.helmet;
        standard_splint_chest = splint.chest;
        standard_splint_legs = splint.legs;
        standard_splint_boots = splint.boots;

        plate = new ArmourSet(design, "plate", ArmourDesign.FIELDPLATE, 1F, tab);
        standard_plate_helmet = plate.helmet;
        standard_plate_chest = plate.chest;
        standard_plate_legs = plate.legs;
        standard_plate_boots = plate.boots;

    }
}
