package minefantasy.mf2.item.gadget;

import java.util.List;

import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.EnumAction;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.IIcon;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import cpw.mods.fml.common.registry.GameRegistry;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import minefantasy.mf2.MineFantasyII;
import minefantasy.mf2.api.archery.AmmoMechanicsMF;
import minefantasy.mf2.api.archery.IDisplayMFAmmo;
import minefantasy.mf2.api.archery.IFirearm;
import minefantasy.mf2.api.crafting.ISpecialSalvage;
import minefantasy.mf2.api.crafting.engineer.ICrossbowPart;
import minefantasy.mf2.api.helpers.PowerArmour;
import minefantasy.mf2.api.helpers.SafeStacks;
import minefantasy.mf2.api.weapon.IDamageModifier;
import minefantasy.mf2.api.weapon.IDamageType;
import minefantasy.mf2.api.weapon.IRackItem;
import minefantasy.mf2.block.tileentity.decor.TileEntityRack;
import minefantasy.mf2.item.archery.ArrowShot;
import minefantasy.mf2.item.archery.ItemArrowMF;
import minefantasy.mf2.item.list.ComponentListMF;
import minefantasy.mf2.item.list.CreativeTabMF;
import minefantasy.mf2.item.list.CustomToolListMF;
import minefantasy.mf2.mechanics.CombatMechanics;

