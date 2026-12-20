package minefantasy.mf2.api.helpers;

import java.util.function.Predicate;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidContainerRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.IFluidContainerItem;
import net.minecraftforge.fluids.IFluidHandler;

import minefantasy.mf2.network.NetworkUtils;

/**
 * Fluid in what a player holds, through both of Forge's container kinds: an item that keeps its fluid itself
 * ({@link IFluidContainerItem}, such as universal cells and portable tanks, drained by the millibucket) and a
 * filled/empty pair in the {@link FluidContainerRegistry} (buckets, bottles, cells and cans, emptied whole).
 * <p>
 * As fluid mods do it: the item's own fluid is asked first, every transfer is simulated before it is made and made only
 * in full, one item of a stack is worked and the result handed back (to the inventory, when a slot is available),
 * nothing is used up in creative mode, and only the server changes the inventory.
 */
public final class FluidContainers {

    /** Commit a simulated drain. Some handlers change between the two calls. */
    public static boolean drainExact(IFluidHandler tank, ForgeDirection side, FluidStack wanted) {
        if (wanted == null || wanted.amount <= 0 || wanted.getFluid() == null) return false;
        FluidStack drawn = tank.drain(side, wanted.copy(), true);
        if (drawn == null || drawn.amount <= 0 || drawn.getFluid() == null) return false;
        if (wanted.isFluidEqual(drawn) && drawn.amount == wanted.amount) return true;
        // Forge has no atomic rollback. Offer the actual fluid back, even if the tank changed type.
        tank.fill(side, drawn.copy(), true);
        return false;
    }

    private FluidContainers() {}

    /** The millibuckets of the fluid in one item of the stack, 0 for another fluid or no container. */
    public static int amountIn(ItemStack stack, Fluid fluid) {
        FluidStack held = fluidIn(stack);
        return held != null && held.getFluid() == fluid ? held.amount : 0;
    }

    /** Whether the stack keeps its own fluid, drained by the millibucket, rather than being emptied whole. */
    public static boolean keepsOwn(ItemStack stack) {
        return stack != null && stack.getItem() instanceof IFluidContainerItem;
    }

    private static FluidStack fluidIn(ItemStack stack) {
        if (stack == null || stack.stackSize <= 0 || stack.getItem() == null) {
            return null;
        }
        ItemStack one = one(stack);
        if (stack.getItem() instanceof IFluidContainerItem) {
            return ((IFluidContainerItem) stack.getItem()).getFluid(one);
        }
        return FluidContainerRegistry.getFluidForFilledItem(one);
    }

    /** Work on a single detached item. Publish it only once both ends agree on the amount. */
    private static final class Transfer {

        final FluidStack fluid;
        final ItemStack result;

        Transfer(FluidStack fluid, ItemStack result) {
            this.fluid = fluid;
            this.result = result;
        }
    }

    private static FluidStack portion(FluidStack source, int amount) {
        FluidStack copy = source.copy();
        copy.amount = amount;
        return copy;
    }

    private static boolean matches(FluidStack actual, FluidStack fluid, int amount) {
        if (amount == 0) return actual == null || actual.amount == 0;
        return actual != null && actual.amount == amount && fluid.isFluidEqual(actual);
    }

    private static Transfer drain(ItemStack held, FluidStack inside, int min, int max, boolean commit) {
        if (inside == null || inside.getFluid() == null || min <= 0 || max < min || inside.amount < min) return null;
        ItemStack result = one(held);
        if (!keepsOwn(held)) {
            if (inside.amount > max) return null;
            return new Transfer(inside, FluidContainerRegistry.drainFluidContainer(result));
        }
        IFluidContainerItem container = (IFluidContainerItem) held.getItem();
        FluidStack simulated = container.drain(result.copy(), max, false);
        if (simulated == null || !inside.isFluidEqual(simulated)
                || simulated.amount < min
                || simulated.amount > max
                || simulated.amount > inside.amount)
            return null;
        int amount = simulated.amount;
        if (commit && (!matches(container.drain(result, amount, true), inside, amount)
                || !matches(fluidIn(result), inside, inside.amount - amount)))
            return null;
        return new Transfer(portion(inside, amount), result);
    }

