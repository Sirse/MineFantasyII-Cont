package minefantasy.mf2.block.crafting;

import net.minecraft.block.material.Material;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import minefantasy.mf2.MineFantasyII;
import minefantasy.mf2.api.helpers.PlayerModeHelper;
import minefantasy.mf2.api.knowledge.InformationBase;
import minefantasy.mf2.api.knowledge.ResearchLogic;
import minefantasy.mf2.block.basic.BlockStation;
import minefantasy.mf2.block.tileentity.TileEntityStation;

abstract class BlockAssemblyBench<T extends TileEntityStation> extends BlockStation<T> {

    BlockAssemblyBench(Class<T> type) {
        super(Material.wood, type);
    }

    protected abstract InformationBase research();

    protected abstract boolean assemble(T bench, EntityPlayer user);

    private T accessible(World world, int x, int y, int z, EntityPlayer user, boolean explain) {
        if (PlayerModeHelper.isSpectator(user)) return null;
        if (!ResearchLogic.hasInfoUnlocked(user, research())) {
            if (explain && world.isRemote)
                user.addChatMessage(new ChatComponentText(StatCollector.translateToLocal("knowledge.unknownUse")));
            return null;
        }
        if (!world.isAirBlock(x, y + 1, z) && world.isSideSolid(x, y + 1, z, ForgeDirection.DOWN)) return null;
        return getTile(world, x, y, z);
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer user, int side, float dx, float dy,
            float dz) {
        T bench = accessible(world, x, y, z, user, true);
        if (bench == null) return false;
        if (!world.isRemote && (side != 1 || !assemble(bench, user)))
            user.openGui(MineFantasyII.instance, 0, world, x, y, z);
        return true;
    }

    @Override
    public void onBlockClicked(World world, int x, int y, int z, EntityPlayer user) {
        if (world.isRemote) return;
        T bench = accessible(world, x, y, z, user, false);
        if (bench != null) assemble(bench, user);
    }
}
