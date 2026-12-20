package minefantasy.mf2.api.heating;

import net.minecraft.block.material.Material;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.IFluidHandler;

import minefantasy.mf2.api.helpers.Drops;
import minefantasy.mf2.api.helpers.FluidContainers;
import minefantasy.mf2.api.helpers.PlayerModeHelper;
import minefantasy.mf2.api.helpers.SafeStacks;
import minefantasy.mf2.api.helpers.Sounds;
import minefantasy.mf2.api.helpers.Tiles;
import minefantasy.mf2.item.list.ComponentListMF;
import minefantasy.mf2.mechanics.ProtectionHelper;
import minefantasy.mf2.mechanics.QuenchFlare;

public class TongsHelper {

    /**
     * Determines if an item is held
     */
    public static boolean hasHeldItem(ItemStack tongs) {
        return tongs != null && tongs.hasTagCompound() && tongs.getTagCompound().getBoolean("Held");
    }

    private static void forget(ItemStack tongs) {
        NBTTagCompound nbt = getNBT(tongs);
        nbt.removeTag("Saved");
        nbt.removeTag("Held");
    }

    public static ItemStack clearHeldItem(ItemStack tongs, EntityLivingBase user) {
        if (!user.worldObj.isRemote && hasHeldItem(tongs)) {
            forget(tongs);
            tongs.damageItem(1, user);
        }
        return tongs;
    }

    /** Take a hot output or put the entire held stack in the first eligible empty input. */
    public static boolean transfer(EntityPlayer player, IInventory station, int output, int inputs) {
        ItemStack tongs = player.getHeldItem();
        if (tongs == null || tongs.stackSize != 1 || PlayerModeHelper.isSpectator(player)) return false;
        boolean putting = hasHeldItem(tongs);
        ItemStack stack = putting ? getHeldItem(tongs) : station.getStackInSlot(output);
        if (stack == null || stack.stackSize <= 0
                || stack.stackSize > SafeStacks.room(null, stack, station.getInventoryStackLimit()))
            return false;
        if (!putting) {
            if (stack.getItem() != ComponentListMF.hotItem || !isHotItem(stack)) return false;
            if (!player.worldObj.isRemote) {
                station.setInventorySlotContents(output, null);
                store(tongs, stack);
            }
            return true;
        }
        for (int slot = 0; slot < inputs; slot++) {
            if (station.getStackInSlot(slot) != null || !station.isItemValidForSlot(slot, stack)) continue;
            if (!player.worldObj.isRemote) {
                clearHeldItem(tongs, player);
                station.setInventorySlotContents(slot, stack);
            }
            return true;
        }
        return false;
    }

    /** Server-side quench, whether held directly or with tongs. Check edit rights with the tool in hand. */
    public static ItemStack quench(EntityPlayer player, ItemStack item, ItemStack held, MovingObjectPosition at) {
        World world = player.worldObj;
        if (world.isRemote || held == null || held.stackSize <= 0) return null;
        if (Heatable.getItem(held) == null) return null;
        Quench.Source source = beginQuench(player, item, at);
        if (source == null) return null;
        int x = at.blockX, y = at.blockY, z = at.blockZ;
        if (QuenchFlare.flares(held, source)) QuenchFlare.flare(world, x, y, z, player);
        ItemStack cooled = Quench.cool(held, source, player, world.rand);
        if (cooled == null) return null;
        cooled.stackSize = held.stackSize;
        quenchEffects(player, at);
        return cooled;
    }

    public static Quench.Source beginQuench(EntityPlayer player, ItemStack item, MovingObjectPosition at) {
        World world = player.worldObj;
        if (world.isRemote || at == null
                || at.typeOfHit != MovingObjectPosition.MovingObjectType.BLOCK
                || PlayerModeHelper.isSpectator(player))
            return null;
        int x = at.blockX, y = at.blockY, z = at.blockZ;
        if (!world.canMineBlock(player, x, y, z) || !player.canPlayerEdit(x, y, z, at.sideHit, item)) return null;
        return findQuench(world, x, y, z, player);
    }

