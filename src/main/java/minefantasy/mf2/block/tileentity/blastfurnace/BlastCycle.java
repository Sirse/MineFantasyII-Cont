package minefantasy.mf2.block.tileentity.blastfurnace;

import static minefantasy.mf2.block.tileentity.blastfurnace.TileEntityBlastFH.maxFurnaceHeight;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;

import minefantasy.mf2.api.recipe.CraftInventory;
import minefantasy.mf2.api.recipe.CraftPlan;
import minefantasy.mf2.api.recipe.RunningCraft;
import minefantasy.mf2.block.tileentity.StationReturns;

/** A blast belongs to the contiguous chambers and recipes present when heating began. */
final class BlastCycle {

    private final TileEntityBlastFH heater;
    private final Map<Integer, RunningCraft> chambers = new HashMap<>();

    BlastCycle(TileEntityBlastFH heater) {
        this.heater = heater;
    }

    boolean isEmpty() {
        return chambers.isEmpty();
    }

    void clear() {
        chambers.clear();
    }

    /** Walk from the hearth upward. A gap or another heater ends this furnace. */
    private int visitChambers(BiConsumer<Integer, TileEntityBlastFC> visit) {
        int top = 0;
        for (int height = 1; height <= maxFurnaceHeight; height++) {
            int y = heater.yCoord + height;
            if (y >= heater.getWorldObj().getHeight()) break;
            TileEntity tile = heater.getWorldObj().getTileEntity(heater.xCoord, y, heater.zCoord);
            if (!(tile instanceof TileEntityBlastFC) || tile instanceof TileEntityBlastFH) break;
            visit.accept(height, (TileEntityBlastFC) tile);
            top = height;
        }
        return top;
    }

    void start() {
        clear();
        visitChambers((height, shaft) -> {
            CraftPlan plan = shaft.readyPlan();
            if (plan == null) return;
            RunningCraft craft = new RunningCraft();
            craft.start(plan);
            chambers.put(height, craft);
        });
    }

    /** Returns true when a chamber has left the running cycle. Late additions wait for the next one. */
    boolean retainReady() {
        int before = chambers.size();
        int top = visitChambers((height, shaft) -> {
            RunningCraft craft = chambers.get(height);
            if (craft != null && !craft.holds(shaft.readyPlan())) chambers.remove(height);
        });
        chambers.keySet().removeIf(height -> height > top);
        return before != chambers.size();
    }

    void finish() {
        visitChambers((height, shaft) -> {
            ItemStack result = getSmeltedResult(shaft, height);
            if (result != null) heater.dropItem(result);
        });
        clear();
    }

    private ItemStack getSmeltedResult(TileEntityBlastFC shaft, int y) {
        RunningCraft craft = chambers.get(y);
        if (craft == null) return null;
        CraftPlan plan = shaft.readyPlan();
        if (!craft.holds(plan)) return null;
        List<ItemStack> spill = new ArrayList<>();
        if (!plan.apply(CraftInventory.of(shaft), spill)) return null;
        if (shaft.shouldRemoveCarbon()) shaft.decrStackSize(0, 1);
        // Only the metal goes to the crucible or through the Hardcore Ingots reduction.
        for (ItemStack returned : spill) StationReturns.drop(heater, returned);
        return plan.getProduct();
    }

    void write(NBTTagCompound nbt) {
        NBTTagCompound entries = new NBTTagCompound();
        chambers.forEach((height, craft) -> {
            NBTTagCompound saved = new NBTTagCompound();
            craft.write(saved);
            entries.setTag(height.toString(), saved);
        });
        nbt.setTag("BlastCycle", entries);
    }

    void read(NBTTagCompound nbt) {
        chambers.clear();
        NBTTagCompound entries = nbt.getCompoundTag("BlastCycle");
        for (int y = 1; y <= maxFurnaceHeight; y++) {
            String key = Integer.toString(y);
            if (!entries.hasKey(key)) continue;
            RunningCraft craft = new RunningCraft();
            craft.read(entries.getCompoundTag(key));
            if (craft.isRunning()) chambers.put(y, craft);
        }
    }
}
