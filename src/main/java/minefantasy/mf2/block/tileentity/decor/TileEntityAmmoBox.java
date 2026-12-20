package minefantasy.mf2.block.tileentity.decor;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemFood;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import minefantasy.mf2.api.archery.AmmoMechanicsMF;
import minefantasy.mf2.api.archery.IAmmo;
import minefantasy.mf2.api.archery.IFirearm;
import minefantasy.mf2.api.crafting.IBasicMetre;
import minefantasy.mf2.api.helpers.PlayerModeHelper;
import minefantasy.mf2.api.helpers.SafeStacks;
import minefantasy.mf2.api.material.CustomMaterial;
import minefantasy.mf2.api.tool.IStorageBlock;
import minefantasy.mf2.block.decor.BlockAmmoBox;
import minefantasy.mf2.item.ItemBandage;
import minefantasy.mf2.item.gadget.ItemSyringe;

public class TileEntityAmmoBox extends TileEntityWoodDecor implements IBasicMetre {

    public int angle, stock;
    public ItemStack ammo;
    private byte storageSize = -1;
    private int ticksExisted;

    public TileEntityAmmoBox() {
        super("ammo_box_basic", CustomMaterial.getMaterial("RefinedWood"));
    }

    public TileEntityAmmoBox(String tex, CustomMaterial material, byte size) {
        super(tex, material);
        this.storageSize = size;
    }

    public boolean interact(EntityPlayer user) {
        if (worldObj.isRemote || PlayerModeHelper.isSpectator(user)) return false;
        setContentsValidated(ammo, stock);
        ItemStack held = user.getHeldItem();
        if (held == null) {
            if (ammo == null) return false;
            ItemStack taken = ammo.copy();
            taken.stackSize = Math.min(stock, taken.getMaxStackSize());
            setContentsValidated(ammo, stock - taken.stackSize);
            user.setCurrentItemOrArmor(0, taken);
        } else if (held.stackSize <= 0 || held.getItem() == null) {
            return false;
        } else if (getStorageType() == 1 && ammo != null && held.getItem() instanceof IFirearm) {
            if (!loadGun(held)) return false;
        } else {
            if (!canAcceptItem(held)) return false;
            if (ammo != null && !SafeStacks.sameKind(held, ammo)) return true;
            int amount = Math.min(held.stackSize, getMaxAmmo(held) - stock);
            if (amount <= 0) return true;
            ItemStack stored = ammo == null ? held.copy() : ammo;
            if (!user.capabilities.isCreativeMode) {
                held.stackSize -= amount;
                if (held.stackSize == 0) user.setCurrentItemOrArmor(0, null);
            }
            setContentsValidated(stored, stock + amount);
        }
        open();
        sendState(false);
        return true;
    }

    public boolean canAcceptItem(ItemStack held) {
        if (held == null || held.getItem() instanceof IStorageBlock) {
            return false;
        }
        byte type = this.getStorageType();
        return type == 0 ? isFood(held) : type == 1 ? held.getItem() instanceof IAmmo : type == 2;
    }

    private boolean isFood(ItemStack held) {
        return held.getItem() instanceof ItemFood || held.getItem() instanceof ItemBandage
                || held.getItem() instanceof ItemSyringe;
    }

    private boolean loadGun(ItemStack held) {
        IFirearm gun = (IFirearm) held.getItem();
        if (!gun.canAcceptAmmo(held, getAmmoClass())) return false;
        ItemStack loaded = AmmoMechanicsMF.getAmmo(held);
        int amount = Math.min(stock, SafeStacks.room(loaded, ammo, ammo.getMaxStackSize()));
        if (amount <= 0) return false;
        ItemStack result = ammo.copy();
        result.stackSize = (loaded == null ? 0 : loaded.stackSize) + amount;
        setContentsValidated(ammo, stock - amount);
        AmmoMechanicsMF.setAmmo(held, result);
        return true;
    }

    private void open() {
        angle = 16;
        this.worldObj.playSoundEffect(
                this.xCoord + 0.5D,
                this.yCoord + 0.25D,
                this.zCoord + 0.5D,
                "random.chestclosed",
                0.5F,
                this.worldObj.rand.nextFloat() * 0.1F + 1.4F);
    }

