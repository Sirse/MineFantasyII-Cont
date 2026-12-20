package minefantasy.mf2.block.tileentity;

import static minefantasy.mf2.block.tileentity.Stations.*;
import static minefantasy.mf2.gametest.Assert.*;
import static minefantasy.mf2.gametest.TestItems.*;
import static minefantasy.mf2.gametest.Ticks.tick;

import java.util.Arrays;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntityHopper;
import net.minecraftforge.common.util.FakePlayer;

import com.gtnewhorizons.horizonqa.api.GameTestHelper;
import com.gtnewhorizons.horizonqa.api.annotation.GameTest;
import com.gtnewhorizons.horizonqa.api.annotation.GameTestHolder;

import minefantasy.mf2.api.cooking.CookRecipe;
import minefantasy.mf2.api.crafting.GridRecipe;
import minefantasy.mf2.api.crafting.MFRecipes;
import minefantasy.mf2.api.crafting.refine.BloomRecipe;
import minefantasy.mf2.api.recipe.CheckResult;
import minefantasy.mf2.api.recipe.Input;
import minefantasy.mf2.api.recipe.ProcessRecipe;
import minefantasy.mf2.api.recipe.Usage;
import minefantasy.mf2.block.list.BlockListMF;
import minefantasy.mf2.gametest.Modders;
import minefantasy.mf2.item.list.ComponentListMF;

/**
 * Recipes driven through the real stations: what the inventory holds after a craft, a reload in the middle of the work,
 * a save loaded in the middle of the work, and returned containers with no room.
 */
@GameTestHolder("minefantasy2")
public class StationBoundaryTest {

    private static int size(ItemStack stack) {
        return stack == null ? 0 : stack.stackSize;
    }

    // region quern

    private static TileEntityQuern quern(ItemStack input, ItemStack pot, ItemStack output) {
        reload(tx -> {
            tx.add(MFRecipes.QUERN, id("quern", "flour"), ProcessRecipe.of(Input.of(seed), new ItemStack(flour)), 0);
            tx.add(
                    MFRecipes.QUERN,
                    id("quern", "pair"),
                    ProcessRecipe.of(Input.of(ore).amount(2), new ItemStack(bar)),
                    0);
        });
        TileEntityQuern quern = new TileEntityQuern();
        place(quern);
        quern.setInventorySlotContents(0, input);
        quern.setInventorySlotContents(1, pot);
        quern.setInventorySlotContents(2, output);
        return quern;
    }

