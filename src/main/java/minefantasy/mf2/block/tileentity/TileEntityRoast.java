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
import minefantasy.mf2.api.helpers.PlayerModeHelper;
import minefantasy.mf2.api.helpers.Sounds;
import minefantasy.mf2.api.helpers.Tiles;
import minefantasy.mf2.block.crafting.BlockRoast;
import minefantasy.mf2.block.list.BlockListMF;

public class TileEntityRoast extends TileEntityStation implements IHeatUser {

    /**
     * Enable high temperatures ruin cooking
     */
    public static boolean enableOverheat = true;
    public ItemStack[] items = new ItemStack[1];
    public float progress;
    public float maxProgress;
    public String texname = "basic";
    private Random rand = new Random();
    private int ticksExisted;
    private boolean refreshPending;
    /** The work the progress belongs to, kept across saves, and what watchers last got. */
    private final CraftState craft = new CraftState();
    private boolean isOvenTemp;

    public TileEntityRoast() {}

    @Override
    public void updateEntity() {
        super.updateEntity();
        ++ticksExisted;
        if (refreshPending) updateRecipe();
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
        if (player == null || player.worldObj != worldObj || PlayerModeHelper.isSpectator(player)) return false;
        if (refreshPending) updateRecipe();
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
            takeFromStation(player, 0);
            if (refreshPending) updateRecipe();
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

        // Even a recipe producing an identical stack must earn its next batch from zero.
        progress = 0;
        saveLater();
        if (!applyInPlace(burnt ? batch.burntPlan() : batch.plan)) updateRecipe();
    }

    private CookingBatch batch() {
        return CookingBatch.find(items[0], isOven());
    }

    /**
     * A hopper can restore the original stack immediately after taking one item. Wait for that rollback before
     * discarding work or sending an empty slot.
     */
    @Override
    public void onInventoryChanged() {
        refreshPending = worldObj != null && !worldObj.isRemote;
    }

    @Override
    public void setInventorySlotContents(int slot, ItemStack stack) {
        super.setInventorySlotContents(slot, stack);
        if (refreshPending) updateRecipe();
    }

    public void updateRecipe() {
        bind(batch());
    }

    private void bind(CookingBatch batch) {
        refreshPending = false;
        maxProgress = batch == null ? 0 : batch.found.recipe.getTime();
        if (!craft.follow(batch == null ? null : batch.plan)) {
            if (progress != 0 && worldObj != null && !worldObj.isRemote) saveLater();
            progress = 0;
        }
        sendState(false);
    }

    /** Keep the saved binding until the first cooking step checks the current recipe against it. */
    public void restoreRecipe() {
        CookRecipe.Found found = CookRecipe.find(items[0], isOven());
        maxProgress = found == null ? 0 : found.recipe.getTime();
        sendState(false);
    }

    public int getProgressBar(int i) {
        if (maxProgress <= 0) return 0;
        return Math.max(0, Math.min(i, (int) (i / maxProgress * progress)));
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
    public void readFromNBT(NBTTagCompound nbt) {
        super.readFromNBT(nbt);
        progress = nbt.getFloat("Progress");
        craft.read(nbt);
        refreshPending = false;
        maxProgress = nbt.getFloat("maxProgress");
        if (!Float.isFinite(maxProgress) || maxProgress < 0) maxProgress = 0;
        if (!craft.isRunning() || !Float.isFinite(progress) || progress < 0 || progress >= maxProgress) progress = 0;

        items = InventorySlots.read(nbt, "Items", items.length);
        if (items[0] == null) {
            craft.follow(null);
            progress = maxProgress = 0;
        }
    }

    @Override
    public void writeToNBT(NBTTagCompound nbt) {
        super.writeToNBT(nbt);
        nbt.setFloat("Progress", items[0] == null ? 0 : progress);
        craft.write(nbt);
        nbt.setFloat("maxProgress", items[0] == null ? 0 : maxProgress);

        InventorySlots.write(nbt, "Items", items);
    }

    @Override
    public String getInventoryName() {
        return "tile.roast.name";
    }

    @Override
    public int getInventoryStackLimit() {
        return 1;
    }

    @Override
    public boolean isItemValidForSlot(int slot, ItemStack item) {
        return false;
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
    protected ItemStack[] slots() {
        return items;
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

    @Override
    public Role role(int slot) {
        return Role.WORK;
    }
}
