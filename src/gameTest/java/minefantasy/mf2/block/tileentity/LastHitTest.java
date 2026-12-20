package minefantasy.mf2.block.tileentity;

import static minefantasy.mf2.block.tileentity.Stations.*;
import static minefantasy.mf2.gametest.Assert.*;
import static minefantasy.mf2.gametest.TestItems.*;

import java.util.function.Consumer;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.common.util.FakePlayer;

import com.gtnewhorizons.horizonqa.api.GameTestHelper;
import com.gtnewhorizons.horizonqa.api.annotation.GameTest;
import com.gtnewhorizons.horizonqa.api.annotation.GameTestHolder;

import minefantasy.mf2.api.crafting.GridRecipe;
import minefantasy.mf2.api.crafting.MFRecipes;
import minefantasy.mf2.api.recipe.CraftPlan;
import minefantasy.mf2.api.rpg.SkillList;
import minefantasy.mf2.block.list.BlockListMF;
import minefantasy.mf2.gametest.Modders;

/**
 * The work on a bench takes many hits; between the first and the last a hopper, another player or a script can change
 * what lies on it. The last hit pays out only for what is there then: no result of the old project, and no input taken
 * for a craft that does not happen.
 */
@GameTestHolder("minefantasy2")
public class LastHitTest {

    private LastHitTest() {}

    private static int size(ItemStack stack) {
        return stack == null ? 0 : stack.stackSize;
    }

    private static void recipe() {
        reload(
                tx -> tx.add(
                        MFRecipes.CARPENTER,
                        id("carpenter", "jar_bar"),
                        GridRecipe.shapeless(
                                GridRecipe.Grid.BENCH,
                                new Object[] { new ItemStack(jar) },
                                null,
                                new ItemStack(bar)).time(10).build(),
                        0));
    }

    private static int output(TileEntityCarpenterMF bench) {
        return bench.getSizeInventory() - 5;
    }

    /** A bench midway through turning a jar into a bar; the change happens, then the last hit lands. */
    private static TileEntityCarpenterMF lastHitAfter(Consumer<TileEntityCarpenterMF> change) throws Exception {
        recipe();
        TileEntityCarpenterMF bench = new TileEntityCarpenterMF();
        place(bench);
        bench.setInventorySlotContents(0, new ItemStack(jar, 2));
        bench.updateCraftingData();
        assertTrue("the bench did not take up the work", bench.hasProject());
        bench.progress = bench.progressMax - 0.01F;
        change.accept(bench);
        bench.progress = bench.progressMax;
        bench.craftItem(null);
        return bench;
    }

    private static void handsRecipes() {
        reload(tx -> {
            tx.add(
                    MFRecipes.CARPENTER,
                    id("carpenter", "signed"),
                    GridRecipe
                            .shapeless(
                                    GridRecipe.Grid.BENCH,
                                    new Object[] { new ItemStack(junk) },
                                    null,
                                    new ItemStack(Items.wooden_sword))
                            .tool("hands", 0).time(2).skill(SkillList.construction).build(),
                    0);
            tx.add(
                    MFRecipes.KITCHEN,
                    id("kitchen", "signed"),
                    GridRecipe
                            .shapeless(
                                    GridRecipe.Grid.BENCH,
                                    new Object[] { new ItemStack(seed) },
                                    null,
                                    new ItemStack(Items.mushroom_stew))
                            .tool("hands", 0).time(2).dirtyAmount(3F).skill(SkillList.provisioning).build(),
                    0);
        });
    }

    private static void checkAuthor(TileEntityStation bench, FakePlayer last) {
        ItemStack result = bench.getStackInSlot(bench.getSizeInventory() - 5);
        assertNotNull(result);
        assertEquals(last.getCommandSenderName(), result.getTagCompound().getString("MF_CraftedByName"));
        assertNull(bench.getStackInSlot(0));
    }

