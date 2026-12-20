package minefantasy.mf2.api.helpers;

import java.util.function.BooleanSupplier;

import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import minefantasy.mf2.block.tileentity.StationReturns;
import minefantasy.mf2.network.NetworkUtils;

/** Items thrown into the world. Nothing is thrown on the client, nor for an empty stack. */
public final class Drops {

    private Drops() {}

    /** Give a reward on the server. A successful insertion may still leave part of the stack behind. */
    public static void giveOrDrop(EntityPlayer player, ItemStack stack) {
        giveOrDrop(player, stack, 0F);
    }

    public static void giveOrDrop(EntityPlayer player, ItemStack stack, float height) {
        if (player.worldObj.isRemote || stack == null || stack.getItem() == null || stack.stackSize <= 0) return;
        ItemStack refused = giveOrReturn(player, stack, height);
        if (refused != null)
            StationReturns.defer(player.worldObj, player.posX, player.posY + height, player.posZ, refused);
    }

    /** Backhand appends equipment slots to mainInventory. Only the hotbar and backpack accept automatic returns. */
    private static int storageSlots(ItemStack[] slots) {
        return Math.min(36, slots.length);
    }

    /** Insert what fits, including in creative where vanilla otherwise discards the excess. */
    public static ItemStack giveOrReturn(EntityPlayer player, ItemStack stack) {
        return giveOrReturn(player, stack, 0F);
    }

    private static ItemStack giveOrReturn(EntityPlayer player, ItemStack stack, float height) {
        if (player.worldObj.isRemote || stack == null || stack.stackSize <= 0) return stack;
        ItemStack rest = stack.copy();
        ItemStack[] slots = player.inventory.mainInventory;
        for (int pass = 0; pass < 2 && rest.stackSize > 0; pass++) {
            for (int i = 0; i < storageSlots(slots) && rest.stackSize > 0; i++) {
                ItemStack current = slots[i];
                if (pass == 0 ? current == null : current != null) continue;
                if (current != null && !rest.isStackable()) continue;
                int moved = Math
                        .min(rest.stackSize, SafeStacks.room(current, rest, player.inventory.getInventoryStackLimit()));
                if (moved <= 0) continue;
                if (current == null) player.inventory.setInventorySlotContents(i, rest.splitStack(moved));
                else {
                    current.stackSize += moved;
                    rest.stackSize -= moved;
                }
                slots[i].animationsToGo = 5;
                player.inventory.markDirty();
            }
        }
        if (rest.stackSize <= 0) return null;
        if (player.captureDrops) return player.entityDropItem(rest.copy(), height) == null ? rest : null;
        return trySpawn(player.worldObj, player.posX, player.posY + height, player.posZ, rest.copy(), 10) ? null : rest;
    }

    /** Pay from the actual hand before any return can trigger a world event. */
    public static boolean spendHeld(EntityPlayer player, ItemStack held, int amount) {
        if (player.worldObj.isRemote || PlayerModeHelper.isSpectator(player)
                || held == null
                || held != player.getHeldItem()
                || amount <= 0
                || held.stackSize < amount)
            return false;
        held.stackSize -= amount;
        if (held.stackSize == 0) player.setCurrentItemOrArmor(0, null);
        player.inventory.markDirty();
        return true;
    }

    /** Return one container per paid item, filling the vacated hand first. */
    public static void returnContainers(EntityPlayer player, ItemStack container, int count) {
        if (player.worldObj.isRemote || container == null || count <= 0) return;
        ItemStack unit = SafeStacks.single(container);
        if (unit == null) return;
        int limit = Math.max(1, Math.min(player.inventory.getInventoryStackLimit(), unit.getMaxStackSize()));
        while (count > 0) {
            ItemStack batch = unit.copy();
            batch.stackSize = Math.min(count, limit);
            count -= batch.stackSize;
            if (player.getHeldItem() == null) {
                player.setCurrentItemOrArmor(0, batch);
                player.inventory.markDirty();
            } else giveOrDrop(player, batch);
        }
    }

    /** Reserve the returned container before adding fuel. A refused fill costs nothing. */
    public static boolean useFuel(EntityPlayer player, ItemStack held, BooleanSupplier accept) {
        if (player.worldObj.isRemote || held == null
                || held != player.getHeldItem()
                || held.stackSize <= 0
                || PlayerModeHelper.isSpectator(player))
            return false;
        if (player.capabilities.isCreativeMode) return accept.getAsBoolean();
        ItemStack before = held.copy();
        ItemStack container = SafeStacks.containerOf(held);
        int slot = -1;
        if (held.stackSize > 1 && container != null) {
            slot = roomFor(player, container, -1);
            if (slot < 0) return false;
        }
        if (player.getHeldItem() != held || !ItemStack.areItemStacksEqual(before, held) || !accept.getAsBoolean())
            return false;
        if (--held.stackSize == 0) player.setCurrentItemOrArmor(0, container);
        else if (container != null) restoreToSlot(player, slot, container);
        if (container != null) NetworkUtils.afterBlockUse(player);
        return true;
    }

    /** @deprecated Pass the station's acceptance check to {@link #useFuel} before crediting fuel. */
    @Deprecated
    public static void spendFuel(EntityPlayer player, ItemStack held) {
        useFuel(player, held, () -> true);
    }