    @GameTest
    public static void changingRecipesMidTurnCannotGrindTheReplacement(GameTestHelper helper) {
        Stations.begin(helper);
        try {
            TileEntityQuern mill = quern(new ItemStack(seed), new ItemStack(ComponentListMF.clay_pot, 2), null);
            FakePlayer user = Modders.fresh(helper, Modders.SMITH);
            assertTrue(mill.onUse(user));
            tick(mill, 21);
            mill.setInventorySlotContents(0, new ItemStack(ore, 2));
            mill.onUse(user);
            tick(mill, 4);
            assertNull(mill.getStackInSlot(2));
            assertEquals(2, size(mill.getStackInSlot(0)));
            assertEquals(2, size(mill.getStackInSlot(1)));
            tick(mill, 25);
            assertSame(bar, mill.getStackInSlot(2).getItem());
            assertNull(mill.getStackInSlot(0));
            assertEquals(1, size(mill.getStackInSlot(1)));
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest
    public static void savedQuarterTurnResumesOnceAndRejectsLatePots(GameTestHelper helper) {
        Stations.begin(helper);
        try {
            TileEntityQuern mill = quern(new ItemStack(seed, 3), null, null);
            FakePlayer user = Modders.fresh(helper, Modders.SMITH);
            mill.onUse(user);
            tick(mill, 24);
            mill.setInventorySlotContents(1, new ItemStack(ComponentListMF.clay_pot, 2));
            mill.updateEntity();
            assertNull(mill.getStackInSlot(2));
            net.minecraft.world.chunk.Chunk chunk = world().getChunkFromBlockCoords(mill.xCoord, mill.zCoord);
            chunk.isModified = false;
            mill.onUse(user);
            assertTrue(chunk.isModified);
            tick(mill, 12);
            NBTTagCompound saved = new NBTTagCompound();
            mill.writeToNBT(saved);
            TileEntityQuern restored = new TileEntityQuern();
            restored.readFromNBT(saved);
            world().setTileEntity(mill.xCoord, mill.yCoord, mill.zCoord, restored);
            chunk.isModified = false;
            tick(restored, 12);
            assertTrue(chunk.isModified);
            assertNull(restored.getStackInSlot(2));
            restored.updateEntity();
            assertEquals(1, size(restored.getStackInSlot(2)));
            tick(restored, 50);
            assertEquals(1, size(restored.getStackInSlot(2)));
            assertEquals(2, size(restored.getStackInSlot(0)));
            assertEquals(1, size(restored.getStackInSlot(1)));
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest
    public static void quernRejectsAnUnrelatedPot(GameTestHelper helper) {
        Stations.begin(helper);
        try {
            TileEntityQuern quern = quern(new ItemStack(seed), new ItemStack(pot), null);
            assertFalse(quern.inspectWork().isSuccess());
            assertFalse(quern.onRevolutionComplete());
            assertSame(seed, quern.getStackInSlot(0).getItem());
            assertSame(pot, quern.getStackInSlot(1).getItem());
            assertNull(quern.getStackInSlot(2));
            quern.setInventorySlotContents(1, new ItemStack(ComponentListMF.clay_pot));
            assertTrue(quern.onRevolutionComplete());
            assertFalse(quern.onRevolutionComplete());
            assertEquals(1, size(quern.getStackInSlot(2)));
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest
    public static void quernUsesOnePotPerGrindNotTheStack(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        try {
            TileEntityQuern quern = quern(new ItemStack(seed, 3), new ItemStack(ComponentListMF.clay_pot, 16), null);
            assertTrue(quern.onRevolutionComplete());
            assertEquals(2, size(quern.getStackInSlot(0)));
            assertEquals(15, size(quern.getStackInSlot(1)));
            assertEquals(1, size(quern.getStackInSlot(2)));
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest
    public static void quernTakesTheRecipeAmount(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        try {
            TileEntityQuern quern = quern(new ItemStack(ore, 3), new ItemStack(ComponentListMF.clay_pot, 4), null);
            assertTrue(quern.onRevolutionComplete());
            assertEquals(1, size(quern.getStackInSlot(0)));
            assertEquals(3, size(quern.getStackInSlot(1)));
            assertEquals(bar, quern.getStackInSlot(2).getItem());
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest
    public static void quernWithAFullOutputChangesNothing(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        try {
            TileEntityQuern quern = quern(
                    new ItemStack(seed, 3),
                    new ItemStack(ComponentListMF.clay_pot, 16),
                    new ItemStack(flour, 64));
            assertFalse(quern.onRevolutionComplete());
            assertEquals(3, size(quern.getStackInSlot(0)));
            assertEquals(16, size(quern.getStackInSlot(1)));
            assertEquals(64, size(quern.getStackInSlot(2)));
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest
    public static void quernWithoutAPotChangesNothing(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        try {
            TileEntityQuern quern = quern(new ItemStack(seed, 3), null, null);
            assertFalse(quern.onRevolutionComplete());
            assertEquals(3, size(quern.getStackInSlot(0)));
            assertNull(quern.getStackInSlot(2));
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    // endregion

    // region bloomery

    private static void bloomRecipe(ItemStack output) {
        reload(tx -> tx.add(MFRecipes.BLOOMERY, id("bloomery", "bar"), BloomRecipe.of(Input.of(ore), output), 0));
    }

    private static TileEntityBloomery litBloomery() {
        bloomRecipe(new ItemStack(bar));
        TileEntityBloomery bloomery = new TileEntityBloomery();
        place(bloomery);
        bloomery.setInventorySlotContents(0, new ItemStack(ore, 4));
        bloomery.setInventorySlotContents(1, new ItemStack(carbon, 1));
        assertTrue(
                "the bloomery needs the sky above it",
                world().canBlockSeeTheSky(bloomery.xCoord, bloomery.yCoord + 1, bloomery.zCoord));
        minefantasy.mf2.api.recipe.CheckResult check = bloomery.check(null);
        assertTrue("the bloomery refused the smelt: " + check.getReason(), check.isSuccess());
        assertTrue(bloomery.light(null));
        assertTrue(bloomery.isActive);
        return bloomery;
    }

    @GameTest
    public static void bloomeryChecksTheWholeBatchBeforeLighting(GameTestHelper helper) {
        Stations.begin(helper);
        try {
            reload(
                    tx -> tx.add(
                            MFRecipes.BLOOMERY,
                            id("bloomery", "limited"),
                            BloomRecipe.of(Input.of(metaBar), new ItemStack(blade)),
                            0));
            helper.setBlock(1, 1, 1, BlockListMF.bloomery);
            TileEntityBloomery furnace = helper.assertTileEntityPresent(TileEntityBloomery.class, 1, 1, 1);
            furnace.setInventorySlotContents(0, new ItemStack(metaBar, 2));
            furnace.setInventorySlotContents(1, new ItemStack(carbon));
            assertEquals(CheckResult.Reason.OUTPUT_FULL, furnace.check(null).getReason());
            assertFalse(furnace.light(null));
            assertFalse(furnace.isActive);
            assertEquals(2, size(furnace.getStackInSlot(0)));
            assertEquals(1, size(furnace.getStackInSlot(1)));
            furnace.decrStackSize(0, 1);
            assertTrue(furnace.light(null));
            furnace.progress = furnace.progressMax - 1;
            furnace.updateEntity();
            assertSame(blade, furnace.getStackInSlot(2).getItem());
            assertNull(furnace.getStackInSlot(0));
            assertNull(furnace.getStackInSlot(1));
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest
    public static void bloomeryRecoversFromCorruptTimersWithoutSpendingTheBatch(GameTestHelper helper) {
        Stations.begin(helper);
        try {
            TileEntityBloomery furnace = litBloomery();
            furnace.updateEntity();
            NBTTagCompound saved = new NBTTagCompound();
            furnace.writeToNBT(saved);
            for (float bad : new float[] { Float.NaN, Float.POSITIVE_INFINITY, -1F, 0F, 1F, 99999F }) {
                NBTTagCompound corrupt = (NBTTagCompound) saved.copy();
                corrupt.setFloat("ProgressMax", bad);
                furnace.readFromNBT(corrupt);
                furnace.updateEntity();
                assertFalse(furnace.isActive);
                assertEquals(0F, furnace.progress, 0F);
                if (bad != 0 && bad != 1) {
                    corrupt = (NBTTagCompound) saved.copy();
                    corrupt.setFloat("Progress", bad);
                    furnace.readFromNBT(corrupt);
                    furnace.updateEntity();
                    assertFalse(furnace.isActive);
                }
                assertEquals(4, size(furnace.getStackInSlot(0)));
                assertEquals(1, size(furnace.getStackInSlot(1)));
                assertNull(furnace.getStackInSlot(2));
                assertTrue(furnace.light(null));
            }
            furnace.readFromNBT(saved);
            furnace.updateEntity();
            assertEquals(2F, furnace.progress, 0F);
            furnace.progress = furnace.progressMax - 1;
            furnace.updateEntity();
            assertEquals(4, size(furnace.getStackInSlot(2)));
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest
    public static void bloomeryHopperOnlyTakesReturnedJarsAndBloom(GameTestHelper helper) {
        Stations.begin(helper);
        try {
            reload(tx -> {
                tx.add(
                        MFRecipes.BLOOMERY,
                        id("bloomery", "jar"),
                        BloomRecipe.of(Input.of(jar).usage(Usage.CONTAINER), new ItemStack(bar)),
                        0);
                tx.add(
                        MFRecipes.BLOOMERY,
                        id("bloomery", "empty"),
                        BloomRecipe.of(Input.of(emptyJar), new ItemStack(flour)),
                        0);
            });
            helper.setBlock(1, 2, 1, BlockListMF.bloomery);
            helper.setBlock(1, 1, 1, Blocks.hopper);
            TileEntityBloomery furnace = helper.assertTileEntityPresent(TileEntityBloomery.class, 1, 2, 1);
            TileEntityHopper hopper = helper.assertTileEntityPresent(TileEntityHopper.class, 1, 1, 1);
            furnace.setInventorySlotContents(0, new ItemStack(jar));
            furnace.setInventorySlotContents(1, new ItemStack(carbon));
            assertFalse(TileEntityHopper.func_145891_a(hopper));
            assertTrue(furnace.light(null));
            furnace.progress = furnace.progressMax - 1;
            furnace.updateEntity();
            assertSame(emptyJar, furnace.getStackInSlot(0).getItem());
            assertSame(bar, furnace.getStackInSlot(2).getItem());
            NBTTagCompound saved = new NBTTagCompound();
            furnace.writeToNBT(saved);
            furnace.readFromNBT(saved);
            assertFalse(furnace.canInsertItem(0, new ItemStack(emptyJar), 1));
            for (int i = 0; i < 5; i++) hopper.setInventorySlotContents(i, new ItemStack(Items.stick, 63));
            assertFalse(TileEntityHopper.func_145891_a(hopper));
            hopper.setInventorySlotContents(0, null);
            hopper.setInventorySlotContents(1, null);
            assertTrue(TileEntityHopper.func_145891_a(hopper));
            assertTrue(TileEntityHopper.func_145891_a(hopper));
            assertFalse(TileEntityHopper.func_145891_a(hopper));
            assertSame(emptyJar, hopper.getStackInSlot(0).getItem());
            assertSame(bar, hopper.getStackInSlot(1).getItem());
            furnace.setInventorySlotContents(0, new ItemStack(emptyJar));
            assertFalse(TileEntityHopper.func_145891_a(hopper));
            furnace.setInventorySlotContents(1, new ItemStack(carbon));
            assertTrue(furnace.light(null));
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest
    public static void bloomeryCancelsAndSyncsWhenTheBatchChanges(GameTestHelper helper) {
        Stations.begin(helper);
        try {
            TileEntityBloomery furnace = litBloomery();
            furnace.updateEntity();
            assertTrue(furnace.sent.getBoolean("isActive"));
            furnace.setInventorySlotContents(0, new ItemStack(ore, 3));
            net.minecraft.world.chunk.Chunk chunk = world().getChunkFromBlockCoords(furnace.xCoord, furnace.zCoord);
            chunk.isModified = false;
            furnace.updateEntity();
            assertFalse(furnace.isActive);
            assertFalse(furnace.sent.getBoolean("isActive"));
            assertTrue(chunk.isModified);
            assertNull(furnace.getStackInSlot(2));
            assertEquals(3, size(furnace.getStackInSlot(0)));
            assertEquals(1, size(furnace.getStackInSlot(1)));
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest
    public static void coveredBloomeryCannotFinishThroughDirectSmelting(GameTestHelper helper) {
        Stations.begin(helper);
        try {
            TileEntityBloomery furnace = litBloomery();
            int x = furnace.xCoord, y = furnace.yCoord + 2, z = furnace.zCoord;
            assertTrue(world().isAirBlock(x, y, z));
            world().setBlock(x, y, z, Blocks.stone);
            try {
                furnace.smeltItem();
                assertFalse(furnace.isActive);
                assertFalse(furnace.light(null));
                assertNull(furnace.getStackInSlot(2));
                assertEquals(4, size(furnace.getStackInSlot(0)));
                assertEquals(1, size(furnace.getStackInSlot(1)));
            } finally {
                world().setBlockToAir(x, y, z);
            }
            assertTrue(furnace.light(null));
            furnace.progress = furnace.progressMax - 1;
            furnace.updateEntity();
            furnace.smeltItem();
            assertEquals(4, size(furnace.getStackInSlot(2)));
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest
    public static void bloomerySmeltsTheWholeStackWithExactCarbon(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        try {
            TileEntityBloomery bloomery = litBloomery();
            bloomery.smeltItem();
            assertNull(bloomery.getStackInSlot(0));
            assertNull(bloomery.getStackInSlot(1));
            assertEquals(bar, bloomery.getStackInSlot(2).getItem());
            assertEquals(4, size(bloomery.getStackInSlot(2)));
            assertFalse(bloomery.isActive);
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest
    public static void reloadMidSmeltPutsTheFireOutAndKeepsTheItems(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        try {
            TileEntityBloomery bloomery = litBloomery();
            bloomRecipe(new ItemStack(flour));
            bloomery.smeltItem();
            assertEquals(4, size(bloomery.getStackInSlot(0)));
            assertEquals(1, size(bloomery.getStackInSlot(1)));
            assertNull(bloomery.getStackInSlot(2));
            assertFalse(bloomery.isActive);
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest
    public static void savedSmeltFinishesAfterLoading(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        try {
            TileEntityBloomery bloomery = litBloomery();
            NBTTagCompound nbt = new NBTTagCompound();
            bloomery.writeToNBT(nbt);

            TileEntityBloomery loaded = new TileEntityBloomery();
            loaded.readFromNBT(nbt);
            place(loaded);
            assertTrue(loaded.isActive);
            loaded.smeltItem();
            assertEquals(4, size(loaded.getStackInSlot(2)));
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest
    public static void smeltFromAnOldSaveRestarts(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        try {
            TileEntityBloomery bloomery = litBloomery();
            NBTTagCompound nbt = new NBTTagCompound();
            bloomery.writeToNBT(nbt);
            nbt.removeTag("RecipeFormat");
            nbt.removeTag("Project");

            TileEntityBloomery loaded = new TileEntityBloomery();
            loaded.readFromNBT(nbt);
            assertFalse(loaded.isActive);
            assertEquals(4, size(loaded.getStackInSlot(0)));
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    // endregion

    // region big furnace

    private static TileEntityBigFurnace furnace(ItemStack input) throws Exception {
        reload(
                tx -> tx.add(
                        MFRecipes.BIG_FURNACE,
                        id("big_furnace", "jars"),
                        ProcessRecipe.of(Input.of(jar).amount(2).usage(Usage.CONTAINER), new ItemStack(bar)),
                        0));
        TileEntityBigFurnace furnace = new TileEntityBigFurnace();
        place(furnace);
        furnace.built = true;
        furnace.setInventorySlotContents(0, input);
        return furnace;
    }

    private static void smelt(TileEntityBigFurnace furnace) throws Exception {
        Object plan = furnace.planFor(0, 4);
        assertTrue("the furnace found nothing to smelt", plan != null);
        // The same path updateEntity takes once the heat is up
        java.util.List<ItemStack> spill = new java.util.ArrayList<>();
        ((minefantasy.mf2.api.recipe.CraftPlan) plan)
                .apply(minefantasy.mf2.api.recipe.CraftInventory.of(furnace), spill);
        for (ItemStack stack : spill) {
            InventorySlots.drop(furnace.getWorldObj(), furnace.xCoord, furnace.yCoord, furnace.zCoord, stack);
        }
    }

    @GameTest
    public static void furnaceReturnsContainersIntoTheEmptiedSlot(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        try {
            TileEntityBigFurnace furnace = furnace(new ItemStack(jar, 2));
            smelt(furnace);
            assertEquals(emptyJar, furnace.getStackInSlot(0).getItem());
            assertEquals(2, size(furnace.getStackInSlot(0)));
            assertEquals(bar, furnace.getStackInSlot(4).getItem());
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest
    public static void furnaceDropsContainersWithoutRoomInsteadOfStalling(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        try {
            TileEntityBigFurnace furnace = furnace(new ItemStack(jar, 3));
            smelt(furnace);
            assertEquals(1, size(furnace.getStackInSlot(0)));
            assertEquals(bar, furnace.getStackInSlot(4).getItem());
            assertEquals(2, dropped(emptyJar));
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    // endregion

    // region carpenter

    private static void carpenterRecipe(int time) {
        reload(
                tx -> tx.add(
                        MFRecipes.CARPENTER,
                        id("carpenter", "jar_bar"),
                        GridRecipe.shapeless(
                                GridRecipe.Grid.BENCH,
                                new Object[] { new ItemStack(jar) },
                                null,
                                new ItemStack(bar)).time(time).build(),
                        0));
    }

    private static TileEntityCarpenterMF carpenter(int time) {
        carpenterRecipe(time);
        TileEntityCarpenterMF bench = new TileEntityCarpenterMF();
        place(bench);
        bench.setInventorySlotContents(0, new ItemStack(jar, 4));
        bench.updateCraftingData();
        return bench;
    }

    /** The end of the last hit: the bench re-reads its grid and pays out, as tryCraft does at full progress. */
    private static void finish(TileEntityCarpenterMF bench) throws Exception {
        bench.progress = bench.progressMax;
        bench.craftItem(null);
    }

    private static int output(TileEntityCarpenterMF bench) {
        return bench.getSizeInventory() - 5;
    }

    @GameTest
    public static void carpenterDropsContainersWhenReturnSlotsAreFull(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        try {
            TileEntityCarpenterMF bench = carpenter(1);
            for (int slot = output(bench) + 1; slot < bench.getSizeInventory(); slot++) {
                bench.setInventorySlotContents(slot, new ItemStack(junk, 64));
            }
            bench.updateCraftingData();
            finish(bench);
            assertEquals(bar, bench.getStackInSlot(output(bench)).getItem());
            assertEquals(3, size(bench.getStackInSlot(0)));
            assertEquals(1, dropped(emptyJar));
            assertEquals(64, size(bench.getStackInSlot(bench.getSizeInventory() - 1)));
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest
    public static void carpenterReturnsTheContainerToTheSlotItEmptied(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        try {
            carpenterRecipe(1);
            TileEntityCarpenterMF bench = new TileEntityCarpenterMF();
            place(bench);
            bench.setInventorySlotContents(0, new ItemStack(jar, 1));
            bench.updateCraftingData();
            finish(bench);
            assertEquals(emptyJar, bench.getStackInSlot(0).getItem());
            assertEquals(0, dropped(emptyJar));
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest
    public static void reloadChangingTheTimeRestartsTheWork(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        try {
            TileEntityCarpenterMF bench = carpenter(100);
            bench.progress = 10;
            carpenterRecipe(200);
            bench.updateCraftingData();
            assertEquals(0F, bench.progress, 0F);
            assertEquals(4, size(bench.getStackInSlot(0)));
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest
    public static void savedWorkSurvivesLoadingUnlessTheRecipeChanged(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        try {
            TileEntityCarpenterMF bench = carpenter(100);
            bench.progress = 10;
            float progress = bench.progress;
            NBTTagCompound nbt = new NBTTagCompound();
            bench.writeToNBT(nbt);

            TileEntityCarpenterMF same = new TileEntityCarpenterMF();
            same.readFromNBT(nbt);
            place(same);
            same.updateCraftingData();
            assertEquals(progress, same.progress, 0F);

            carpenterRecipe(200);
            TileEntityCarpenterMF changed = new TileEntityCarpenterMF();
            changed.readFromNBT(nbt);
            place(changed);
            changed.updateCraftingData();
            assertEquals(0F, changed.progress, 0F);
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    // endregion

    // region tanning rack

    private static void tanningRecipe(float time) {
        reload(
                tx -> tx.add(
                        MFRecipes.TANNING,
                        id("tanning", "jars"),
                        ProcessRecipe.of(
                                Input.of(jar).amount(2).usage(Usage.CONTAINER),
                                new ItemStack(bar),
                                minefantasy.mf2.api.recipe.RecipeMetadata.builder()
                                        .put(minefantasy.mf2.api.crafting.MFRecipeKeys.TIME, time).build()),
                        0));
    }

    private static TileEntityTanningRack rack() {
        TileEntityTanningRack rack = new TileEntityTanningRack();
        place(rack);
        rack.setInventorySlotContents(0, new ItemStack(jar, 2));
        rack.updateRecipe();
        return rack;
    }

    private static Object currentPlan(TileEntityTanningRack rack) throws Exception {
        return rack.currentPlan();
    }

    @GameTest
    public static void rackPaysTheRecipeAmountAndDropsTheContainers(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        try {
            tanningRecipe(10F);
            TileEntityTanningRack rack = rack();
            Object plan = currentPlan(rack);
            assertTrue(plan != null);
            rack.finish((minefantasy.mf2.api.recipe.CraftPlan) plan);
            assertEquals(bar, rack.getStackInSlot(0).getItem());
            assertEquals(1, size(rack.getStackInSlot(0)));
            assertEquals(2, dropped(emptyJar));
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest
    public static void rackRestartsWhenAReloadChangesTheRecipe(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        try {
            tanningRecipe(10F);
            TileEntityTanningRack rack = rack();
            rack.progress = 5;
            tanningRecipe(20F);
            assertNull(currentPlan(rack));
            assertEquals(0F, rack.progress, 0F);
            assertEquals(2, size(rack.getStackInSlot(0)));
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest
    public static void rackWorkSurvivesSaving(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        try {
            tanningRecipe(10F);
            TileEntityTanningRack rack = rack();
            NBTTagCompound nbt = new NBTTagCompound();
            rack.writeToNBT(nbt);
            TileEntityTanningRack loaded = new TileEntityTanningRack();
            loaded.readFromNBT(nbt);
            place(loaded);
            assertTrue(currentPlan(loaded) != null);
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    // endregion

    // region crucible

    @GameTest
    public static void crucibleReturnsContainersToTheSlotTheyEmptied(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        try {
            reload(
                    tx -> tx.add(
                            MFRecipes.ALLOY,
                            id("alloy", "jar"),
                            new minefantasy.mf2.api.refine.Alloy(
                                    new ItemStack(bar),
                                    0,
                                    Arrays.asList(new ItemStack(jar))),
                            0));
            TileEntityCrucible crucible = new TileEntityCrucible();
            place(crucible);
            crucible.setInventorySlotContents(0, new ItemStack(jar, 1));
            crucible.updateCachedRecipe();
            helper.setBlock(1, 0, 1, net.minecraft.init.Blocks.lava);
            crucible.temperature = 500;
            crucible.smeltItem();
            assertEquals(bar, crucible.getStackInSlot(9).getItem());
            assertEquals(emptyJar, crucible.getStackInSlot(0).getItem());
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    // endregion

    // region review fixes: products larger than the station's slot limit, cooking after a reload

    @GameTest
    public static void rackLeavesAProductLargerThanItsSlotLimit(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        try {
            // A medium hide gives three leather: the rack's one-item slot limit is for hands and hoppers only
            reload(
                    tx -> tx.add(
                            MFRecipes.TANNING,
                            id("tanning", "hide"),
                            ProcessRecipe.of(Input.of(seed), new ItemStack(flour, 3)),
                            0));
            TileEntityTanningRack rack = place(new TileEntityTanningRack());
            rack.setInventorySlotContents(0, new ItemStack(seed));
            rack.updateRecipe();
            Object plan = currentPlan(rack);
            assertNotNull("the rack found no work", plan);
            rack.finish((minefantasy.mf2.api.recipe.CraftPlan) plan);
            assertEquals(flour, rack.getStackInSlot(0).getItem());
            assertEquals(3, size(rack.getStackInSlot(0)));
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    private static void cookingRecipe(ItemStack output, int time) {
        reload(
                tx -> tx.add(
                        MFRecipes.COOKING,
                        id("cooking", "seed"),
                        CookRecipe.builder(Input.of(seed), output).temperature(100, 500).time(time)
                                .burnt(new ItemStack(junk)).build(),
                        0));
    }

    /** A spit with a seed cooking on it. */
    private static TileEntityRoast spit() {
        TileEntityRoast spit = place(new TileEntityRoast());
        spit.setInventorySlotContents(0, new ItemStack(seed));
        spit.updateRecipe();
        return spit;
    }

    private static void cook(TileEntityRoast spit, int temperature) throws Exception {
        spit.cook(temperature);
    }

    @GameTest
    public static void cookingHeatBoundariesAndDisabledOverheatPreserveFood(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        boolean overheat = TileEntityRoast.enableOverheat;
        try {
            TileEntityRoast.enableOverheat = true;
            cookingRecipe(new ItemStack(flour), 100);
            TileEntityRoast roast = spit();
            // At the bottom of the range nothing cooks, just above it cooking starts
            cook(roast, 100);
            assertEquals(0F, roast.progress, 0F);
            cook(roast, 101);
            float started = roast.progress;
            assertTrue("cooking did not start above the lowest heat", started > 0F);
            // At the top of the range the food cooks on and is not burnt
            cook(roast, 500);
            assertSame(seed, roast.getStackInSlot(0).getItem());
            float top = roast.progress;
            assertTrue("the food did not cook on at the highest heat", top > started);
            // Past it, with overheating off, it still cooks and is still not burnt
            TileEntityRoast.enableOverheat = false;
            cook(roast, 501);
            assertSame(seed, roast.getStackInSlot(0).getItem());
            assertTrue("the food did not cook on with overheating off", roast.progress > top);
            TileEntityRoast.enableOverheat = true;
            cook(roast, 501);
            assertSame(junk, roast.getStackInSlot(0).getItem());
        } finally {
            TileEntityRoast.enableOverheat = overheat;
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest
    public static void hotSpitWithNothingToCookStaysIdle(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        try {
            TileEntityRoast spit = place(new TileEntityRoast());
            spit.setInventorySlotContents(0, new ItemStack(junk));
            spit.updateRecipe();
            // A recipe lookup restarting the work would zero this
            spit.progress = 5;
            cook(spit, 200);
            assertEquals("food nothing cooks restarts every step", 5F, spit.progress, 0F);
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest
    public static void spitLeavesAProductLargerThanItsSlotLimit(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        try {
            cookingRecipe(new ItemStack(flour, 2), 10);
            TileEntityRoast spit = spit();
            spit.progress = 10;
            cook(spit, 200);
            assertEquals(flour, spit.getStackInSlot(0).getItem());
            assertEquals(2, size(spit.getStackInSlot(0)));
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest
    public static void spitDoesNotFinishARecipeAReloadRemoved(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        try {
            cookingRecipe(new ItemStack(flour), 10);
            TileEntityRoast spit = spit();
            spit.progress = 10;
            reload(tx -> {});
            cook(spit, 200);
            assertEquals("the food stays raw", seed, spit.getStackInSlot(0).getItem());
            // Nor does it burn by the removed recipe
            cook(spit, 900);
            assertEquals(seed, spit.getStackInSlot(0).getItem());
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest
    public static void spitRestartsOnARecipeAReloadReplaced(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        try {
            cookingRecipe(new ItemStack(flour), 10);
            TileEntityRoast spit = spit();
            spit.progress = 10;
            cookingRecipe(new ItemStack(bar), 10);
            cook(spit, 200);
            assertEquals("the old result is not paid out", seed, spit.getStackInSlot(0).getItem());
            assertEquals(0F, spit.progress, 0F);
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest
    public static void savedCookingRestartsWhenTheTimeChanged(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        try {
            cookingRecipe(new ItemStack(flour), 100);
            TileEntityRoast spit = spit();
            spit.progress = 50;
            NBTTagCompound nbt = new NBTTagCompound();
            spit.writeToNBT(nbt);

            TileEntityRoast same = place(new TileEntityRoast());
            same.readFromNBT(nbt);
            same.restoreRecipe();
            cook(same, 200);
            assertEquals("unchanged terms keep the progress", 52F, same.progress, 0.01F);

            cookingRecipe(new ItemStack(flour), 10);
            TileEntityRoast changed = place(new TileEntityRoast());
            changed.readFromNBT(nbt);
            changed.restoreRecipe();
            cook(changed, 200);
            assertEquals("a changed time starts over", 0F, changed.progress, 0F);
            assertEquals(seed, changed.getStackInSlot(0).getItem());
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    // endregion
}