    public static void quenchEffects(EntityPlayer player, MovingObjectPosition at) {
        World world = player.worldObj;
        int x = at.blockX, y = at.blockY, z = at.blockZ;
        Sounds.quench(player);
        for (int a = 0; a < 5; a++) {
            world.spawnParticle("largesmoke", x + 0.5F, y + 1, z + 0.5F, 0, 0.065F, 0);
        }
    }

    /** The paid quench result stays in the tongs if the world rejects the drop. */
    public static void release(ItemStack tongs, EntityPlayer player, ItemStack result, MovingObjectPosition at) {
        World world = player.worldObj;
        if (world.isRemote || !hasHeldItem(tongs) || result == null || result.stackSize <= 0) return;
        forget(tongs);
        boolean accepted = false;
        try {
            if (at != null && world.isAirBlock(at.blockX, at.blockY + 1, at.blockZ)) {
                accepted = Drops.tryStill(world, at.blockX + 0.5, at.blockY + 1, at.blockZ + 0.5, result.copy(), 20);
            } else if (player.captureDrops) {
                accepted = player.entityDropItem(result.copy(), 0) != null;
            } else {
                accepted = Drops.trySpawn(world, player.posX, player.posY, player.posZ, result.copy(), 10);
            }
        } finally {
            if (!accepted) store(tongs, result);
        }
        if (accepted) tongs.damageItem(1, player);
    }

    /**
     * Picks up an item
     */
    public static boolean trySetHeldItem(ItemStack tongs, ItemStack item) {
        if (item == null || item.getItem() == null || !isHotItem(item) || item.getItem() instanceof ItemBlock) {
            return false;
        }
        if (hasHeldItem(tongs)) return false;
        store(tongs, item);
        return true;
    }

    private static void store(ItemStack tongs, ItemStack item) {
        NBTTagCompound nbt = getNBT(tongs);
        nbt.setBoolean("Held", true);
        NBTTagCompound save = new NBTTagCompound();
        item.writeToNBT(save);
        nbt.setTag("Saved", save);
    }

    /**
     * Used to determine if an item burns you when held, and if tongs can pick it up
     */
    public static boolean isHotItem(ItemStack item) {
        if (item.getItem() instanceof IHotItem) {
            return ((IHotItem) item.getItem()).isHot(item);
        }
        return false;
    }

    /**
     * Determines if it can be cooled in a water source
     */
    public static boolean isCoolableItem(ItemStack item) {
        if (item.getItem() instanceof IHotItem) {
            return ((IHotItem) item.getItem()).isCoolable(item);
        }
        return false;
    }

    /**
     * Gets the item picked up
     */
    public static ItemStack getHeldItem(ItemStack tongs) {
        if (!hasHeldItem(tongs)) return null;
        return ItemStack.loadItemStackFromNBT(tongs.getTagCompound().getCompoundTag("Saved"));
    }

    /** @deprecated Use {@link #getHeldItem(ItemStack)}. */
    @Deprecated
    public static ItemStack getHeldItemTongs(ItemStack tongs) {
        return getHeldItem(tongs);
    }

    public static NBTTagCompound getNBT(ItemStack item) {
        if (!item.hasTagCompound()) {
            item.setTagCompound(new NBTTagCompound());
        }
        return item.getTagCompound();
    }

    /** The fluid a quench takes from a tank: a trough unit, 62.5 mB, rounded up. */
    public static final int QUENCH_FLUID = 63;
    /** How much riskier water out of a proper bath, a cauldron or open water, quenches. */
    public static float RAW_WATER_RISK = 1.5F;

