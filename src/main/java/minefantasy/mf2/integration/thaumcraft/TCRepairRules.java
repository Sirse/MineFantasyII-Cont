package minefantasy.mf2.integration.thaumcraft;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import minefantasy.mf2.api.helpers.CustomToolHelper;
import minefantasy.mf2.api.material.CustomMaterial;
import minefantasy.mf2.item.armour.ItemCustomArmour;

/** Whether an infusion may travel through a repair. {@link MFTCData} only reads and writes the tag. */
public class TCRepairRules {

    /** GridRepair already requires two single pieces of the same item. Keep vanilla repair disabled. */
    public static boolean canJoinHelmets(ItemStack first, ItemStack second) {
        if (!(first.getItem() instanceof ItemCustomArmour) || !worn(first) || !worn(second)) {
            return false;
        }
        ItemCustomArmour armour = (ItemCustomArmour) first.getItem();
        if (armour.armorType != 0 || !TCCompat.isActive()) return false;
        CustomMaterial material = armour.getCustomMaterial(first);
        if (material == null || !TCRecipes.MATERIAL_THAUMIUM.equalsIgnoreCase(material.name)
                || !sameMaterial(first, second))
            return false;
        boolean firstReveals = MFTCData.hasEffect(first, MFTCData.EFFECT_REVEALING);
        boolean secondReveals = MFTCData.hasEffect(second, MFTCData.EFFECT_REVEALING);
        // Never overwrite an unknown effect or a newer schema on the other piece.
        return (firstReveals || secondReveals) && (firstReveals || MFTCData.getTag(first) == null)
                && (secondReveals || MFTCData.getTag(second) == null);
    }

    private static boolean worn(ItemStack stack) {
        return stack.isItemDamaged() && stack.getItemDamage() <= stack.getMaxDamage();
    }

    /**
     * Keeps the one effect of the pair, whichever piece held it. Refuses the repair on two different effects, and when
     * the result is not of the donor material: a repair pairs two stacks of the same Item and MF keeps the material in
     * NBT, so otherwise an infusion would move onto a material the recipe refuses. A refusal yields no result, so
     * nothing is consumed.
     */
    public static boolean mergeForRepair(ItemStack result, ItemStack first, ItemStack second) {
        String firstEffect = MFTCData.getEffect(first);
        String secondEffect = MFTCData.getEffect(second);

        if (firstEffect != null && secondEffect != null && !firstEffect.equals(secondEffect)) {
            return false;
        }
        ItemStack donor = firstEffect != null ? first : secondEffect != null ? second : null;
        if (donor == null) {
            return true;
        }
        if (!sameMaterial(result, donor)) {
            return false;
        }
        NBTTagCompound tag = MFTCData.getTag(donor);
        if (tag == null) {
            return true;
        }
        if (!result.hasTagCompound()) {
            result.setTagCompound(new NBTTagCompound());
        }
        result.getTagCompound().setTag(MFTCData.TAG, (NBTTagCompound) tag.copy());
        return true;
    }

    /** Two pieces with no material at all count as matching. */
    private static boolean sameMaterial(ItemStack result, ItemStack donor) {
        CustomMaterial resultMaterial = CustomMaterial.getMaterialFor(result, CustomToolHelper.slot_main);
        CustomMaterial donorMaterial = CustomMaterial.getMaterialFor(donor, CustomToolHelper.slot_main);
        if (resultMaterial == null || donorMaterial == null) {
            return resultMaterial == donorMaterial;
        }
        return resultMaterial.name.equalsIgnoreCase(donorMaterial.name);
    }
}
