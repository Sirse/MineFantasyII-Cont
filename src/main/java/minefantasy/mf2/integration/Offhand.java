package minefantasy.mf2.integration;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;

import cpw.mods.fml.common.Loader;
import mods.battlegear2.api.core.IBattlePlayer;
import mods.battlegear2.api.shield.IShield;
import xonin.backhand.api.core.BackhandUtils;

/** The offhand item, which only Backhand gives players; without it there is none. */
public final class Offhand {

    private Offhand() {}

    public static ItemStack item(EntityLivingBase user) {
        if (!(user instanceof EntityPlayer) || !Loader.isModLoaded("backhand")) {
            return null;
        }
        return BackhandUtils.getOffhandItem((EntityPlayer) user);
    }

    public static boolean holds(EntityPlayer player, ItemStack stack) {
        return stack != null && stack.stackSize > 0 && (stack == player.getHeldItem() || stack == item(player));
    }

    /** Battlegear tracks a raised shield separately from vanilla item use. */
    public static ItemStack raisedShield(EntityPlayer player) {
        ItemStack shield = item(player);
        return isShield(shield) && blocking(player) ? shield : null;
    }

    private static boolean blocking(EntityPlayer player) {
        return player instanceof IBattlePlayer && ((IBattlePlayer) player).battlegear2$isBlockingWithShield();
    }

    public static void lowerShield(EntityPlayer player) {
        if (raisedShield(player) != null) ((IBattlePlayer) player).battlegear2$setBlockingWithShield(false);
    }

    /** Remove only the original stack, including a weapon just broken by a parry. */
    public static boolean detach(EntityLivingBase user, ItemStack stack) {
        if (stack == null || user.worldObj.isRemote) return false;
        if (user instanceof EntityPlayer && item(user) == stack) {
            EntityPlayer player = (EntityPlayer) user;
            lowerShield(player);
            BackhandUtils.setPlayerOffhandItem(player, null);
        } else if (user.getHeldItem() == stack) user.setCurrentItemOrArmor(0, null);
        else return false;
        if (user instanceof EntityPlayer) ((EntityPlayer) user).inventory.markDirty();
        return true;
    }

    /** Whether the item is a shield: only Battlegear has them. */
    public static boolean isShield(ItemStack item) {
        return item != null && item.stackSize > 0 && Loader.isModLoaded("battlegear2") && isBattlegearShield(item);
    }

    /** Kept apart so the Battlegear interface is only loaded when the mod is there. */
    private static boolean isBattlegearShield(ItemStack item) {
        return item.getItem() instanceof IShield;
    }
}