    private static Transfer fill(ItemStack held, FluidStack offered, boolean commit) {
        if (held == null || held.stackSize <= 0 || offered == null || offered.getFluid() == null || offered.amount <= 0)
            return null;
        ItemStack result = one(held);
        if (!keepsOwn(held)) {
            ItemStack filled = FluidContainerRegistry.fillFluidContainer(offered.copy(), result);
            FluidStack inside = fluidIn(filled);
            if (inside == null || !offered.isFluidEqual(inside) || inside.amount <= 0 || inside.amount > offered.amount)
                return null;
            return new Transfer(inside, filled);
        }
        IFluidContainerItem container = (IFluidContainerItem) held.getItem();
        FluidStack before = fluidIn(held);
        if (before != null && (!offered.isFluidEqual(before) || before.amount < 0)) return null;
        int initial = before == null ? 0 : before.amount;
        int amount = container.fill(result.copy(), offered.copy(), false);
        if (amount <= 0 || amount > offered.amount || amount > Integer.MAX_VALUE - initial) return null;
        FluidStack moved = portion(offered, amount);
        if (commit && (container.fill(result, moved.copy(), true) != amount
                || !matches(fluidIn(result), moved, initial + amount)))
            return null;
        return new Transfer(moved, result);
    }

    private static int finish(EntityPlayer player, ItemStack held, Transfer transfer,
            Predicate<FluidStack> commitTank) {
        if (transfer == null || player.getHeldItem() != held) return 0;
        if (player.worldObj.isRemote) return transfer.fluid.amount;
        boolean replace = changes(player);
        int slot = player.inventory.currentItem;
        if (replace && held.stackSize > 1 && transfer.result != null) {
            slot = Drops.roomFor(player, transfer.result, -1);
            if (slot < 0) return 0;
        }
        if (!commitTank.test(transfer.fluid)) return 0;
        if (replace) {
            if (held.stackSize == 1) player.inventory.setInventorySlotContents(slot, transfer.result);
            else {
                held.stackSize--;
                if (transfer.result != null) Drops.restoreToSlot(player, slot, transfer.result);
            }
            NetworkUtils.afterBlockUse(player);
        }
        return transfer.fluid.amount;
    }

    public static int drainHeld(EntityPlayer player, Fluid fluid, int min, int max) {
        ItemStack held = player.getHeldItem();
        FluidStack inside = fluidIn(held);
        if (inside == null || inside.getFluid() != fluid || PlayerModeHelper.isSpectator(player)) return 0;
        return finish(player, held, drain(held, inside, min, max, changes(player)), ignored -> true);
    }

    public static int fillHeld(EntityPlayer player, Fluid fluid, int max) {
        ItemStack held = player.getHeldItem();
        if (fluid == null || PlayerModeHelper.isSpectator(player)) return 0;
        return finish(player, held, fill(held, new FluidStack(fluid, max), changes(player)), ignored -> true);
    }

    /** Preview on the client. On the server commit the tank before publishing the prepared item. */
    public static int exchange(EntityPlayer player, IFluidHandler handler, ForgeDirection side) {
        ItemStack held = player.getHeldItem();
        if (held == null || held.stackSize <= 0 || PlayerModeHelper.isSpectator(player)) return 0;
        FluidStack inside = fluidIn(held);
        if (inside != null && inside.amount > 0) {
            int room = handler.fill(side, inside.copy(), false);
            if (room <= 0 || room > inside.amount) return 0;
            Transfer transfer = drain(held, inside, 1, room, changes(player));
            return finish(player, held, transfer, fluid -> fillExact(handler, side, fluid));
        }
        Transfer transfer = fill(held, handler.drain(side, Integer.MAX_VALUE, false), changes(player));
        return finish(player, held, transfer, fluid -> drainExact(handler, side, fluid));
    }

    private static boolean fillExact(IFluidHandler handler, ForgeDirection side, FluidStack fluid) {
        int accepted = handler.fill(side, fluid.copy(), true);
        if (accepted == fluid.amount) return true;
        // Best effort for third-party tanks. Never drain more than the amount they accepted.
        if (accepted > 0 && accepted < fluid.amount) drainExact(handler, side, portion(fluid, accepted));
        return false;
    }

    /** Whether this call changes the inventory: on the server, outside creative mode, never for a spectator. */
    private static boolean changes(EntityPlayer player) {
        return !player.worldObj.isRemote && !player.capabilities.isCreativeMode
                && !PlayerModeHelper.isSpectator(player);
    }

    private static ItemStack one(ItemStack stack) {
        ItemStack one = stack.copy();
        one.stackSize = 1;
        return one;
    }
}
