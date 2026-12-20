package minefantasy.mf2.block.tileentity;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;

import minefantasy.mf2.api.helpers.Sounds;
import minefantasy.mf2.api.helpers.Tiles;

public class TileEntityBombPress extends TileEntityShown {

    public float prevAnimation = 0F;
    public float animation = 0F;

    @Override
    public void updateEntity() {
        super.updateEntity();
        prevAnimation = animation;
        if (worldObj.isBlockIndirectlyGettingPowered(xCoord, yCoord, zCoord)) {
            if (animation <= 0) {
                if (!worldObj.isRemote) use(null);
            }
            if (animation != 1F && !worldObj.isRemote) markDirty();
            animation = 1.0F;
        } else {
            if (animation > 0) {
                animation = Math.max(0F, animation - 0.05F);
                if (!worldObj.isRemote) worldObj.markTileEntityChunkModified(xCoord, yCoord, zCoord, this);
            }
        }
    }

    @Override
    public void writeToNBT(NBTTagCompound nbt) {
        super.writeToNBT(nbt);
        nbt.setFloat("Press", animation);
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        super.readFromNBT(nbt);
        show(nbt);
        prevAnimation = animation;
    }

    public void use(EntityPlayer user) {
        if (worldObj.isRemote || animation > 0) return;
        TileEntityBombBench under = Tiles.get(worldObj, xCoord, yCoord - 1, zCoord, TileEntityBombBench.class);
        if (under != null) {
            animation = 1.0F;
            markDirty();
            under.tryCraft(user, true);
            Sounds.at(this, "tile.piston.out", 1.0F, 0.75F);
            syncAnimation();
        }
    }

    /** The press starts: it goes out once, then runs down on its own on every side. */
    private void syncAnimation() {
        NBTTagCompound moment = new NBTTagCompound();
        moment.setFloat("Press", animation);
        sendMoment(moment);
    }

    @Override
    public void show(NBTTagCompound state) {
        float value = state.getFloat("Press");
        animation = Float.isFinite(value) ? Math.min(1F, Math.max(0F, value)) : 0F;
    }
}