public class ItemCrossbow extends Item
        implements IFirearm, IDisplayMFAmmo, IDamageModifier, IRackItem, IDamageType, IScope, ISpecialSalvage {

    private static final String partNBT = "MineFantasy_GunPiece_";
    public static String useTypeNBT = "MF_ActionInUse";
    private String[] fullParts = new String[] { "mod", "muzzle", "mechanism", "stock" };
    private IIcon[] strings;

    public ItemCrossbow() {
        String name = "MF_CrossbowCustom";
        this.setCreativeTab(CreativeTabMF.tabGadget);
        GameRegistry.registerItem(this, name, MineFantasyII.MODID);
        this.setUnlocalizedName(name);
        this.setFull3D();
        this.setTextureName("minefantasy2:gun/stock/cross_stock_wood");
        this.setMaxDamage(150);
        this.setMaxStackSize(1);
    }

    public static void setUseAction(ItemStack item, String action) {
        // Every write here resyncs the held slot, so do not spend one restating what the crossbow already says.
        if (getUseAction(item).equals(action)) {
            return;
        }
        AmmoMechanicsMF.getNBT(item).setString(useTypeNBT, action);
    }

    public static String getUseAction(ItemStack item) {
        String action = AmmoMechanicsMF.getNBT(item).getString(useTypeNBT);

        return action != null ? action : "null";
    }

    public static void setPart(String part, ItemStack item, int id) {
        NBTTagCompound nbt = getNBT(item);
        nbt.setInteger(partNBT + part, id);
    }

    public static int getPart(String part, ItemStack item) {
        NBTTagCompound nbt = getNBT(item);
        if (nbt.hasKey(partNBT + part)) {
            return nbt.getInteger(partNBT + part);
        }
        return -1;
    }

    public static NBTTagCompound getNBT(ItemStack item) {
        if (!item.hasTagCompound()) item.setTagCompound(new NBTTagCompound());
        return item.getTagCompound();
    }

    @Override
    public EnumAction getItemUseAction(ItemStack item) {
        String action = getUseAction(item);
        if (action.equalsIgnoreCase("reload")) {
            return EnumAction.block;
        }
        if (action.equalsIgnoreCase("fire")) {
            return EnumAction.bow;
        }
        return EnumAction.none;
    }

    @Override
    public ItemStack onItemRightClick(ItemStack item, World world, EntityPlayer user) {
        if (user.isSneaking() || ArrowShot.shouldReload(user, item))// OPEN INV
        {
            user.openGui(MineFantasyII.instance, 1, user.worldObj, 1, 0, 0);
            return item;
        }
        ItemStack loaded = AmmoMechanicsMF.getArrowOnBow(item);
        boolean full = loaded != null && loaded.stackSize >= getAmmoCapacity(item);
        if (loaded == null || user.isSwingInProgress)// RELOAD
        {
            // onEaten swings the arm, so isSwingInProgress is still set on the tick after a reload finishes and a
            // held button comes straight back here. Reloading again loads nothing at capacity yet holds the block
            // animation for the whole reload time, so idle instead: the hold shows no animation and fires nothing
            // when released, which keeps reloading without shooting possible while costing a fresh click to aim.
            startUse(user, item, full ? "idle" : "reload");
            return item;
        }
        startUse(user, item, "fire");
        return item;
    }

    @Override
    public ItemStack onEaten(ItemStack item, World world, EntityPlayer user) {
        if (world.isRemote || !ArrowShot.held(user, item) || !"reload".equalsIgnoreCase(getUseAction(item)))
            return item;
        stopUse(item);
        ItemStack loaded = AmmoMechanicsMF.getArrowOnBow(item);
        ItemStack stock = AmmoMechanicsMF.getAmmo(item);
        boolean virtual = user.capabilities.isCreativeMode || stock == null;
        if (stock == null) {
            if (!ArrowShot.infinite(user, item)) return item;
            stock = CustomToolListMF.standard_bolt.construct("Magic");
        }
        if (!isBolt(stock)) return item;
        int capacity = Math.min(stock.getMaxStackSize(), getAmmoCapacity(item));
        if (capacity <= 0) return item;
        if (loaded != null && (!SafeStacks.sameKind(loaded, stock) || loaded.stackSize <= 0
                || loaded.stackSize >= capacity
                || virtual != AmmoMechanicsMF.isVirtualLoad(item)))
            return item;
        ItemStack next = stock.copy();
        next.stackSize = loaded == null ? 1 : loaded.stackSize + 1;
        if (!virtual) AmmoMechanicsMF.consumeAmmo(user, item);
        AmmoMechanicsMF.putAmmoOnFirearm(item, next, virtual);
        user.swingItem();
        user.playSound("random.click", 1F, 1F);
        return item;
    }

    private static boolean isBolt(ItemStack stack) {
        return stack != null && stack.getItem() instanceof ItemArrowMF
                && "bolt".equalsIgnoreCase(((ItemArrowMF) stack.getItem()).getAmmoType(stack));
    }

    @Override
    public void onUsingTick(ItemStack item, EntityPlayer player, int time) {
        ItemStack loaded = AmmoMechanicsMF.getArrowOnBow(item);
        int max = getMaxItemUseDuration(item);

        if (time == (max - 5) && getUseAction(item).equalsIgnoreCase("reload")
                && (loaded == null || loaded.stackSize < getAmmoCapacity(item))) {
            player.playSound("minefantasy2:weapon.crossbowload", 1.0F, 1 / (getFullValue(item, "speed") / 4F));
        }
    }

    @Override
    public void onPlayerStoppedUsing(ItemStack item, World world, EntityPlayer user, int time) {
        boolean firing = "fire".equalsIgnoreCase(getUseAction(item));
        stopUse(item);
        if (!firing) return;
        ItemStack loaded = AmmoMechanicsMF.getArrowOnBow(item);
        if (!isBolt(loaded) || loaded.stackSize <= 0 || loaded.stackSize > getAmmoCapacity(item)) return;
        if (world.isRemote) {
            recoilUser(user, getFullValue(item, "recoil"));
            return;
        }
        boolean virtual = AmmoMechanicsMF.isVirtualLoad(item);
        if (ArrowShot.magazine(
                user,
                item,
                bolt -> onFireArrow(world, bolt, item, user, getFullValue(item, "power"), virtual)))
            world.playSoundAtEntity(user, "minefantasy2:weapon.crossbow_fire", 1F, 1F);
    }

    public void startUse(EntityPlayer user, ItemStack item, String action) {
        setUseAction(item, action);
        if (user != null) user.setItemInUse(item, getMaxItemUseDuration(item));
    }

    public void stopUse(ItemStack item) {
        startUse(null, item, "null");
    }

    private void recoilUser(EntityPlayer user, float value) {
        if (!user.worldObj.isRemote) {
            return;
        }
        if (PowerArmour.isPowered(user)) {
            return;
        }
        float str = CombatMechanics.getStrengthEnhancement(user) + 1;
        value /= str;

        float angle = value;
        user.rotationPitch -= itemRand.nextFloat() * angle;
        user.rotationYawHead += itemRand.nextFloat() * angle - 0.5F;
    }

    @Override
    public int getMaxItemUseDuration(ItemStack item) {
        String action = getUseAction(item);
        if (action.equalsIgnoreCase("reload")) {
            return (int) (getFullValue(item, "speed") * 20F);
        }
        return 72000;
    }

    @Override
    public void addInformation(ItemStack item, EntityPlayer user, List list, boolean fullInfo) {
        super.addInformation(item, user, list, fullInfo);

        list.add(StatCollector.translateToLocalFormatted("attribute.crossbow.power.name", getFullValue(item, "power")));
        list.add(StatCollector.translateToLocalFormatted("attribute.crossbow.speed.name", getFullValue(item, "speed")));
        list.add(
                StatCollector
                        .translateToLocalFormatted("attribute.crossbow.recoil.name", getFullValue(item, "recoil")));
        list.add(
                StatCollector
                        .translateToLocalFormatted("attribute.crossbow.spread.name", getFullValue(item, "spread")));
        list.add(StatCollector.translateToLocalFormatted("attribute.crossbow.capacity.name", getAmmoCapacity(item)));
        list.add(StatCollector.translateToLocalFormatted("attribute.crossbow.bash.name", getMeleeDmg(item)));
    }

    public String getItemStackDisplayName(ItemStack item) {
        String base = getNameModifier(item, "stock");
        String arms = getNameModifier(item, "mechanism");
        String mod = getNameModifier(item, "mod");

        String fullName = "Crossbow";

        if (base != null) fullName = base;
        if (arms != null) fullName = arms + " " + fullName;
        if (mod != null) fullName = mod + " " + fullName;

        return fullName;
    }

    /**
     * Constructs a crossbow with a list of parts
     */
    public ItemStack constructCrossbow(ICrossbowPart... crossbowParts) {
        ItemStack crossbow = new ItemStack(this);

        for (ICrossbowPart part : crossbowParts) {
            if (part != null) {
                setPart(crossbow, part);
            }
        }
        return crossbow;
    }

    /**
     * Adds a part to a crossbow
     */
    public ItemStack setPart(ItemStack item, ICrossbowPart part) {
        setPart(part.getComponentType(), item, part.getID());
        return item;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(ItemStack item, int layer) {
        IIcon stock = getPartIcon(item, "stock");
        if (stock != null && layer == 0) {
            return stock;
        }
        IIcon muzzle = getPartIcon(item, "muzzle");
        if (muzzle != null && layer == 1) {
            return muzzle;
        }
        IIcon mod = getPartIcon(item, "mod");
        if (mod != null && layer == 2) {
            return mod;
        }
        IIcon head = getPartIcon(item, "mechanism");
        return head != null ? head : getIconIndex(item);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public boolean requiresMultipleRenderPasses() {
        return true;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public int getRenderPasses(int metadata) {
        return 4;
    }

    @Override
    public void getSubItems(Item item, CreativeTabs tab, List list) {
        list.add(
                constructCrossbow(
                        (ICrossbowPart) ComponentListMF.crossbow_handle_wood,
                        (ICrossbowPart) ComponentListMF.cross_arms_basic));
        list.add(
                constructCrossbow(
                        (ICrossbowPart) ComponentListMF.crossbow_stock_wood,
                        (ICrossbowPart) ComponentListMF.cross_arms_light));

        list.add(
                constructCrossbow(
                        (ICrossbowPart) ComponentListMF.crossbow_stock_wood,
                        (ICrossbowPart) ComponentListMF.cross_arms_basic,
                        (ICrossbowPart) ComponentListMF.cross_ammo));
        list.add(
                constructCrossbow(
                        (ICrossbowPart) ComponentListMF.crossbow_stock_wood,
                        (ICrossbowPart) ComponentListMF.cross_arms_heavy,
                        (ICrossbowPart) ComponentListMF.cross_bayonet));
        list.add(
                constructCrossbow(
                        (ICrossbowPart) ComponentListMF.crossbow_stock_iron,
                        (ICrossbowPart) ComponentListMF.cross_arms_advanced,
                        (ICrossbowPart) ComponentListMF.cross_scope));
    }

    @SideOnly(Side.CLIENT)
    public IIcon getPartIcon(ItemStack item, String partname) {
        if (partname.equalsIgnoreCase("string")) {
            return strings[AmmoMechanicsMF.getArrowOnBow(item) != null ? 1 : 0];
        }
        ICrossbowPart part = ItemCrossbowPart.getPart(partname, getPart(partname, item));
        if (part != null) {
            return part.getIcon();
        }
        return null;
    }

    public String getNameModifier(ItemStack item, String partname) {
        ICrossbowPart part = ItemCrossbowPart.getPart(partname, getPart(partname, item));
        if (part != null) {
            String name = part.getUnlocalisedName();
            if (name != null) {
                return StatCollector.translateToLocal(name);
            }
        }
        return null;
    }

    /**
     * Get the modifier for a part (such as power, speed, recoil, capacity and spread)
     */
    public float getModifierForPart(ItemStack item, String partName, String variable) {
        ICrossbowPart part = ItemCrossbowPart.getPart(partName, getPart(partName, item));
        if (part != null) {
            return part.getModifier(variable);
        }
        return 0F;
    }

    /**
     * Checks all "fullParts" for value modifiers
     */
    public float getFullValue(ItemStack item, String variable) {
        float min = variable.equalsIgnoreCase("speed") ? 0.5F : 0F;
        float value = 0F;

        for (String part : fullParts) {
            value += getModifierForPart(item, part, variable);
        }

        return Math.max(min, value);
    }

    @Override
    public int getAmmoCapacity(ItemStack item) {
        return 1 + (int) getModifierForPart(item, "mod", "capacity");// only mod affects capacity
    }

    public float getMeleeDmg(ItemStack item) {
        return 1 + getModifierForPart(item, "muzzle", "bash");// only muzzle affects capacity
    }

    @Override
    public boolean canAcceptAmmo(ItemStack weapon, String ammo) {
        return ammo.equalsIgnoreCase("bolt");
    }

    @Override
    public float[] getDamageRatio(Object... implement) {
        if (implement.length > 0 && implement[0] instanceof ItemStack) {
            if (this.getMeleeDmg((ItemStack) implement[0]) > 1.0F)// Bayonet is used
            {
                return new float[] { 0F, 0F, 1F };
            }
        }

        return new float[] { 0F, 1F, 0F };
    }

    @Override
    public float getPenetrationLevel(Object implement) {
        return 0;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerIcons(IIconRegister reg) {
        super.registerIcons(reg);
        strings = new IIcon[2];
        strings[0] = reg.registerIcon("minefantasy2:gun/mechanism/cross_string_unload");
        strings[1] = reg.registerIcon("minefantasy2:gun/mechanism/cross_string_load");
    }

    @Override
    public float modifyDamage(ItemStack item, EntityLivingBase wielder, Entity hit, float initialDam,
            boolean properHit) {
        return initialDam + this.getMeleeDmg(item) - 1;
    }

    public boolean onFireArrow(World world, ItemStack arrow, ItemStack bow, EntityPlayer user, float charge,
            boolean infinite) {
        return isBolt(arrow) && ArrowShot.spawn(world, user, bow, arrow, getFullValue(bow, "spread"), charge, infinite);
    }

    @Override
    public float getZoom(ItemStack item) {
        return getUseAction(item).equalsIgnoreCase("fire") ? getModifierForPart(item, "mod", "zoom") : 0F;// only mod
        // affects
        // zoom;
    }

    @Override
    public Object[] getSalvage(ItemStack item) {
        return new Object[] { getItem(item, "stock"), getItem(item, "mechanism"), getItem(item, "muzzle"),
                getItem(item, "mod") };
    }

    private Object getItem(ItemStack item, String type) {
        return ItemCrossbowPart.getPart(type, this.getPart(type, item));
    }

    @Override
    public int getMaxDamage(ItemStack item) {
        return super.getMaxDamage(item) + (int) getFullValue(item, "durability");
    }

    @Override
    public float getScale(ItemStack itemstack) {
        return 1.0F;
    }

    @Override
    public float getOffsetX(ItemStack itemstack) {
        return 0F;
    }

    @Override
    public float getOffsetY(ItemStack itemstack) {
        return (isHandCrossbow(itemstack) ? 0F : 0.5F) + 1 / 8F;
    }

    @Override
    public float getOffsetZ(ItemStack itemstack) {
        return 0.25F;
    }

    @Override
    public float getRotationOffset(ItemStack itemstack) {
        return 0;
    }

    @Override
    public boolean canHang(TileEntityRack rack, ItemStack item, int slot) {
        if (slot == 0 || slot == 3) return false;

        return isHandCrossbow(item) || rack.hasRackBelow(slot);
    }

    @Override
    public boolean isSpecialRender(ItemStack item) {
        return true;
    }

    public boolean isHandCrossbow(ItemStack item) {
        ICrossbowPart part = ItemCrossbowPart.getPart("stock", getPart("stock", item));
        if (part != null) {
            return part.makesSmallWeapon();
        }
        return true;
    }
}
