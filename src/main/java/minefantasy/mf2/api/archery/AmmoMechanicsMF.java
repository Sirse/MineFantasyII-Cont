package minefantasy.mf2.api.archery;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;
import net.minecraftforge.oredict.OreDictionary;

import minefantasy.mf2.api.helpers.CustomToolHelper;
import minefantasy.mf2.api.helpers.SafeStacks;
import minefantasy.mf2.api.material.CustomMaterial;
import minefantasy.mf2.block.decor.BlockAmmoBox;
import minefantasy.mf2.block.tileentity.StationReturns;
import minefantasy.mf2.block.tileentity.decor.TileEntityAmmoBox;
import minefantasy.mf2.item.gadget.ItemCrossbow;
import minefantasy.mf2.item.list.CustomToolListMF;

public class AmmoMechanicsMF {

    public static final String arrowOnBowNBT = "loadedArrow";
    public static final String savedAmmoNBT = "MF_PresetArrow";
    private static final String VIRTUAL = "MF_virtual";
    private static final String ammoNBT = "MFammo";
    /**
     * List of fireable arrows
     */
    public static List<ItemStack> arrows = new ArrayList<ItemStack>();
    /**
     * List of handlers
     */
    public static List<IArrowHandler> handlers = new ArrayList<IArrowHandler>();

    /**
     * Adds an arrow that can be fired
     */
    public static void addArrow(ItemStack item) {
        arrows.add(item);
    }

    /**
     * Adds an arrow that can be fired not considering sub Ids
     */
    public static void addArrow(Item item) {
        addArrow(new ItemStack(item, 1, OreDictionary.WILDCARD_VALUE));
    }

    /**
     * Adds a handler
     */
    public static void addHandler(IArrowHandler handler) {
        handlers.add(handler);
    }

    /** Shared by the reload window and ammunition boxes. */
    public static boolean canLoad(ItemStack weapon, ItemStack ammo) {
        if (weapon == null || weapon.stackSize != 1
                || !(weapon.getItem() instanceof IFirearm)
                || ammo == null
                || ammo.stackSize <= 0
                || !(ammo.getItem() instanceof IAmmo))
            return false;
        String type = ((IAmmo) ammo.getItem()).getAmmoType(ammo);
        return type != null && ((IFirearm) weapon.getItem()).canAcceptAmmo(weapon, type);
    }

    public static void putAmmoOnFirearm(ItemStack weapon, ItemStack ammo) {
        putAmmoOnFirearm(weapon, ammo, false);
    }

    /** Origin belongs to the magazine, never to the projectile or the item returned to the player. */
    public static void putAmmoOnFirearm(ItemStack weapon, ItemStack ammo, boolean virtual) {
        if (weapon.getItem() instanceof ItemCrossbow) getNBT(weapon).removeTag(ammoNBT);
        NBTTagCompound save = new NBTTagCompound();
        if (ammo == null) {
            getNBT(weapon).removeTag(arrowOnBowNBT);
            return;
        }
        ammo.writeToNBT(save);
        save.setBoolean(VIRTUAL, virtual);
        getNBT(weapon).setTag(arrowOnBowNBT, save);
    }

    public static boolean isVirtualLoad(ItemStack weapon) {
        if (!weapon.hasTagCompound()) return false;
        NBTTagCompound load = weapon.getTagCompound().getCompoundTag(arrowOnBowNBT);
        if (load.hasKey(VIRTUAL)) return load.getBoolean(VIRTUAL);
        // Old Infinity magazines stored the generated Magic bolt without an origin flag.
        ItemStack old = getArrowOnBow(weapon);
        return old != null && old.getItem() == CustomToolListMF.standard_bolt
                && SafeStacks.sameKind(old, CustomToolListMF.standard_bolt.construct("Magic"));
    }

    /**
     * Gets the arrow loaded on the bow used for rendering and firing
     */
    public static ItemStack getArrowOnBow(ItemStack bow) {
        if (bow != null && bow.hasTagCompound()) {
            if (bow.getTagCompound().hasKey(arrowOnBowNBT)) {
                return ItemStack.loadItemStackFromNBT(bow.getTagCompound().getCompoundTag(arrowOnBowNBT));
            }
        }
        return null;
    }

    /**
     * Gets a loaded arrow from a bow
     */
    public static ItemStack reloadBow(ItemStack bow) {
        ItemStack arrow = getAmmo(bow);
        if (arrow != null) arrow.stackSize = 1;
        return arrow;
    }

    /**
     * Removes 1 from the ammo
     */
    public static void consumeAmmo(EntityPlayer user, ItemStack bow) {
        ItemStack ammo = getAmmo(bow);
        if (user.capabilities.isCreativeMode) {
            return;
        }
        if (ammo != null) {
            --ammo.stackSize;
            if (ammo.stackSize > 0) {
                setAmmo(bow, ammo);
            } else {
                getNBT(bow).removeTag(savedAmmoNBT);
            }
        }
    }

    /**
     * Gets what ammo is loaded
     */
    public static ItemStack getAmmo(ItemStack bow) {
        if (!bow.hasTagCompound()) {
            return null;
        }
        if (bow.getTagCompound().hasKey(savedAmmoNBT)) {
            return SafeStacks
                    .withinAStack(ItemStack.loadItemStackFromNBT(bow.getTagCompound().getCompoundTag(savedAmmoNBT)));
        }
        return null;
    }

