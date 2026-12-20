package minefantasy.mf2.block.tileentity;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;

import minefantasy.mf2.api.crafting.GridRecipe;
import minefantasy.mf2.api.crafting.MFRecipeKeys;
import minefantasy.mf2.api.heating.Heatable;
import minefantasy.mf2.api.heating.IHotItem;
import minefantasy.mf2.api.helpers.SafeStacks;
import minefantasy.mf2.api.helpers.ToolHelper;
import minefantasy.mf2.api.recipe.CraftInventory;
import minefantasy.mf2.api.recipe.CraftPlan;
import minefantasy.mf2.api.rpg.Skill;
import minefantasy.mf2.api.rpg.SkillList;

/** The grid part of the anvil, carpenter and kitchen projects: what the grid pays, and paying it. */
final class GridProject {

    private GridProject() {}

    static final float ASSEMBLY_TIME = 25F;

    static float assemblyProgress(NBTTagCompound nbt) {
        float work = nbt.getFloat("progress");
        return work > 0 && work < ASSEMBLY_TIME ? work : 0F;
    }

    /** A late swing slows a hit but never undoes work. */
    static float hit(EntityPlayer player, float efficiency) {
        float swing = player.swingProgress;
        if (swing > 0 && swing <= 1F) efficiency *= 0.5F - swing;
        return Math.max(0.2F, efficiency);
    }

    /** Both engineering benches accept a spanner. Only the bomb press can work without a player. */
    static float assemble(TileEntityStation bench, EntityPlayer user, CraftPlan plan, float progress, float max,
            boolean press, int xp) {
        CraftInventory inventory = CraftInventory.of(bench);
        if (!plan.canApplySpilling(inventory)) return progress;
        if (press) {
            progress = max;
        } else {
            progress += hit(user, ToolHelper.getCrafterEfficiency(user.getHeldItem()));
            ToolHelper.wearCrafterTool(user);
            bench.getWorldObj().playSoundEffect(
                    bench.xCoord + 0.5,
                    bench.yCoord,
                    bench.zCoord + 0.5,
                    "minefantasy2:block.twistbolt",
                    0.25F,
                    1.0F);
        }
        bench.saveLater();
        if (progress < max) return progress;
        List<ItemStack> spill = new ArrayList<>();
        if (!plan.apply(inventory, spill)) return 0;
        drop(bench, spill);
        bench.getWorldObj()
                .playSoundEffect(bench.xCoord + 0.5, bench.yCoord, bench.zCoord + 0.5, "random.door_open", 0.35F, 0.5F);
        if (user != null) SkillList.engineering.addXP(user, xp);
        return 0;
    }

    /** Payment rebuilds the project, so use the skill and plan from before the grid changed. */
    static boolean finishBench(TileEntityStation bench, CraftPlan plan, Consumer<Boolean> suppressReset,
            ItemStack result, int output, EntityPlayer user, Skill skill) {
        if (!bench.payGrid(plan, suppressReset)) return false;
        ItemStack existing = bench.getStackInSlot(output);
        if (existing == null) {
            if (user != null && result.getMaxStackSize() == 1) {
                if (!result.hasTagCompound()) result.setTagCompound(new NBTTagCompound());
                result.getTagCompound().setString("MF_CraftedByName", user.getCommandSenderName());
            }
            bench.setInventorySlotContents(output, result);
        } else {
            int moved = Math.min(result.stackSize, SafeStacks.room(existing, result, bench.getInventoryStackLimit()));
            if (moved > 0) {
                existing.stackSize += moved;
                result.stackSize -= moved;
                bench.markDirty();
            }
            if (result.stackSize > 0) {
                StationReturns.drop(bench, result);
            }
        }
        if (skill != null && user != null) skill.addXP(user, (int) (plan.require(MFRecipeKeys.TIME, 0F) / 10F) + 1);
        return true;
    }

    /** A station working a project read from its grid. */
    interface Bench {

        /** The project the work is being done on; null without one. */
        CraftPlan currentProject();

        /** Reads the grid again and takes up the project it makes now. */
        void updateCraftingData();
    }

    /**
     * Before the last hit pays out: reads the grid again and tells whether it still makes the project the work was done
     * on. Changes to the grid between hits do not always refresh the project at once, so it may no longer match what
     * lies on the bench.
     */
    static boolean stillMakes(Bench bench) {
        CraftPlan worked = bench.currentProject();
        bench.updateCraftingData();
        return worked != null && worked.sameAs(bench.currentProject());
    }

    /**
     * Adds every filled grid slot, taking the amount the matched recipe owes there and giving back one container per
     * item. On the anvil a hot stack is described by the item it carries, so cooling does not change the project.
     */
    static CraftPlan.Builder addGrid(CraftPlan.Builder plan, IInventory inventory, int gridSlots, int[] amounts,
            boolean hot) {
        for (int slot = 0; slot < gridSlots; slot++) {
            ItemStack stack = inventory.getStackInSlot(slot);
            if (stack == null) {
                continue;
            }
            int amount = amounts != null && slot < amounts.length ? Math.max(1, amounts[slot]) : 1;
            ItemStack shown = hot ? carried(stack) : stack;
            plan.consume(slot, stack, amount, shown, other -> SafeStacks.sameKind(shown, hot ? carried(other) : other));
        }
        return plan;
    }

    /** Drops returned items that found no room on top of the station. */
    static void drop(TileEntity station, List<ItemStack> spill) {
        for (ItemStack stack : spill) StationReturns.drop(station, stack);
    }

    /** Pays the grid; returns without room are dropped by the station. False, with nothing changed, on a mismatch. */
    static boolean pay(CraftPlan plan, IInventory inventory, List<ItemStack> spill) {
        return plan.apply(CraftInventory.of(inventory), spill);
    }

    private static ItemStack carried(ItemStack stack) {
        if (stack.getItem() instanceof IHotItem) {
            ItemStack held = Heatable.getItem(stack);
            if (held != null) {
                return held;
            }
        }
        return stack;
    }

    /**
     * The requirements of a matched craft: the match's worked-out time, tiers and research, the recipe's tool and heat.
     */
    static CraftPlan.Builder require(CraftPlan.Builder plan, GridRecipe.Match match) {
        GridRecipe recipe = match.getRecipe();
        return require(
                plan,
                match.getTime(),
                recipe.getToolType(),
                match.getToolTier(),
                match.getStationTier(),
                match.getResearch(),
                recipe.outputHot());
    }

    /**
     * A repair has no recipe; it takes the defaults the managers always started from: 200 ticks with the station's tool
     * and no tiers.
     */
    static CraftPlan.Builder requireRepair(CraftPlan.Builder plan, String tool) {
        return require(plan, 200, tool, 0, 0, "", false);
    }

    private static CraftPlan.Builder require(CraftPlan.Builder plan, int time, String tool, int toolTier,
            int stationTier, String research, boolean hot) {
        return plan.require(MFRecipeKeys.TIME, (float) time).require(MFRecipeKeys.TOOL, tool)
                .require(MFRecipeKeys.TOOL_TIER, Math.max(-1, toolTier))
                .require(MFRecipeKeys.TIER, Math.max(-1, stationTier)).require(MFRecipeKeys.RESEARCH, research)
                .require(MFRecipeKeys.HOT_OUTPUT, hot);
    }
}
