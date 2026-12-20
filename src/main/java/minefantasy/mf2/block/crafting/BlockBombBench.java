package minefantasy.mf2.block.crafting;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.IIcon;
import net.minecraft.world.World;

import cpw.mods.fml.common.registry.GameRegistry;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import minefantasy.mf2.api.knowledge.InformationBase;
import minefantasy.mf2.block.tileentity.TileEntityBombBench;
import minefantasy.mf2.item.list.CreativeTabMF;
import minefantasy.mf2.knowledge.KnowledgeListMF;

public class BlockBombBench extends BlockAssemblyBench<TileEntityBombBench> {

    public static int bomb_RI = 102;
    private Random rand = new Random();

    public BlockBombBench() {
        super(TileEntityBombBench.class);
        GameRegistry.registerBlock(this, "MF_BombCrafter");
        setBlockName("bombBench");
        this.setStepSound(Block.soundTypeStone);
        this.setHardness(5F);
        this.setResistance(2F);
        this.setLightOpacity(0);
        this.setCreativeTab(CreativeTabMF.tabUtil);
    }

    @Override
    public boolean renderAsNormalBlock() {
        return false;
    }

    @Override
    public boolean isOpaqueCube() {
        return false;
    }

    @Override
    protected InformationBase research() {
        return KnowledgeListMF.bombs;
    }

    @Override
    protected boolean assemble(TileEntityBombBench bench, EntityPlayer user) {
        return bench.tryCraft(user, false);
    }

    @Override
    public TileEntity createNewTileEntity(World world, int meta) {
        return new TileEntityBombBench();
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int side, int meta) {
        if (side == 1) {
            return Blocks.crafting_table.getIcon(1, meta);
        }
        return Blocks.anvil.getIcon(0, 0);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister reg) {

    }

    @Override
    public int getRenderType() {
        return bomb_RI;
    }

    @Override
    protected boolean facesPlacer() {
        return true;
    }
}
