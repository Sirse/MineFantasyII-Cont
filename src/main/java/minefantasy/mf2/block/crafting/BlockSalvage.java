package minefantasy.mf2.block.crafting;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.IIcon;
import net.minecraft.world.World;

import cpw.mods.fml.common.registry.GameRegistry;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import minefantasy.mf2.api.archery.AmmoMechanicsMF;
import minefantasy.mf2.api.crafting.Salvage;
import minefantasy.mf2.api.helpers.PlayerModeHelper;
import minefantasy.mf2.api.helpers.ToolHelper;
import minefantasy.mf2.api.knowledge.ResearchLogic;
import minefantasy.mf2.api.rpg.RPGElements;
import minefantasy.mf2.api.rpg.SkillList;
import minefantasy.mf2.block.tileentity.StationReturns;
import minefantasy.mf2.item.list.CreativeTabMF;

public class BlockSalvage extends Block {

    protected float dropLevel;
    protected IIcon top, side, bottom;
    private String type;
    private static final int BATCH_LIMIT = 4;

    public BlockSalvage(String name, float dropLevel) {
        super(Material.wood);

        this.dropLevel = dropLevel;
        this.type = name;

        this.setBlockTextureName("minefantasy2:processor/" + "salvage_" + name + "+top");
        name = "salvage_" + name;
        GameRegistry.registerBlock(this, ItemBlockSalvage.class, name);
        setBlockName(name);
        this.setStepSound(Block.soundTypeAnvil);
        this.setHardness(2F);
        this.setResistance(1F);
        this.setCreativeTab(CreativeTabMF.tabGadget);
    }

    public static float getPlayerDropLevel(EntityPlayer user) {
        float rate = 1.0F;

        if (RPGElements.isSystemActive) {
            int lvl = RPGElements.getLevel(user, SkillList.artisanry);
            if (lvl > 10) {
                rate += ((lvl - 10) * 0.01F);
            }
        }
        if (ResearchLogic.hasInfoUnlocked(user, "scrapper")) {
            rate += 0.5F;
        }

        return rate;
    }

    @SideOnly(Side.CLIENT)
    @Override
    public IIcon getIcon(int side, int meta) {
        return side == 1 ? this.top : (side == 0 ? this.bottom : this.side);
    }

    @SideOnly(Side.CLIENT)
    @Override
    public void registerBlockIcons(IIconRegister reg) {
        this.side = reg.registerIcon("minefantasy2:processor/salvage_" + type + "_side");
        this.top = reg.registerIcon("minefantasy2:processor/salvage_" + type + "_top");
        this.bottom = reg.registerIcon("minefantasy2:processor/salvage_" + type + "_base");
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer user, int side, float xOffset,
            float yOffset, float zOffset) {
        if (world.isRemote || PlayerModeHelper.isSpectator(user)) {
            return true;
        }
        AxisAlignedBB box = AxisAlignedBB.getBoundingBox(x + 0.1D, y + 1D, z + 0.1D, x + 0.9D, y + 1.5D, z + 0.9D);
        EntityItem source = getDrop(world, box);
        if (source == null || user.isSwingInProgress) return false;
        ItemStack before = source.getEntityItem().copy();
        for (int i = 0; i < BATCH_LIMIT && matches(source, box, before); i++) {
            List<ItemStack> parts = salvageItem(world, user, before, x, y, z);
            if (parts == null || !matches(source, box, before) || world.getBlock(x, y, z) != this) break;
            if (before.stackSize == 1) {
                source.setDead();
                AmmoMechanicsMF.dropAmmo(world, before, x + 0.5D, y + 1.25D, z + 0.5D);
                AmmoMechanicsMF.dropAmmoCrate(world, before, x + 0.5D, y + 1.25D, z + 0.5D);
            } else {
                --before.stackSize;
                source.setEntityItemStack(before.copy());
            }
            for (ItemStack part : parts) {
                StationReturns.drop(world, x + 0.5D, y + 1.25D, z + 0.5D, part, 10);
            }
            world.playSoundEffect(x + 0.5, y + 0.5, z + 0.5, "random.break", 1F, 1F);
            world.playSoundEffect(x + 0.5, y + 0.5, z + 0.5, "mob.zombie.woodbreak", 0.5F, 1.5F);
            world.playSoundEffect(x + 0.5, y + 0.5, z + 0.5, "dig.glass", 1.0F, 0.5F);
        }
        return true;
    }

    private List<ItemStack> salvageItem(World world, EntityPlayer user, ItemStack junk, int x, int y, int z) {
        float modifier = 0.5F;
        ItemStack held = user.getHeldItem();
        String type = ToolHelper.getCrafterTool(held);
        float efficiency = ToolHelper.getCrafterEfficiency(held);
        if (type.equalsIgnoreCase("saw")) {
            modifier += (efficiency * 0.1F);
            world.playSoundEffect(x + 0.5, y + 0.5, z + 0.5, "minefantasy2:block.sawcarpenter", 2F, 1F);
        }
        if (type.equalsIgnoreCase("hammer") || type.equalsIgnoreCase("hvyhammer")) {
            modifier += (efficiency * 0.05F);
            world.playSoundEffect(x + 0.5, y + 0.5, z + 0.5, "minefantasy2:block.anvilsucceed", 1F, 1F);
        }

        return Salvage.salvage(user, junk, dropLevel * getPlayerDropLevel(user) * modifier);
    }

    private static boolean matches(EntityItem source, AxisAlignedBB box, ItemStack expected) {
        return !source.isDead && source.boundingBox.intersectsWith(box)
                && ItemStack.areItemStacksEqual(expected, source.getEntityItem());
    }

    private EntityItem getDrop(World world, AxisAlignedBB box) {
        List<EntityItem> drops = world.getEntitiesWithinAABB(EntityItem.class, box);
        for (EntityItem drop : drops) {
            if (!drop.isDead && drop.getEntityItem().stackSize > 0) return drop;
        }
        return null;
    }
}