    @GameTest
    public static void theFinishingPlayerSignsAndEarnsTheWork(GameTestHelper helper) {
        Stations.begin(helper);
        try {
            handsRecipes();
            FakePlayer first = Modders.fresh(helper, Modders.SMITH);
            FakePlayer last = Modders.fresh(helper, Modders.NOVICE);
            helper.setBlock(1, 1, 1, BlockListMF.carpenter);
            TileEntityCarpenterMF wood = helper.assertTileEntityPresent(TileEntityCarpenterMF.class, 1, 1, 1);
            wood.setInventorySlotContents(0, new ItemStack(junk));
            wood.updateCraftingData();
            Chunk chunk = helper.getWorld().getChunkFromBlockCoords(wood.xCoord, wood.zCoord);
            chunk.isModified = false;
            wood.tryCraft(first);
            assertTrue(chunk.isModified && wood.progress > 0);
            wood.tryCraft(last);
            checkAuthor(wood, last);
            assertTrue(SkillList.construction.getXP(last)[0] > 0);
            helper.setBlock(2, 1, 1, BlockListMF.kitchenBench);
            TileEntityKitchenBench food = helper.assertTileEntityPresent(TileEntityKitchenBench.class, 2, 1, 1);
            food.setInventorySlotContents(0, new ItemStack(seed));
            food.updateCraftingData();
            Chunk kitchen = helper.getWorld().getChunkFromBlockCoords(food.xCoord, food.zCoord);
            kitchen.isModified = false;
            food.interact(first);
            assertTrue(kitchen.isModified && food.progress > 0);
            food.interact(last);
            checkAuthor(food, last);
            assertTrue(food.dirtyProgress > 0);
            assertTrue(SkillList.provisioning.getXP(last)[0] > 0);
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest
    public static void rejectedPaymentGivesNoSkillOrMess(GameTestHelper helper) {
        Stations.begin(helper);
        try {
            handsRecipes();
            FakePlayer user = Modders.fresh(helper, Modders.SMITH);
            // Change the real input after stillMakes has rebuilt the plan, just before it is charged.
            TileEntityCarpenterMF wood = place(new TileEntityCarpenterMF() {

                int reads;

                @Override
                public CraftPlan currentProject() {
                    if (++reads == 2) slots()[0] = new ItemStack(ore);
                    return super.currentProject();
                }
            });
            wood.setInventorySlotContents(0, new ItemStack(junk));
            wood.updateCraftingData();
            wood.progress = wood.progressMax - 0.1F;
            wood.tryCraft(user);
            assertSame(ore, wood.getStackInSlot(0).getItem());
            assertNull(wood.getStackInSlot(output(wood)));
            assertEquals(0, SkillList.construction.getXP(user)[0]);
            TileEntityKitchenBench food = place(new TileEntityKitchenBench() {

                int reads;

                @Override
                public CraftPlan currentProject() {
                    if (++reads == 2) slots()[0] = new ItemStack(ore);
                    return super.currentProject();
                }
            });
            food.setInventorySlotContents(0, new ItemStack(seed));
            food.updateCraftingData();
            food.progress = food.progressMax - 0.1F;
            food.interact(user);
            assertSame(ore, food.getStackInSlot(0).getItem());
            assertNull(food.getStackInSlot(food.getSizeInventory() - 5));
            assertEquals(0, SkillList.provisioning.getXP(user)[0]);
            assertEquals(0F, food.dirtyProgress, 0F);
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest
    public static void aSwappedInputGetsNoResultAndIsNotTaken(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        try {
            TileEntityCarpenterMF bench = lastHitAfter(b -> b.setInventorySlotContents(0, new ItemStack(junk, 2)));
            assertNull("the old project paid out", bench.getStackInSlot(output(bench)));
            assertEquals("the swapped-in items were taken", 2, size(bench.getStackInSlot(0)));
            assertEquals(junk, bench.getStackInSlot(0).getItem());
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest
    public static void aFilledOutputGetsNoResultAndKeepsTheInput(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        try {
            TileEntityCarpenterMF bench = lastHitAfter(
                    b -> b.setInventorySlotContents(output(b), new ItemStack(junk, 64)));
            assertEquals("the result pushed into a full output", junk, bench.getStackInSlot(output(bench)).getItem());
            assertEquals(64, size(bench.getStackInSlot(output(bench))));
            assertEquals("the input was paid for nothing", 2, size(bench.getStackInSlot(0)));
            assertEquals(0, dropped(bar));
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest
    public static void aRecipeRemovedBeforeTheLastHitIsNotMade(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        try {
            TileEntityCarpenterMF bench = lastHitAfter(b -> reload(tx -> {}));
            assertNull("a removed recipe was made", bench.getStackInSlot(output(bench)));
            assertEquals("the input was paid for a removed recipe", 2, size(bench.getStackInSlot(0)));
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest
    public static void anInputTakenAwayLeavesNoResult(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        try {
            TileEntityCarpenterMF bench = lastHitAfter(b -> b.setInventorySlotContents(0, null));
            assertNull("a result came out of an empty bench", bench.getStackInSlot(output(bench)));
        } finally {
            Stations.end();
        }
        helper.succeed();
    }
}
