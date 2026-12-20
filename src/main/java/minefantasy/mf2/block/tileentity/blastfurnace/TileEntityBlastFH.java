package minefantasy.mf2.block.tileentity.blastfurnace;

import java.util.Random;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import minefantasy.mf2.api.crafting.MineFantasyFuels;
import minefantasy.mf2.api.helpers.Drops;
import minefantasy.mf2.api.helpers.Sounds;
import minefantasy.mf2.api.helpers.Tiles;
import minefantasy.mf2.block.refining.BlockBFH;
import minefantasy.mf2.block.tileentity.StationReturns;
import minefantasy.mf2.block.tileentity.TileEntityCrucible;
import minefantasy.mf2.config.ConfigHardcore;
import minefantasy.mf2.entity.EntityFireBlast;
import minefantasy.mf2.mechanics.ProtectionHelper;

public class TileEntityBlastFH extends TileEntityBlastFC {

    public static float maxProgress = 1200;
    public static int maxFurnaceHeight = 8;
    public int fuel;
    public int maxFuel;
    public float heat;
    public float progress;
    /** One blast per cycle. Only chambers working that same recipe since the start share it. */
    private final BlastCycle cycle = new BlastCycle(this);

    public static boolean isFuel(ItemStack item) {
        return getItemBurnTime(item) > 0;
    }

    public static int getItemBurnTime(ItemStack fuel) {
        return MineFantasyFuels.BLAST.get(fuel);
    }

    @Override
    public void updateEntity() {
        int previousFuel = fuel;
        float previousProgress = progress;
        int previousSmoke = smokeStorage;
        super.updateEntity();

        boolean wasBurning = isBurning();
        if (fuel > 0) {
            --fuel;
        }
        // Fuel is lit and progress made only while a chamber has something to smelt; without either it starts over
        boolean work = !worldObj.isRemote && isBuilt && (fuel > 0 || isFuel(items[0])) && prepareCycle();
        if (!worldObj.isRemote && !work) {
            cycle.clear();
            progress = 0;
        }
        if (work && smokeStorage < getMaxSmokeStorage()) {
            if (fuel > 0) {
                ++progress;
                if (progress >= maxProgress) {
                    progress = 0;
                    smeltItem();
                }
                if (ticksExisted % 10 == 0) {
                    smokeStorage += 2;
                }
            } else if (!worldObj.isRemote) {
                if (isFuel(items[0])) {
                    fuel = maxFuel = getItemBurnTime(items[0]);
                    spendFuel(0);
                }
            }
        }
        if (fireTime > 0) {
            if (fuel > 0) --fuel;
            smokeStorage++;
            fireTime--;
            if (ticksExisted % 10 == 0) shootFire();

        }
        if (!worldObj.isRemote
                && (fuel != previousFuel || progress != previousProgress || smokeStorage != previousSmoke)) {
            saveLater();
        }
        if (!worldObj.isRemote && wasBurning != isBurning()) {
            BlockBFH.updateFurnaceBlockState(isBurning(), this.worldObj, this.xCoord, this.yCoord, this.zCoord);
        }
    }

    private boolean prepareCycle() {
        if (progress > 0 && !cycle.isEmpty() && cycle.retainReady()) saveLater();
        if (progress == 0 || cycle.isEmpty()) {
            progress = 0;
            cycle.start();
        }
        return !cycle.isEmpty();
    }

    private void smeltItem() {
        cycle.finish();
        fireTime = 20;
        Sounds.at(this, "random.fizz", 2.0F, 0.5F);
        worldObj.playSoundEffect(xCoord + 0.5, yCoord + 0.25, zCoord + 0.5, "fire.fire", 1.0F, 0.75F);
        startFire(1, 0, 0);
        startFire(-1, 0, 0);
        startFire(0, 0, 1);
        startFire(0, 0, -1);
    }

    private void startFire(int x, int y, int z) {
        // x/y/z are offsets: resolve them once so the test and the write look at the same block
        int blockX = xCoord + x;
        int blockY = yCoord + y;
        int blockZ = zCoord + z;
        if (!worldObj.isRemote && worldObj.isAirBlock(blockX, blockY, blockZ)) {
            setFire(blockX, blockY, blockZ);
        }
    }