    /** For transfers that must keep their source if Forge rejects the entity. */
    public static boolean trySpawn(World world, double x, double y, double z, ItemStack stack, int delay) {
        EntityItem entity = make(world, x, y, z, stack, delay);
        return entity != null && world.spawnEntityInWorld(entity);
    }

    /** Thrown with the usual random nudge; {@code delay} is the ticks before it can be picked up. */
    public static EntityItem spawn(World world, double x, double y, double z, ItemStack stack, int delay) {
        EntityItem entity = make(world, x, y, z, stack, delay);
        if (entity != null) {
            world.spawnEntityInWorld(entity);
        }
        return entity;
    }

    /** Thrown with the given motion, set before players are told of it. */
    public static EntityItem spawn(World world, double x, double y, double z, ItemStack stack, int delay,
            double motionX, double motionY, double motionZ) {
        EntityItem entity = make(world, x, y, z, stack, delay);
        if (entity != null) {
            entity.motionX = motionX;
            entity.motionY = motionY;
            entity.motionZ = motionZ;
            world.spawnEntityInWorld(entity);
        }
        return entity;
    }

    public static boolean tryStill(World world, double x, double y, double z, ItemStack stack, int delay) {
        EntityItem entity = make(world, x, y, z, stack, delay);
        if (entity == null) return false;
        entity.motionX = entity.motionY = entity.motionZ = 0;
        return world.spawnEntityInWorld(entity);
    }

    /** Laid down where it stands, without a nudge. */
    public static EntityItem still(World world, double x, double y, double z, ItemStack stack, int delay) {
        return spawn(world, x, y, z, stack, delay, 0, 0, 0);
    }

    private static EntityItem make(World world, double x, double y, double z, ItemStack stack, int delay) {
        if (world == null || world.isRemote || stack == null || stack.getItem() == null || stack.stackSize <= 0) {
            return null;
        }
        EntityItem entity = new EntityItem(world, x, y, z, stack);
        entity.delayBeforeCanPickup = delay;
        return entity;
    }

    /** Thrown from the middle of a block. */
    public static EntityItem fromBlock(World world, int x, int y, int z, ItemStack stack) {
        return spawn(world, x + 0.5D, y + 0.5D, z + 0.5D, stack, 10);
    }

    /** Thrown from a random spot within a block, as a broken block drops. */
    public static EntityItem scattered(World world, int x, int y, int z, ItemStack stack) {
        if (world == null) {
            return null;
        }
        float spread = 0.7F;
        double dx = world.rand.nextFloat() * spread + (1.0F - spread) * 0.5D;
        double dy = world.rand.nextFloat() * spread + (1.0F - spread) * 0.5D;
        double dz = world.rand.nextFloat() * spread + (1.0F - spread) * 0.5D;
        return spawn(world, x + dx, y + dy, z + dz, stack, 10);
    }

    /** Laid at the player's feet, to be picked up at once. */
    public static EntityItem toPlayer(EntityPlayer player, ItemStack stack) {
        return still(player.worldObj, player.posX, player.posY, player.posZ, stack, 0);
    }

    /** Pay for one serving before granting effects. The last serving returns its container in hand. */
    public static ItemStack consumeOne(EntityPlayer player, ItemStack source, ItemStack container, Runnable effects) {
        if (player.worldObj.isRemote || source.stackSize <= 0 || PlayerModeHelper.isSpectator(player)) return source;
        if (player.capabilities.isCreativeMode) {
            effects.run();
            return source;
        }
        int slot = -1;
        if (source.stackSize > 1 && container != null) {
            slot = roomFor(player, container, -1);
            if (slot < 0) return source;
        }
        --source.stackSize;
        if (slot >= 0) restoreToSlot(player, slot, container);
        effects.run();
        return source.stackSize == 0 && container != null ? container : source;
    }

    /** Keep a separate copy for the reserved slot if a join listener changes or cancels the entity. */
    public static void dropOrRestore(EntityPlayer player, ItemStack stack, int slot) {
        if (!tryStill(player.worldObj, player.posX, player.posY, player.posZ, stack.copy(), 0))
            restoreToSlot(player, slot, stack);
    }

    /** A slot outside the hand that can take the whole result, excluding an already reserved slot. */
    public static int roomFor(EntityPlayer player, ItemStack result, int exclude) {
        ItemStack[] slots = player.inventory.mainInventory;
        int empty = -1;
        for (int i = 0; i < storageSlots(slots); i++) {
            if (i == exclude || i == player.inventory.currentItem) continue;
            if (slots[i] == null) {
                if (empty < 0) empty = i;
            } else if (SafeStacks.room(slots[i], result, 64) >= result.stackSize) return i;
        }
        return empty;
    }

    public static void restoreToSlot(EntityPlayer player, int slot, ItemStack result) {
        ItemStack existing = player.inventory.getStackInSlot(slot);
        if (existing == null) player.inventory.setInventorySlotContents(slot, result);
        else if (SafeStacks.room(existing, result, 64) >= result.stackSize) existing.stackSize += result.stackSize;
        else Drops.giveOrDrop(player, result);
        player.inventory.markDirty();
    }
}
