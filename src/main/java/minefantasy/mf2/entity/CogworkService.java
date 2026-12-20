package minefantasy.mf2.entity;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;

import minefantasy.mf2.api.helpers.CustomToolHelper;
import minefantasy.mf2.api.helpers.Drops;
import minefantasy.mf2.api.helpers.PlayerModeHelper;
import minefantasy.mf2.api.helpers.PowerArmour;
import minefantasy.mf2.api.helpers.ToolHelper;
import minefantasy.mf2.api.material.CustomMaterial;
import minefantasy.mf2.config.ConfigArmour;
import minefantasy.mf2.item.list.ComponentListMF;

/** Seeing to a cogwork suit by hand: fuelling it, and in a repair frame bolting plating on or spannering it off. */
final class CogworkService {

    private CogworkService() {}

    private static boolean canService(EntityCogwork cog, EntityPlayer user, ItemStack item) {
        return !cog.worldObj.isRemote && !cog.isDead
                && user.worldObj == cog.worldObj
                && !PlayerModeHelper.isSpectator(user)
                && item == user.getHeldItem()
                && item.stackSize > 0;
    }

    /** Fuels the suit from the held item, if it burns; whether it was fuel. */
    static boolean refuel(EntityCogwork cog, EntityPlayer user, ItemStack item) {
        float fuelItem = PowerArmour.getFuelValue(item);
        if (fuelItem <= 0) {
            return false;
        }
        if (!canService(cog, user, item)) return true;
        float fuel = cog.getFuel();
        float max = cog.getMaxFuel();
        float next = Math.min(max, fuel + Math.max(0F, fuelItem * ConfigArmour.cogworkFuelUnits));
        if (next > fuel) Drops.useFuel(user, item, () -> {
            cog.setFuel(next);
            return true;
        });
        return true;
    }

    /**
     * Fits cogwork plating to a bare suit: first each bolt it takes, one a click, then the plating itself. Whether the
     * held item was plating.
     */
    static boolean plate(EntityCogwork cog, EntityPlayer user, ItemStack item) {
        if (cog.getPlating() != null || item.getItem() != ComponentListMF.cogwork_armour) {
            return false;
        }
        if (!canService(cog, user, item)) return true;
        CustomMaterial material = CustomToolHelper.getCustomPrimaryMaterial(item);
        if (material == null || item.stackSize != 1
                || item.getMaxDamage() <= 0
                || item.getItemDamage() < 0
                || item.getItemDamage() >= item.getMaxDamage()) {
            return false;
        }
        cog.playSound("mob.horse.armor", 1.0F, 1.0F);
        int boltCount = cog.getBolts();
        if (boltCount < EntityCogwork.maxBolts) {
            if (user.capabilities.isCreativeMode || user.inventory.consumeInventoryItem(ComponentListMF.bolt)) {
                cog.setBolts(boltCount + 1);
            }
            user.swingItem();
            return true;
        }
        float damagePercent = 1F - ((float) item.getItemDamage() / (float) item.getMaxDamage());
        if (!user.capabilities.isCreativeMode) {
            --item.stackSize;
            if (item.stackSize <= 0) {
                user.setCurrentItemOrArmor(0, null);
            }
        }
        cog.setCustomMaterial(material.name);
        cog.setHealth(cog.getMaxHealth() * damagePercent);
        user.swingItem();
        return true;
    }

    /** Takes the plating and its bolts off with a spanner, handing them to the player. Whether it did. */
    static boolean unplate(EntityCogwork cog, EntityPlayer user, ItemStack item) {
        if (cog.getPlating() == null || !ToolHelper.getCrafterTool(item).equalsIgnoreCase("spanner")) {
            return false;
        }
        if (!canService(cog, user, item)) return true;
        int bolts = cog.getBolts();
        float damage = 1F - cog.getHealth() / cog.getMaxHealth();
        ItemStack plating = ComponentListMF.cogwork_armour.createComm(cog.getPlating().name, 1, damage);
        // Detach everything before the first item event can re-enter this interaction.
        cog.setBolts(0);
        cog.setCustomMaterial("");
        cog.playSound("mob.horse.armor", 1.2F, 1.0F);
        user.swingItem();
        if (!user.capabilities.isCreativeMode) {
            if (bolts > 0) Drops.giveOrDrop(user, new ItemStack(ComponentListMF.bolt, bolts));
            Drops.giveOrDrop(user, plating);
        }
        cog.playSound("mob.irongolem.hit", 1.0F, 1.0F);
        return true;
    }
}