    @Override
    public void updateEntity() {
        ++ticksExisted;
        if (ticksExisted == 20 || ticksExisted % 100 == 0) {
            syncData();
        }
        if (angle > 0) --angle;
    }

    @Override
    public void writeToNBT(NBTTagCompound nbt) {
        super.writeToNBT(nbt);
        nbt.setInteger("stock", stock);
        if (ammo != null) {
            NBTTagCompound itemsave = new NBTTagCompound();
            ammo.writeToNBT(itemsave);
            nbt.setTag("storage", itemsave);
        }
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        super.readFromNBT(nbt);
        stock = nbt.getInteger("stock");
        if (stock > 0 && nbt.hasKey("storage")) {
            NBTTagCompound itemsave = nbt.getCompoundTag("storage");
            ammo = ItemStack.loadItemStackFromNBT(itemsave);
        } else {
            ammo = null;
        }
        if (ammo == null) stock = 0;
    }

    public void syncData() {
        if (worldObj.isRemote) return;
        // Validate current contents before sync
        setContentsValidated(ammo, stock);
        sendState(false);
    }

    /**
     * Validates and applies ammo/stock ensuring type acceptance and capacity bounds. Returns true if state changed.
     */
    public boolean setContentsValidated(ItemStack newAmmo, int newStock) {
        int count = newAmmo != null && newAmmo.getItem() != null && canAcceptItem(newAmmo)
                ? Math.min(newStock, getMaxAmmo(newAmmo))
                : 0;
        if (count <= 0) {
            newAmmo = null;
            count = 0;
        } else if (newAmmo.stackSize <= 0 || newAmmo.stackSize > newAmmo.getMaxStackSize()) {
            newAmmo = newAmmo.copy();
            newAmmo.stackSize = Math.max(1, Math.min(newAmmo.stackSize, newAmmo.getMaxStackSize()));
        }
        boolean changed = stock != count || !ItemStack.areItemStacksEqual(ammo, newAmmo);
        ammo = newAmmo;
        stock = count;
        if (changed && worldObj != null && !worldObj.isRemote) markDirty();
        return changed;
    }

    public int getMaxAmmo(ItemStack ammo) {
        return ammo.getMaxStackSize() * getCapacity(getMaterial().tier);
    }

    @Override
    public int getMetreScale(int size) {
        if (ammo != null) {
            return (int) Math.min(size, (float) size / (float) getMaxAmmo(ammo) * stock);
        }
        return 0;
    }

    @Override
    public boolean shouldShowMetre() {
        return ammo != null;
    }

    @Override
    public String getLocalisedName() {
        if (ammo != null) {
            return ammo.getDisplayName() + " x" + stock;
        }
        return "";
    }

    private String getAmmoClass() {
        if (ammo != null && ammo.getItem() instanceof IAmmo) {
            return ((IAmmo) ammo.getItem()).getAmmoType(ammo);
        }
        return "null";
    }

    public byte getStorageType() {
        if (worldObj != null) {
            Block block = worldObj.getBlock(xCoord, yCoord, zCoord);
            if (block instanceof BlockAmmoBox) {
                return ((BlockAmmoBox) block).storageType;
            }
        }
        return storageSize;
    }

    @Override
    protected NBTTagCompound describe() {
        NBTTagCompound state = super.describe();
        state.setInteger("Stock", stock);
        if (ammo != null) {
            state.setTag("Ammo", ammo.writeToNBT(new NBTTagCompound()));
        }
        state.setInteger("Angle", angle);
        return state;
    }

    @Override
    public void show(NBTTagCompound state) {
        super.show(state);
        ItemStack shown = state.hasKey("Ammo") ? ItemStack.loadItemStackFromNBT(state.getCompoundTag("Ammo")) : null;
        boolean changed = setContentsValidated(shown, state.getInteger("Stock"));
        angle = ((state.getInteger("Angle") % 360) + 360) % 360;
        if (changed && worldObj != null) {
            worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
        }
    }
}
