package minefantasy.mf2.block.tileentity;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import minefantasy.mf2.api.cooking.CookRecipe;
import minefantasy.mf2.api.crafting.IHeatSource;
import minefantasy.mf2.api.crafting.IHeatUser;
import minefantasy.mf2.api.helpers.Sounds;
import minefantasy.mf2.api.helpers.Tiles;
import minefantasy.mf2.block.crafting.BlockRoast;
import minefantasy.mf2.block.list.BlockListMF;

public class TileEntityRoast extends TileEntityBatchStation implements IHeatUser {

    /**
     * Enable high temperatures ruin cooking
     */
    public static boolean enableOverheat = true;
    public String texname = "basic";
    private Random rand = new Random();
    private int ticksExisted;
    private boolean isOvenTemp;

    public TileEntityRoast() {
        super(1);
    }

    @Override
    public void updateEntity() {
        super.updateEntity();
        ++ticksExisted;
        if (ticksExisted == 10) {
            blockMetadata = worldObj.getBlockMetadata(xCoord, yCoord, zCoord);
            if (!worldObj.isRemote && items[0] != null) restoreRecipe();
        }
        if (!worldObj.isRemote) {
            if (ticksExisted % 20 == 0 && items[0] != null) {
                int heat = getSourceHeat();
                if (heat > 0) cook(heat);
            }
            return;
        }
        if (rand.nextInt(20) == 0 && getSourceHeat() > 0) {
            worldObj.spawnParticle(
                    "flame",
                    xCoord + 0.2F + (rand.nextFloat() * 0.6F),
                    yCoord + 0.2F,
                    zCoord + 0.2F + (rand.nextFloat() * 0.6F),
                    0F,
                    0F,
                    0F);
        }
    }

    public TileEntityRoast setInventoryModel(String tex, boolean isOven) {
        this.isOvenTemp = isOven;
        this.texname = tex;
        return this;
    }

    public boolean isOven() {
        if (worldObj == null) return isOvenTemp;
        Block base = worldObj.getBlock(xCoord, yCoord, zCoord);
        if (base instanceof BlockRoast) {
            return ((BlockRoast) base).isOven();
        }
        return false;
    }

    public boolean interact(EntityPlayer player) {
        if (!beginInteraction(player)) return false;
        ItemStack held = player.getHeldItem();
        ItemStack item = items[0];
        if (item == null) {
            CookRecipe.Found found = held == null || held.getItem() instanceof ItemBlock ? null
                    : CookRecipe.find(held, isOven());
            int amount = found == null ? 0 : found.recipe.getInput().getAmount();
            if (found != null && placeBatch(player, held, amount)) {
                if (worldObj.isRemote) return true;
                if (!isOven() && getSourceHeat() > 0) {
                    Sounds.at(this, "random.fizz", 1.0F, 1.0F);
                }
                return true;
            }
        } else {
            if (worldObj.isRemote) return true;
            takeBatch(player);
            return true;
        }
        return false;
    }

    /**
     * One step of cooking at the given heat. The recipe is looked up again first, before its temperatures are read: a
     * reload may have removed or changed it since the food went on, and then the cooking starts over on what the food
     * cooks by now instead of going on by the old recipe.
     */
    void cook(int temp) {
        if (worldObj == null || worldObj.isRemote || temp <= 0) return;
        CookingBatch batch = batch();
        if (batch == null && !craft.isRunning()) return;
        if (batch == null || !craft.holds(batch.plan)) {
            bind(batch);
            return;
        }
        CookRecipe current = batch.found.recipe;
        maxProgress = current.getTime();
        CookRecipe.HeatState heat = current.heatState(temp, enableOverheat);
        if (heat == CookRecipe.HeatState.TOO_COLD) return;
        boolean burnt = heat == CookRecipe.HeatState.OVERHEATED;
        if (!burnt) {
            progress += temp / 100F;
            saveLater();
            if (progress < maxProgress) return;
        }

        finishBatch(burnt ? batch.burntPlan() : batch.plan);
    }

    private CookingBatch batch() {
        return CookingBatch.find(items[0], isOven());
    }

    @Override
    public void updateRecipe() {
        bind(batch());
    }

    private void bind(CookingBatch batch) {
        bindBatch(batch == null ? null : batch.plan);
    }

    /** Keep the saved binding until the first cooking step checks the current recipe against it. */
    public void restoreRecipe() {
        CookRecipe.Found found = CookRecipe.find(items[0], isOven());
        maxProgress = found == null ? 0 : found.recipe.getTime();
        sendState(false);
    }

    public String getResultName() {
        CookRecipe.Found found = getShownCooking();
        return found == null ? "" : found.recipe.getOutput().getDisplayName();
    }

    /** Read without restarting or finishing the batch. */
    public CookRecipe.Found getShownCooking() {
        CookingBatch batch = batch();
        return batch != null && craft.holds(batch.plan) ? batch.found : null;
    }

    public boolean hasCookingProject() {
        return craft.isRunning();
    }

    /** Actual source heat used by cooking; air temperature alone does not advance a recipe. */
    public int getSourceHeat() {
        if (worldObj == null || !worldObj.blockExists(xCoord, yCoord - 1, zCoord)) return 0;
        IHeatSource source = Tiles.get(worldObj, xCoord, yCoord - 1, zCoord, IHeatSource.class);
        return source == null ? 0 : source.getHeat();
    }

    public int getWorkTemperature() {
        int heat = getSourceHeat();
        return heat > 0 ? heat
                : Math.round(minefantasy.mf2.api.heating.AmbientTemperature.get(worldObj, xCoord, yCoord, zCoord));
    }

    @Override
    public String getInventoryName() {
        return "tile.roast.name";
    }

    @Override
    public boolean canAccept(TileEntity tile) {
        return true;
    }

    @SideOnly(Side.CLIENT)
    public String getTexName() {
        if (worldObj == null) return texname;

        Block base = worldObj.getBlock(xCoord, yCoord, zCoord);
        if (base instanceof BlockRoast) {
            return ((BlockRoast) base).tex;
        }
        return "basic";
    }

    @Override
    public Block getBlockType() {
        if (worldObj == null) return BlockListMF.oven_stone;

        return super.getBlockType();
    }

    @Override
    public int getBlockMetadata() {
        if (worldObj == null) return 0;
        return super.getBlockMetadata();
    }

    @Override
    protected NBTTagCompound describe() {
        NBTTagCompound state = new NBTTagCompound();
        writeToNBT(state);
        return state;
    }

    @Override
    public void show(NBTTagCompound state) {
        readFromNBT(state);
    }
}