    /**
     * Whether the furnace may set fire at the spot: as its owner could place a block there. A furnace with no known
     * owner sets no fire, since no one's rights can be asked.
     */
    public boolean setFire(int x, int y, int z) {
        EntityPlayer owner = owner();
        return owner != null && ProtectionHelper.placeBlock(owner, worldObj, x, y, z, Blocks.fire, 0);
    }

    /**
     * Without a crucible below, Hardcore Ingots keeps a third of what the furnace smelts; the rest is lost.
     */
    public static boolean keepsLeftover(Random rand) {
        return !ConfigHardcore.HCCreduceIngots || rand.nextInt(3) == 0;
    }

    /** Puts a smelted result into the crucible below; what does not fit goes out into the world. */
    public void dropItem(ItemStack result) {
        if (result == null || result.getItem() == null || result.stackSize <= 0 || worldObj.isRemote) return;
        TileEntityCrucible crucible = Tiles.get(worldObj, xCoord, yCoord - 1, zCoord, TileEntityCrucible.class);
        if (crucible != null) {
            result = crucible.acceptBlastOutput(result);
            if (result == null) return;
        }

        // The input is already consumed at this point, so the leftover has to reach the world. Hardcore Ingots is a
        // reduction on top of that, not the only path that produces anything.
        if (keepsLeftover(rand)) {
            if (!Drops.trySpawn(worldObj, xCoord + 0.5, yCoord + 0.5, zCoord + 0.5, result.copy(), 0))
                StationReturns.defer(this, result);
        }
    }

    private void shootFire() {
        if (!worldObj.isRemote) {
            shootFire(-1, 0, 0);
            shootFire(1, 0, 0);
            shootFire(0, 0, -1);
            shootFire(0, 0, 1);
        }
    }

    private void shootFire(int x, int y, int z) {
        double v = 0.125D;
        EntityFireBlast fireball = new EntityFireBlast(
                worldObj,
                xCoord + 0.5 + x,
                yCoord,
                zCoord + 0.5 + z,
                x * v,
                y * v,
                z * v);
        fireball.getEntityData().setString("Preset", "BlastFurnace");
        // The blast acts for the furnace's owner, whose rights it asks; with no owner it changes no block
        fireball.setShooter(owner());
        fireball.modifySpeed(0.5F);
        worldObj.spawnEntityInWorld(fireball);
    }

    @Override
    protected void interact(TileEntityBlastFC tile) {

    }

    @Override
    protected boolean getIsBuilt() {
        return (isFirebrick(-1, 0, -1) && isFirebrick(1, 0, -1) && isFirebrick(-1, 0, 1) && isFirebrick(1, 0, 1))
                && (isAir(-1, 0, 0) && isAir(1, 0, 0) && isAir(0, 0, -1) && isAir(0, 0, 1));
    }

    @Override
    public void writeToNBT(NBTTagCompound nbt) {
        super.writeToNBT(nbt);

        nbt.setFloat("progress", progress);
        cycle.write(nbt);
        nbt.setInteger("fuel", fuel);
        nbt.setInteger("maxFuel", maxFuel);
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        super.readFromNBT(nbt);

        cycle.read(nbt);
        progress = cycle.isEmpty() ? 0 : nbt.getFloat("progress");
        if (!Float.isFinite(progress) || progress < 0 || progress >= maxProgress) progress = 0;
        fuel = nbt.getInteger("fuel");
        maxFuel = nbt.getInteger("maxFuel");
    }

    @Override
    public int[] getAccessibleSlotsFromSide(int side) {
        return side > 0 ? new int[] { 0 } : new int[] {};
    }

    @Override
    public boolean canInsertItem(int slot, ItemStack item, int side) {
        return side != 0 && isItemValidForSlot(slot, item);
    }

    @Override
    public boolean canExtractItem(int slot, ItemStack item, int side) {
        // Anything left in the fuel slot that no longer burns is spent container, so let automation clear it
        return slot == 0 && item != null && !isFuel(item);
    }

    @Override
    public boolean isItemValidForSlot(int slot, ItemStack item) {
        if (slot == 0) {
            return isFuel(item);
        }
        return false;
    }

    public boolean isBurning() {
        return fuel > 0;
    }

    public int getBurnTimeRemainingScaled(int i) {
        if (this.maxFuel <= 0) {
            return 0;
        }

        return fuel * i / maxFuel;
    }

    @Override
    public int getSizeInventory() {
        return 1;
    }

    @Override
    public int getMaxSmokeStorage() {
        return 10;
    }
}
