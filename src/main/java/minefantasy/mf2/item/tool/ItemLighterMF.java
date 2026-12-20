package minefantasy.mf2.item.tool;

import java.util.function.BooleanSupplier;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemFlintAndSteel;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import cpw.mods.fml.common.registry.GameRegistry;
import minefantasy.mf2.MineFantasyII;
import minefantasy.mf2.api.helpers.PlayerModeHelper;
import minefantasy.mf2.api.tool.ILighter;
import minefantasy.mf2.item.list.CreativeTabMF;
import minefantasy.mf2.mechanics.ProtectionHelper;

public class ItemLighterMF extends Item implements ILighter {

    private float chance;

    public ItemLighterMF(String name, float chance, int uses) {
        setTextureName("minefantasy2:Tool/" + name);
        GameRegistry.registerItem(this, name, MineFantasyII.MODID);
        this.setUnlocalizedName(name);
        setMaxDamage(uses);
        this.chance = chance;
        this.setMaxStackSize(1);
        this.setCreativeTab(CreativeTabMF.tabGadget);
    }

    /** Clients only claim the click. Roll once and wear the tool only after a successful server ignition. */
    public static boolean lightStation(EntityPlayer user, BooleanSupplier ignite) {
        ItemStack held = user.getHeldItem();
        if (held == null || held.stackSize <= 0
                || !(held.getItem() instanceof ItemFlintAndSteel || held.getItem() instanceof ILighter))
            return false;
        if (user.worldObj.isRemote || PlayerModeHelper.isSpectator(user)) return true;
        user.playSound("fire.ignite", 1.0F, 1.0F);
        if (tryUse(held, user) == 1 && ignite.getAsBoolean()) held.damageItem(1, user);
        return true;
    }

    // 0 for N/A -1 for fail, 1 for succeed
    public static int tryUse(ItemStack held, EntityPlayer user) {
        if (held == null) return 0;

        if (held.getItem() instanceof ItemFlintAndSteel) {
            return 1;
        }
        if (held.getItem() instanceof ILighter) {
            ILighter lighter = (ILighter) held.getItem();
            return (lighter.canLight() && user.getRNG().nextFloat() < lighter.getChance()) ? 1 : -1;
        }
        return 0;
    }

    @Override
    public boolean canLight() {
        return true;
    }

    @Override
    public double getChance() {
        return chance;
    }

    public boolean onItemUse(ItemStack item, EntityPlayer user, World world, int x, int y, int z, int face, float xo,
            float yo, float zo) {
        ForgeDirection side = ForgeDirection.getOrientation(face);
        if (side == ForgeDirection.UNKNOWN || item.stackSize <= 0 || PlayerModeHelper.isSpectator(user)) return false;
        x += side.offsetX;
        y += side.offsetY;
        z += side.offsetZ;
        if (!world.blockExists(x, y, z) || !user.canPlayerEdit(x, y, z, face, item)
                || !world.isAirBlock(x, y, z)
                || !Blocks.fire.canPlaceBlockAt(world, x, y, z))
            return false;
        if (world.isRemote) return true;
        world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, "fire.ignite", 1.0F, itemRand.nextFloat() * 0.4F + 0.8F);
        if (tryUse(item, user) != 1) return true;
        // ForgeHooks owns the placement event and tool rollback during normal item use.
        boolean placed = world.captureBlockSnapshots ? world.setBlock(x, y, z, Blocks.fire)
                : ProtectionHelper.placeBlock(user, world, x, y, z, Blocks.fire, 0);
        if (!placed || world.getBlock(x, y, z) != Blocks.fire) return false;
        item.damageItem(1, user);
        return true;
    }
}
