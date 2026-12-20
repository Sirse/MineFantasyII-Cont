package minefantasy.mf2.item;

import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.world.World;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import minefantasy.mf2.api.heating.TongsHelper;
import minefantasy.mf2.api.helpers.Drops;
import minefantasy.mf2.api.helpers.SafeStacks;
import minefantasy.mf2.item.list.ComponentListMF;

public class ItemFilledMould extends ItemComponentMF {

    private static final String itemNBT = "MF_HeldItem";

    public ItemFilledMould() {
        super("ingot_mould_filled");
        this.setUnlocalizedName("ingot_mould");
    }

    public static ItemStack createMould(ItemStack fill) {
        ItemStack mould = new ItemStack(ComponentListMF.ingot_mould_filled);
        NBTTagCompound nbt = getOrCreateNBT(mould);
        NBTTagCompound save = new NBTTagCompound();
        fill.writeToNBT(save);
        nbt.setTag(itemNBT, save);
        return mould;
    }

    public static NBTTagCompound getOrCreateNBT(ItemStack item) {
        if (!item.hasTagCompound()) {
            item.setTagCompound(new NBTTagCompound());
        }
        return item.getTagCompound();
    }

    public ItemStack getHeldItem(ItemStack item) {
        if (!item.hasTagCompound()) return null;
        NBTTagCompound nbt = item.getTagCompound();
        if (nbt.hasKey(itemNBT)) {
            return ItemStack.loadItemStackFromNBT(nbt.getCompoundTag(itemNBT));
        }
        return null;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void addInformation(ItemStack item, EntityPlayer user, List list, boolean fullInfo) {
        ItemStack held = getHeldItem(item);
        if (held != null) {
            list.add(held.getDisplayName());
        }
    }

    @Override
    public ItemStack onItemRightClick(ItemStack item, World world, EntityPlayer player) {
        if (world.isRemote || item.stackSize <= 0) return item;
        ItemStack metal = getHeldItem(item);
        if (metal == null || metal.stackSize <= 0 || metal.stackSize > SafeStacks.room(null, metal, 64)) return item;
        ItemStack mould = new ItemStack(ComponentListMF.ingot_mould);
        // Keep room for both results if Forge rejects both entities. The last mould frees the hand.
        int metalSlot = item.stackSize == 1 ? player.inventory.currentItem : Drops.roomFor(player, metal, -1);
        int mouldSlot = Drops.roomFor(player, mould, metalSlot);
        if (metalSlot < 0 || mouldSlot < 0) return item;
        MovingObjectPosition at = getMovingObjectPositionFromPlayer(world, player, true);
        if (TongsHelper.beginQuench(player, item, at) == null) return item;
        --item.stackSize;
        TongsHelper.quenchEffects(player, at);
        boolean above = !world.getBlock(at.blockX, at.blockY + 1, at.blockZ).getMaterial().isSolid();
        double x = above ? at.blockX + 0.5 : player.posX;
        double y = above ? at.blockY + 1.5 : player.posY;
        double z = above ? at.blockZ + 0.5 : player.posZ;
        int delay = above ? 20 : 0;
        boolean dropped = Drops.tryStill(world, x, y, z, metal.copy(), delay);
        if (!dropped && item.stackSize > 0) Drops.restoreToSlot(player, metalSlot, metal);
        if (!Drops.tryStill(world, x, y, z, mould.copy(), delay)) Drops.restoreToSlot(player, mouldSlot, mould);
        return !dropped && item.stackSize == 0 ? metal : item;
    }

}
