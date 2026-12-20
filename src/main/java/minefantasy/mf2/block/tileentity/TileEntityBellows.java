package minefantasy.mf2.block.tileentity;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.common.util.ForgeDirection;

import minefantasy.mf2.api.helpers.PlayerModeHelper;
import minefantasy.mf2.api.helpers.Sounds;
import minefantasy.mf2.api.helpers.Tiles;
import minefantasy.mf2.api.refine.IBellowsUseable;

public class TileEntityBellows extends TileEntityShown {

    public int direction;
    public int prevPress = 0;
    public int press = 0;

    public TileEntityBellows() {

    }

    public void interact(EntityPlayer player, float powerLevel) {
        interact((EntityLivingBase) player, powerLevel);
    }

    public void interact(EntityLivingBase entity, float powerLevel) {
        if (PlayerModeHelper.isSpectator(entity) || !Float.isFinite(powerLevel) || powerLevel <= 0) return;
        if (press < 10) {
            IBellowsUseable forge = getFacingForge();
            if (entity instanceof EntityPlayer) {
                ((EntityPlayer) entity).playSound("minefantasy2:block.bellows", 1, 1);
            } else if (!worldObj.isRemote) {
                Sounds.at(this, "minefantasy2:block.bellows", 1.0F, 1.0F);
            }
            press = 50;
            if (forge != null) {
                forge.onUsedWithBellows(powerLevel);
            }
            if (!worldObj.isRemote) {
                markDirty();
                sendPacketToClients();
            }
        }
    }

    @Override
    public void updateEntity() {
        super.updateEntity();
        prevPress = press;
        if (press > 0) {
            press = Math.max(0, press - 2);
            if (!worldObj.isRemote) worldObj.markTileEntityChunkModified(xCoord, yCoord, zCoord, this);
        }
    }

    /** The press starts: it goes out once, then runs down on its own on every side. */
    private void sendPacketToClients() {
        NBTTagCompound moment = new NBTTagCompound();
        moment.setFloat("Press", press);
        sendMoment(moment);
    }

    public void readFromNBT(NBTTagCompound nbt) {
        super.readFromNBT(nbt);
        direction = nbt.getInteger("direction");
        press = Math.max(0, Math.min(50, nbt.getInteger("press")));
        prevPress = press;
    }

    public void writeToNBT(NBTTagCompound nbt) {
        super.writeToNBT(nbt);
        nbt.setInteger("direction", direction);
        nbt.setInteger("press", press);
    }

    public ForgeDirection getFacing() {
        int dir = worldObj.getBlockMetadata(xCoord, yCoord, zCoord);
        switch (dir)// clockwise
        {
            case 0: // SOUTH
                return ForgeDirection.SOUTH;
            case 1: // WEST
                return ForgeDirection.WEST;
            case 2: // NORTH
                return ForgeDirection.NORTH;
            case 3: // EAST
                return ForgeDirection.EAST;
        }
        return ForgeDirection.SOUTH;
    }

    public IBellowsUseable getFacingForge() {
        ForgeDirection dir = getFacing();
        int x2 = xCoord + dir.offsetX;
        int y2 = yCoord + dir.offsetY;
        int z2 = zCoord + dir.offsetZ;

        if (!worldObj.blockExists(x2, y2, z2)) return null;
        IBellowsUseable tile = Tiles.get(worldObj, x2, y2, z2, IBellowsUseable.class);
        if (tile != null) return tile;

        if (worldObj.getBlock(x2, y2, z2).getMaterial() != null
                && worldObj.getBlock(x2, y2, z2).getMaterial().isSolid()) {
            return getFacingForgeThroughWall();
        }
        return null;
    }

    public IBellowsUseable getFacingForgeThroughWall() {
        ForgeDirection dir = getFacing();
        int x2 = xCoord + (dir.offsetX * 2);
        int y2 = yCoord + (dir.offsetY * 2);
        int z2 = zCoord + (dir.offsetZ * 2);

        if (!worldObj.blockExists(x2, y2, z2)) return null;
        return Tiles.get(worldObj, x2, y2, z2, IBellowsUseable.class);
    }

    @Override
    public void show(NBTTagCompound state) {
        press = Math.max(0, Math.min(50, (int) state.getFloat("Press")));
    }
}
