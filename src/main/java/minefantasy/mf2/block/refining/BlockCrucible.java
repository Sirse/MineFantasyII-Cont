package minefantasy.mf2.block.refining;

import java.util.List;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.effect.EntityLightningBolt;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import cpw.mods.fml.common.registry.GameRegistry;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import minefantasy.mf2.MineFantasyII;
import minefantasy.mf2.api.helpers.Drops;
import minefantasy.mf2.api.helpers.PlayerModeHelper;
import minefantasy.mf2.block.basic.BlockStation;
import minefantasy.mf2.block.list.BlockListMF;
import minefantasy.mf2.block.tileentity.TileEntityCrucible;
import minefantasy.mf2.config.ConfigHardcore;
import minefantasy.mf2.item.ItemFilledMould;
import minefantasy.mf2.item.list.ComponentListMF;
import minefantasy.mf2.item.list.CreativeTabMF;

public class BlockCrucible extends BlockStation<TileEntityCrucible> {

    public final boolean isActive;
    public int tier;
    public String type;
    public boolean isAuto;
    private Random rand = new Random();
    private IIcon sideTex, topTex;

    public BlockCrucible(String tex, int tier, boolean isActive) {
        super(Material.rock, TileEntityCrucible.class);
        this.tier = tier;
        this.type = tex;
        this.isActive = isActive;
        GameRegistry.registerBlock(this, "MF_Crucible" + tex + (isActive ? "Active" : ""));
        setBlockName("crucible." + tex);
        this.setStepSound(Block.soundTypeStone);
        this.setHardness(8F);
        this.setResistance(8F);
        this.setCreativeTab(CreativeTabMF.tabUtil);
    }

    private static TileEntityCrucible stationAt(IBlockAccess world, int x, int y, int z) {
        return (TileEntityCrucible) world.getTileEntity(x, y, z);
    }

    public static void updateFurnaceBlockState(boolean state, World world, int x, int y, int z) {
        Block block = world.getBlock(x, y, z);
        if (!(block instanceof BlockCrucible)) return;
        BlockCrucible crucible = (BlockCrucible) block;
        swapBlock(
                world,
                x,
                y,
                z,
                state ? getActiveBlock(crucible.tier, crucible.isAuto)
                        : getInactiveBlock(crucible.tier, crucible.isAuto));
    }

    private static Block getActiveBlock(int tier, boolean auto) {
        if (tier == 1) {
            return auto ? BlockListMF.crucibleauto_active : BlockListMF.crucibleadv_active;
        }
        if (tier == 2) {
            return BlockListMF.cruciblemythic_active;
        }
        if (tier == 3) {
            return BlockListMF.cruciblemaster_active;
        }
        return BlockListMF.crucible_active;
    }

    private static Block getInactiveBlock(int tier, boolean auto) {
        if (tier == 1) {
            return auto ? BlockListMF.crucibleauto : BlockListMF.crucibleadv;
        }
        if (tier == 2) {
            return BlockListMF.cruciblemythic;
        }
        if (tier == 3) {
            return BlockListMF.cruciblemaster;
        }
        return BlockListMF.crucible;
    }

    public BlockCrucible setAuto() {
        isAuto = true;
        return this;
    }

    @Override
    public void getSubBlocks(Item item, CreativeTabs tab, List list) {
        if (!isActive) {
            super.getSubBlocks(item, tab, list);
        }
    }

    @Override
    public TileEntity createNewTileEntity(World world, int meta) {
        return new TileEntityCrucible();
    }

    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbour) {
        TileEntityCrucible tile = stationAt(world, x, y, z);
        if (tile != null) tile.onNeighborChanged();
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int side, int meta) {
        return side == 1 ? topTex : sideTex;
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer user, int side, float xOffset,
            float yOffset, float zOffset) {
        TileEntityCrucible tile = stationAt(world, x, y, z);
        if (tile != null) {
            ItemStack held = user.getHeldItem();
            if (held != null && held.getItem() == ComponentListMF.artefacts && held.getItemDamage() == 3) {
                if (tier == 2 && isActive) {
                    --held.stackSize;
                    if (held.stackSize <= 0) {
                        user.setCurrentItemOrArmor(0, null);
                    }
                    if (!world.isRemote) {
                        // The crucible becomes a master one with all it holds, before the lightning strikes
                        swapBlock(world, x, y, z, BlockListMF.cruciblemaster_active);
                        world.spawnEntityInWorld(new EntityLightningBolt(world, x + 0.5, y + 1.5, z + 0.5));
                    }
                }
                return true;
            }
            if (!world.isRemote && tier >= 2) {
                BlockCrucible.updateFurnaceBlockState(tile.isCoated(), world, x, y, z);
            }
            ItemStack out = tile.getStackInSlot(tile.getSizeInventory() - 1);
            if (held != null && held.getItem() == ComponentListMF.ingot_mould
                    && out != null
                    && !(out.getItem() instanceof ItemBlock)) {
                if (world.isRemote || PlayerModeHelper.isSpectator(user) || held.stackSize <= 0 || out.stackSize <= 0)
                    return true;
                ItemStack result = out.copy();
                result.stackSize = 1;
                ItemStack mould = ItemFilledMould.createMould(result);
                int slot = held.stackSize == 1 ? user.inventory.currentItem : Drops.roomFor(user, mould, -1);
                if (slot < 0 || tile.decrStackSize(tile.getSizeInventory() - 1, 1) == null) return true;
                if (held.stackSize == 1) {
                    user.setCurrentItemOrArmor(0, mould);
                } else {
                    --held.stackSize;
                    if (!Drops.trySpawn(world, user.posX, user.posY, user.posZ, mould.copy(), 0))
                        Drops.restoreToSlot(user, slot, mould);
                }
                return true;
            }
            if (!world.isRemote) {
                user.openGui(MineFantasyII.instance, 0, world, x, y, z);
            }
        }
        return true;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister reg) {
        topTex = isActive ? reg.registerIcon("minefantasy2:processor/crucible_top_active_" + type)
                : reg.registerIcon("minefantasy2:processor/crucible_top_" + type);
        sideTex = reg.registerIcon("minefantasy2:processor/crucible_side_" + type);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public Item getItem(World world, int x, int y, int z) {
        return Item.getItemFromBlock(getInactiveBlock(tier, isAuto));
    }

    @Override
    public Item getItemDropped(int meta, Random rand, int fort) {
        return Item.getItemFromBlock(getInactiveBlock(tier, isAuto));
    }

    /** With Hardcore Ingots a broken crucible loses what it has already melted. */
    @Override
    protected int spilledSlots(TileEntityCrucible station) {
        return !isAuto && ConfigHardcore.HCCreduceIngots ? station.getSizeInventory() - 1 : station.getSizeInventory();
    }
}