    /**
     * Where a piece can be quenched here, taking what the quench uses: a quench block, any tank of a quenching fluid
     * (which loses {@link #QUENCH_FLUID}), a water block (which boils away) or a cauldron (which loses a level). Null
     * when there is nothing to quench in, or the smith may not use what is here. Only the server takes from a tank or
     * cauldron; boiling a water block away is breaking it.
     */
    public static Quench.Source findQuench(World world, int i, int j, int k, EntityPlayer smith) {
        if (!ProtectionHelper.canInteract(smith, world, i, j, k)) {
            return null;
        }
        IQuenchBlock block = Tiles.get(world, i, j, k, IQuenchBlock.class);
        if (block != null) {
            // Asked before quenching: the last of it may go. A fluid that no longer quenches is not taken
            QuenchMedium medium = QuenchMedium.of(block.quenchFluid());
            if (medium == null && block.quenchFluid() != null) {
                return null;
            }
            if (block.quench() >= 0) {
                return new Quench.Source(medium == null ? QuenchMedium.WATER : medium, 1F);
            }
        }
        QuenchMedium tank = takeFromTank(world, i, j, k);
        if (tank != null) {
            return new Quench.Source(tank, 1F);
        }
        if (world.getBlock(i, j, k).getMaterial() == Material.water) {
            if (!world.isRemote && !ProtectionHelper.breakBlock(smith, world, i, j, k)) {
                return null;
            }
            return new Quench.Source(QuenchMedium.WATER, RAW_WATER_RISK);
        }
        if (isCauldron(world, i, j, k)) {
            lowerCauldron(world, i, j, k);
            return new Quench.Source(QuenchMedium.WATER, RAW_WATER_RISK);
        }
        return null;
    }

    /** Takes a quench's worth of a quenching fluid from a tank here; the client only asks. */
    private static QuenchMedium takeFromTank(World world, int x, int y, int z) {
        IFluidHandler tank = Tiles.get(world, x, y, z, IFluidHandler.class);
        if (tank == null) {
            return null;
        }
        FluidStack offered = tank.drain(ForgeDirection.UNKNOWN, QUENCH_FLUID, false);
        QuenchMedium medium = offered == null ? null : QuenchMedium.of(offered.getFluid());
        if (medium == null || offered.amount < QUENCH_FLUID) {
            return null;
        }
        FluidStack wanted = offered.copy();
        wanted.amount = QUENCH_FLUID;
        return world.isRemote || FluidContainers.drainExact(tank, ForgeDirection.UNKNOWN, wanted) ? medium : null;
    }

    /**
     * Draws {@code amount} millibuckets of water here for a container: from any tank (troughs included), a cauldron
     * (which loses a level) or a water block, which is left in place, as a bottle leaves it. Returns whether there was
     * water the player may draw; only the server takes it.
     */
    public static boolean drawWater(World world, int x, int y, int z, int amount, EntityPlayer player) {
        if (amount <= 0 || !ProtectionHelper.canInteract(player, world, x, y, z)) {
            return false;
        }
        if (takeTankWater(world, x, y, z, amount)) {
            return true;
        }
        if (isCauldron(world, x, y, z)) {
            lowerCauldron(world, x, y, z);
            return true;
        }
        return world.getBlock(x, y, z).getMaterial() == Material.water;
    }

    /** Takes exactly {@code amount} of water from a tank here, if it has that much; the client only asks. */
    private static boolean takeTankWater(World world, int x, int y, int z, int amount) {
        IFluidHandler tank = Tiles.get(world, x, y, z, IFluidHandler.class);
        if (tank == null) {
            return false;
        }
        FluidStack wanted = new FluidStack(FluidRegistry.WATER, amount);
        FluidStack offered = tank.drain(ForgeDirection.UNKNOWN, wanted.copy(), false);
        if (offered == null || !wanted.isFluidEqual(offered) || offered.amount < amount) {
            return false;
        }
        return world.isRemote || FluidContainers.drainExact(tank, ForgeDirection.UNKNOWN, wanted);
    }

    private static void lowerCauldron(World world, int x, int y, int z) {
        if (!world.isRemote) {
            Blocks.cauldron.func_150024_a(world, x, y, z, world.getBlockMetadata(x, y, z) - 1);
        }
    }

    public static boolean isCauldron(World world, int x, int y, int z) {
        return world.getBlock(x, y, z) == Blocks.cauldron && world.getBlockMetadata(x, y, z) > 0;
    }

}
