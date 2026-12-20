package minefantasy.mf2.item.archery;

import java.util.HashSet;
import java.util.Set;
import java.util.function.Predicate;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import minefantasy.mf2.MineFantasyII;
import minefantasy.mf2.api.archery.AmmoMechanicsMF;
import minefantasy.mf2.api.archery.IArrowHandler;
import minefantasy.mf2.api.archery.ISpecialBow;
import minefantasy.mf2.api.helpers.Drops;
import minefantasy.mf2.api.helpers.PlayerModeHelper;
import minefantasy.mf2.entity.EntityArrowMF;
import minefantasy.mf2.integration.Offhand;

/** Server payment and projectile creation shared by bows and crossbows. */
public final class ArrowShot {

    private ArrowShot() {}

    // Forge fires join events synchronously. A listener must not spend the same shot twice.
    private static final Set<EntityPlayer> firing = new HashSet<>();

    public static boolean held(EntityPlayer user, ItemStack weapon) {
        return weapon != null && weapon.stackSize == 1
                && user.isEntityAlive()
                && !PlayerModeHelper.isSpectator(user)
                && (user.getHeldItem() == weapon || Offhand.item(user) == weapon);
    }

    public static boolean infinite(EntityPlayer user, ItemStack weapon) {
        return user.capabilities.isCreativeMode
                || EnchantmentHelper.getEnchantmentLevel(Enchantment.infinity.effectId, weapon) > 0;
    }

    public static boolean canUse(World world, EntityPlayer user, ItemStack weapon, Item expected) {
        return world == user.worldObj && held(user, weapon) && weapon.getItem() == expected;
    }

    /** Pass the hand to both GUI factories before Backhand restores the selected hotbar slot. */
    public static boolean startDraw(World world, EntityPlayer user, ItemStack weapon, Item expected) {
        if (!canUse(world, user, weapon, expected)) return false;
        if (!user.isSneaking() && !shouldReload(user, weapon)) return true;
        if (!world.isRemote) user.openGui(MineFantasyII.instance, 1, world, 1, Offhand.item(user) == weapon ? 1 : 0, 0);
        return false;
    }

    public static boolean shouldReload(EntityPlayer user, ItemStack weapon) {
        return !user.capabilities.isCreativeMode && AmmoMechanicsMF.isDepleted(weapon);
    }

    public static boolean bow(EntityPlayer user, ItemStack weapon, float charge) {
        boolean free = infinite(user, weapon);
        return fire(user, weapon, false, free, arrow -> {
            for (IArrowHandler handler : AmmoMechanicsMF.handlers) {
                // A refused spawn is final. Only unsupported ammunition passes to another handler.
                if (handler instanceof BowArrowHandler) {
                    if (!((BowArrowHandler) handler).accepts(arrow)) continue;
                    return handler.onFireArrow(user.worldObj, arrow, weapon, user, charge, free);
                }
                if (handler.onFireArrow(user.worldObj, arrow.copy(), weapon, user, charge, free)) return true;
            }
            return false;
        });
    }

    public static boolean magazine(EntityPlayer user, ItemStack weapon, Predicate<ItemStack> launch) {
        return fire(user, weapon, true, AmmoMechanicsMF.isVirtualLoad(weapon), launch);
    }

    private static ItemStack read(ItemStack weapon, boolean magazine) {
        return magazine ? AmmoMechanicsMF.getArrowOnBow(weapon) : AmmoMechanicsMF.getAmmo(weapon);
    }

    private static void write(ItemStack weapon, boolean magazine, ItemStack stack, boolean virtual) {
        if (magazine) AmmoMechanicsMF.putAmmoOnFirearm(weapon, stack, virtual);
        else AmmoMechanicsMF.setAmmo(weapon, stack);
    }

    private static boolean fire(EntityPlayer user, ItemStack weapon, boolean magazine, boolean free,
            Predicate<ItemStack> launch) {
        if (user.worldObj.isRemote || !held(user, weapon) || !firing.add(user)) return false;
        try {
            ItemStack original = read(weapon, magazine);
            if (original == null && (magazine || !free)) return false;
            if (original != null && (original.stackSize <= 0 || original.stackSize > original.getMaxStackSize()))
                return false;
            ItemStack shot = original == null ? new ItemStack(Items.arrow) : original.copy();
            shot.stackSize = 1;
            boolean spend = magazine || !free;
            ItemStack remaining = null;
            if (spend) {
                if (original.stackSize > 1) {
                    remaining = original.copy();
                    --remaining.stackSize;
                }
                write(weapon, magazine, remaining, free);
            }
            boolean fired = false;
            try {
                fired = launch.test(shot.copy());
            } finally {
                if (!fired && spend) {
                    if (weapon.stackSize > 0 && ItemStack.areItemStacksEqual(remaining, read(weapon, magazine))
                            && (!magazine || remaining == null || AmmoMechanicsMF.isVirtualLoad(weapon) == free)) {
                        write(weapon, magazine, original, free);
                    } else if (!free) Drops.giveOrDrop(user, shot);
                }
            }
            if (fired) AmmoMechanicsMF.damageContainer(weapon, user);
            return fired;
        } finally {
            firing.remove(user);
        }
    }

    public static boolean spawn(World world, EntityPlayer user, ItemStack weapon, ItemStack arrow, float spread,
            float power, boolean free) {
        if (world.isRemote || !Float.isFinite(spread) || !Float.isFinite(power) || power <= 0) return false;
        EntityArrowMF projectile = new EntityArrowMF(world, user, spread, power * 2F);
        if (arrow.getItem() == Items.arrow) projectile.setArrow(arrow).setArrowTex("standard_arrow");
        else if (arrow.getItem() instanceof ItemArrowMF)
            projectile = ((ItemArrowMF) arrow.getItem()).getFiredArrow(projectile, arrow);
        else return false;
        if (projectile == null) return false;
        projectile.setPower(1F + .25F * EnchantmentHelper.getEnchantmentLevel(Enchantment.power.effectId, weapon));
        int punch = EnchantmentHelper.getEnchantmentLevel(Enchantment.punch.effectId, weapon);
        if (punch > 0) projectile.setKnockbackStrength(punch);
        if (EnchantmentHelper.getEnchantmentLevel(Enchantment.flame.effectId, weapon) > 0) projectile.setFire(100);
        if (weapon.getItem() instanceof ISpecialBow) {
            Entity modified = ((ISpecialBow) weapon.getItem()).modifyArrow(weapon, projectile);
            if (!(modified instanceof EntityArrowMF)) return false;
            projectile = (EntityArrowMF) modified;
        }
        if (free) projectile.canBePickedUp = 2;
        return world.spawnEntityInWorld(projectile);
    }
}