    /**
     * Sets the ammo for the bow
     */
    public static void setAmmo(ItemStack bow, ItemStack ammo) {
        NBTTagCompound nbt = getNBT(bow);

        if (ammo != null) {
            NBTTagCompound save = new NBTTagCompound();
            ammo.writeToNBT(save);
            nbt.setTag(savedAmmoNBT, save);
        } else {
            nbt.removeTag(savedAmmoNBT);
        }
    }

    public static NBTTagCompound getNBT(ItemStack item) {
        if (!item.hasTagCompound()) {
            item.setTagCompound(new NBTTagCompound());
        }
        return item.getTagCompound();
    }

    public static void removeAmmo(ItemStack bow) {
        getNBT(bow).removeTag(savedAmmoNBT);
    }

    public static boolean isDepleted(ItemStack firearm) {
        return getGunAmmoCount(firearm) == 0 && getAmmo(firearm) == null
                && EnchantmentHelper.getEnchantmentLevel(Enchantment.infinity.effectId, firearm) == 0;
    }

    public static boolean isFirearmLoaded(ItemStack firearm) {
        return getGunAmmoCount(firearm) > 0;
    }

    public static void modifyAmmo(ItemStack item, int value) {
        long count = (long) getGunAmmoCount(item) + value;
        setGunAmmoCount(item, (int) Math.max(0, Math.min(Integer.MAX_VALUE, count)));
    }

    public static void setGunAmmoCount(ItemStack item, int ammo) {
        if (item.getItem() instanceof ItemCrossbow) {
            ItemStack loaded = getArrowOnBow(item);
            if (loaded == null) return;
            // Increasing a physical magazine requires a reload with an actual source of bolts.
            if (ammo >= loaded.stackSize) return;
            loaded.stackSize = ammo;
            putAmmoOnFirearm(item, loaded.stackSize > 0 ? loaded : null, isVirtualLoad(item));
            return;
        }
        getNBT(item).setInteger(ammoNBT, ammo);
    }

    public static int getGunAmmoCount(ItemStack item) {
        ItemStack loaded = getArrowOnBow(item);
        if (loaded == null || loaded.stackSize <= 0) return 0;
        // A crossbow stores every bolt. Only other firearm implementations may use a separate counter.
        NBTTagCompound nbt = item.getTagCompound();
        if (!(item.getItem() instanceof ItemCrossbow) && nbt.hasKey(ammoNBT))
            return Math.max(0, nbt.getInteger(ammoNBT));
        return loaded.stackSize;
    }

    public static void dropAmmoCrate(World world, ItemStack crate, double x, double y, double z) {
        if (world.isRemote || crate == null) return;
        ItemStack drop = BlockAmmoBox.getHeld(crate, true);
        int stock = BlockAmmoBox.getStock(crate, true);
        if (drop == null || stock <= 0 || drop.getMaxStackSize() <= 0) return;
        CustomMaterial material = CustomMaterial.getMaterialFor(crate, CustomToolHelper.slot_main);
        if (material == null) material = CustomMaterial.getMaterial("RefinedWood");
        int capacity = TileEntityAmmoBox.getCapacity(material == null ? 0 : material.tier);
        drop.stackSize = (int) Math.min(stock, (long) capacity * drop.getMaxStackSize());
        StationReturns.drop(world, x, y, z, drop, 10);
    }

    /** Detach both stacks before the first spawn can call back into the weapon. */
    public static void dropAmmo(World world, ItemStack firearm, double x, double y, double z) {
        if (world.isRemote || firearm == null || !firearm.hasTagCompound()) return;
        ItemStack ammo = getAmmo(firearm);
        ItemStack loaded = isVirtualLoad(firearm) ? null : SafeStacks.withinAStack(getArrowOnBow(firearm));
        setAmmo(firearm, null);
        putAmmoOnFirearm(firearm, null);
        firearm.getTagCompound().removeTag(ammoNBT);
        StationReturns.drop(world, x, y, z, ammo, 10);
        StationReturns.drop(world, x, y, z, loaded, 10);
    }

    public static void dropContents(World world, ItemStack firearm, EntityLivingBase user) {
        dropAmmo(world, firearm, user.posX, user.posY + user.getEyeHeight(), user.posZ);
        dropAmmoCrate(world, firearm, user.posX, user.posY + user.getEyeHeight(), user.posZ);
    }

    public static void damageContainer(ItemStack item, EntityPlayer user) {
        damageContainer(item, user, 1);
    }

    /**
     * Damages a firearm, dropping inventory if broken. The broken firearm is cleared from its own slot: fired from the
     * offhand (Backhand), it is not the held item, which must not be lost instead.
     */
    public static void damageContainer(ItemStack item, EntityPlayer user, int dam) {
        if (user.worldObj.isRemote || item.stackSize <= 0 || dam <= 0) return;
        item.damageItem(dam, user);
        if (!user.capabilities.isCreativeMode && item.stackSize == 0) {
            ItemStack[] slots = user.inventory.mainInventory;
            for (int i = 0; i < slots.length; i++) {
                if (slots[i] == item) {
                    slots[i] = null;
                }
            }
            user.inventory.markDirty();
            dropContents(user.worldObj, item, user);
        }
    }
}
