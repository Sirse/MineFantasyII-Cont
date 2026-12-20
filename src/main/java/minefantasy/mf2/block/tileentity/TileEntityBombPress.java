package minefantasy.mf2.block.tileentity;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;

import minefantasy.mf2.api.helpers.PlayerModeHelper;
import minefantasy.mf2.api.helpers.Sounds;
import minefantasy.mf2.api.helpers.Tiles;
import minefantasy.mf2.api.knowledge.ResearchLogic;
import minefantasy.mf2.knowledge.KnowledgeListMF;

public class TileEntityBombPress extends TileEntityShown {

    public float prevAnimation = 0F;
    public float animation = 0F;

    @Override
    public void updateEntity() {
        super.updateEntity();
        prevAnimation = animation;
        if (worldObj.isBlockIndirectlyGettingPowered(xCoord, yCoord, zCoord)) {
            if (!worldObj.isRemote && animation == 0F) stroke(null);
            // Even without a bench the rising edge is spent until the piston retracts.
            moveTo(1F);
        } else {
            moveTo(Math.max(0F, animation - 0.05F));
        }
    }

    private void moveTo(float position) {
        if (animation == position) return;
        animation = position;
        if (!worldObj.isRemote) markDirty();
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

    public static boolean canOperate(EntityPlayer user) {
        return user != null && !PlayerModeHelper.isSpectator(user)
                && ResearchLogic.hasInfoUnlocked(user, KnowledgeListMF.bombs);
    }

    public void use(EntityPlayer user) {
        if (!worldObj.isRemote && animation == 0F && canOperate(user)) stroke(user);
    }

    private void stroke(EntityPlayer user) {
        TileEntityBombBench under = Tiles.get(worldObj, xCoord, yCoord - 1, zCoord, TileEntityBombBench.class);
        if (under != null) {
            moveTo(1F);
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
