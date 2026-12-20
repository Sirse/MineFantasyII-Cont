package minefantasy.mf2.block.tileentity;

import java.util.ArrayDeque;
import java.util.Deque;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.WorldSavedData;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import minefantasy.mf2.api.helpers.Drops;
import minefantasy.mf2.api.helpers.SafeStacks;

/** Paid stacks that Forge refused. The dimension owns them even if the station is removed. */
public final class StationReturns extends WorldSavedData {

    private static final String KEY = "MineFantasy2_StationReturns";
    private final Deque<Return> waiting = new ArrayDeque<>();

    public StationReturns(String name) {
        super(name);
    }

    static StationReturns of(World world) {
        StationReturns data = (StationReturns) world.perWorldStorage.loadData(StationReturns.class, KEY);
        if (data == null) {
            data = new StationReturns(KEY);
            world.perWorldStorage.setData(KEY, data);
        }
        return data;
    }

    private static final class Return {

        final int x, z;
        final double y;
        final ItemStack stack;

        Return(int x, double y, int z, ItemStack stack) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.stack = stack;
        }

        boolean deliver(World world) {
            return world.blockExists(x, MathHelper.floor_double(y), z)
                    && Drops.trySpawn(world, x + .5, y, z + .5, stack.copy(), 10);
        }
    }

    /** The caller already paid. Never let a listener mutate the copy retained for another attempt. */
    public static void drop(TileEntity station, ItemStack stack) {
        drop(station.getWorldObj(), station.xCoord + .5, station.yCoord + 1.1, station.zCoord + .5, stack, 10);
    }

    public static void defer(TileEntity station, ItemStack stack) {
        defer(station.getWorldObj(), station.xCoord + .5, station.yCoord + 1.1, station.zCoord + .5, stack);
    }

    /** Keep the undelivered remainder at the original location, independent of the player or station. */
    public static void defer(World world, double x, double y, double z, ItemStack stack) {
        transfer(world, x, y, z, stack, 0, false);
    }

    public static void drop(World world, double x, double y, double z, ItemStack stack, int delay) {
        transfer(world, x, y, z, stack, delay, true);
    }

    private static void transfer(World world, double x, double y, double z, ItemStack stack, int delay,
            boolean attempt) {
        if (world == null || world.isRemote || stack == null || stack.getItem() == null || stack.stackSize <= 0) return;
        int bx = MathHelper.floor_double(x), by = Math.max(0, Math.min(255, MathHelper.floor_double(y))),
                bz = MathHelper.floor_double(z);
        ItemStack rest = stack.copy();
        int limit = Math.max(1, Math.min(64, rest.getMaxStackSize()));
        while (rest.stackSize > 0) {
            ItemStack piece = rest.splitStack(Math.min(limit, rest.stackSize));
            if (!attempt || !world.blockExists(bx, by, bz) || !Drops.trySpawn(world, x, y, z, piece.copy(), delay))
                of(world).keep(new Return(bx, Math.max(0, Math.min(255.99, y)), bz, piece));
        }
    }

    private void keep(Return next) {
        Return last = waiting.peekLast();
        if (last != null && last.x == next.x && last.y == next.y && last.z == next.z) {
            int moved = Math.min(next.stack.stackSize, SafeStacks.room(last.stack, next.stack, 64));
            last.stack.stackSize += moved;
            next.stack.stackSize -= moved;
        }
        if (next.stack.stackSize > 0) waiting.addLast(next);
        markDirty();
    }

    /** Round robin, at most one attempt per entry per pass, without loading chunks. */
    void retry(World world) {
        int count = Math.min(16, waiting.size());
        for (int i = 0; i < count; i++) {
            Return next = waiting.removeFirst();
            boolean delivered = false;
            try {
                delivered = next.deliver(world);
            } finally {
                if (delivered) markDirty();
                else waiting.addLast(next);
            }
        }
    }

    public static final class Ticks {

        @SubscribeEvent
        public void onTick(TickEvent.WorldTickEvent event) {
            World world = event.world;
            if (event.phase == TickEvent.Phase.END && !world.isRemote && world.getTotalWorldTime() % 100 == 0)
                of(world).retry(world);
        }
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        NBTTagList list = new NBTTagList();
        for (Return entry : waiting) {
            NBTTagCompound saved = new NBTTagCompound();
            saved.setInteger("X", entry.x);
            saved.setDouble("Y", entry.y);
            saved.setInteger("Z", entry.z);
            saved.setTag("Item", entry.stack.writeToNBT(new NBTTagCompound()));
            list.appendTag(saved);
        }
        tag.setTag("Returns", list);
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        waiting.clear();
        NBTTagList list = tag.getTagList("Returns", 10);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound saved = list.getCompoundTagAt(i);
            ItemStack stack = ItemStack.loadItemStackFromNBT(saved.getCompoundTag("Item"));
            if (stack != null && stack.stackSize > 0) waiting.addLast(
                    new Return(
                            saved.getInteger("X"),
                            saved.hasKey("Y", 3) ? saved.getInteger("Y") + 1.1 : saved.getDouble("Y"),
                            saved.getInteger("Z"),
                            stack));
        }
    }
}
