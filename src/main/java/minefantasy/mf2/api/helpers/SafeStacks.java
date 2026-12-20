package minefantasy.mf2.api.helpers;

import net.minecraft.item.ItemStack;

/** Stacks the mod did not make itself, brought within what an item can be. */
public final class SafeStacks {

    private SafeStacks() {}

    /** Exact stack identity, ignoring only count. Recipe wildcards do not apply to storage. */
    public static boolean sameKind(ItemStack a, ItemStack b) {
        return a != null && b != null
                && a.getItem() != null
                && a.isItemEqual(b)
                && ItemStack.areItemStackTagsEqual(a, b);
    }

    /** Number of incoming items a single inventory slot can accept. */
    public static int room(ItemStack existing, ItemStack incoming, int limit) {
        if (incoming == null || incoming.getItem() == null || incoming.stackSize <= 0) return 0;
        if (existing == null) return Math.min(limit, incoming.getMaxStackSize());
        if (!sameKind(existing, incoming)) return 0;
        return Math.max(0, Math.min(limit, existing.getMaxStackSize()) - existing.stackSize);
    }

    /**
     * A stack read from a tag the mod may not have written: nothing when it is empty or negative, at most a full stack.
     */
    public static ItemStack withinAStack(ItemStack stack) {
        if (stack == null || stack.getItem() == null || stack.stackSize <= 0) {
            return null;
        }
        stack.stackSize = Math.max(1, Math.min(stack.stackSize, stack.getMaxStackSize()));
        return stack;
    }

    /** Isolate one unit before passing it to an item hook. */
    public static ItemStack single(ItemStack stack) {
        if (stack == null || stack.getItem() == null || stack.stackSize <= 0) return null;
        ItemStack unit = stack.copy();
        unit.stackSize = 1;
        return unit;
    }

    /**
     * The container one used item leaves behind, as a stack of its own. Another mod's item may return null, an empty or
     * oversized stack, or a stack it keeps and hands out again; whatever it does, one used item gives back one
     * container the caller owns.
     */
    public static ItemStack containerOf(ItemStack used) {
        ItemStack single = single(used);
        if (single == null) return null;
        // The item may leave a container only in some states; it says so here, not by what getContainerItem returns
        if (!single.getItem().hasContainerItem(single)) {
            return null;
        }
        ItemStack container = single.getItem().getContainerItem(single);
        if (container == null || container.getItem() == null) {
            return null;
        }
        container = container.copy();
        container.stackSize = 1;
        return container;
    }
}
