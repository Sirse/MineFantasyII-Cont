package minefantasy.mf2.block.tileentity;

import static minefantasy.mf2.block.tileentity.Stations.*;
import static minefantasy.mf2.gametest.Assert.*;
import static minefantasy.mf2.gametest.TestItems.*;

import net.minecraft.item.ItemStack;
import net.minecraftforge.common.util.FakePlayer;

import com.gtnewhorizons.horizonqa.api.GameTestHelper;
import com.gtnewhorizons.horizonqa.api.Weather;
import com.gtnewhorizons.horizonqa.api.annotation.GameTest;
import com.gtnewhorizons.horizonqa.api.annotation.GameTestHolder;

import minefantasy.mf2.api.cooking.CookRecipe;
import minefantasy.mf2.api.crafting.GridRecipe;
import minefantasy.mf2.api.crafting.MFRecipes;
import minefantasy.mf2.api.crafting.MineFantasyFuels;
import minefantasy.mf2.api.heating.Heatable;
import minefantasy.mf2.api.recipe.Input;
import minefantasy.mf2.api.recipe.ProcessRecipe;
import minefantasy.mf2.api.recipe.RecipeRegistrationException;
import minefantasy.mf2.api.recipe.Usage;
import minefantasy.mf2.block.list.BlockListMF;
import minefantasy.mf2.block.tileentity.blastfurnace.TileEntityBlastFC;
import minefantasy.mf2.block.tileentity.blastfurnace.TileEntityBlastFH;
import minefantasy.mf2.config.ConfigHardcore;
import minefantasy.mf2.gametest.Modders;
import minefantasy.mf2.gametest.Overrides;
import minefantasy.mf2.item.list.ComponentListMF;
import minefantasy.mf2.item.list.ToolListMF;

/**
 * Stations built from their blocks and worked the way a player works them: the anvil under the hammer, the spit over a
 * fire, the blast furnace put together from firebricks.
 */
@GameTestHolder("minefantasy2")
public class WorldStationTest {

    private WorldStationTest() {}

    private static FakePlayer holding(GameTestHelper helper, ItemStack held) {
        FakePlayer player = helper.spawnFakePlayer(Modders.SMITH);
        player.inventory.currentItem = 0;
        player.inventory.setInventorySlotContents(0, held);
        return player;
    }

    // region anvil

    /** Strikes until the anvil pays out, left and right in turn so the quality balance never ruins the work. */
    private static ItemStack forge(TileEntityAnvilMF anvil, FakePlayer smith) {
        int output = anvil.getSizeInventory() - 1;
        for (int hit = 0; hit < 40 && anvil.getStackInSlot(output) == null; hit++) {
            anvil.tryCraft(smith, hit % 2 == 0);
        }
        return anvil.getStackInSlot(output);
    }

    private static TileEntityAnvilMF anvil(GameTestHelper helper, GridRecipe recipe, ItemStack onGrid) {
        reload(tx -> {
            tx.add(MFRecipes.HEATING, id("forge_heat", "ore"), Heatable.of(Input.of(ore), 100, 500, 900), 0);
            tx.add(MFRecipes.ANVIL, id("anvil", "test"), recipe, 0);
        });
        helper.setBlock(1, 1, 1, BlockListMF.anvilStone);
        TileEntityAnvilMF anvil = helper.assertTileEntityPresent(TileEntityAnvilMF.class, 1, 1, 1);
        anvil.setInventorySlotContents(0, onGrid);
        anvil.updateCraftingData();
        assertTrue("the anvil found no project", anvil.hasProject());
        return anvil;
    }

    private static GridRecipe.Builder oneCell(ItemStack input, ItemStack output) {
        return GridRecipe.shaped(GridRecipe.Grid.ANVIL, 1, 1, new Object[] { input }, null, output).tool("hammer", 0)
                .time(2);
    }

    @GameTest
    public static void anvilForgesUnderTheHammer(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        try {
            TileEntityAnvilMF anvil = anvil(
                    helper,
                    oneCell(new ItemStack(junk, 2), new ItemStack(bar)).build(),
                    new ItemStack(junk, 3));
            ItemStack made = forge(anvil, holding(helper, new ItemStack(ToolListMF.hammerStone)));
            assertNotNull("the anvil made nothing", made);
            assertEquals(bar, made.getItem());
            assertEquals("the grid paid two", 1, anvil.getStackInSlot(0).stackSize);
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest
    public static void anvilOnlyWearsTheHammerForServerWork(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        try {
            TileEntityAnvilMF anvil = anvil(
                    helper,
                    oneCell(new ItemStack(junk), new ItemStack(bar)).time(100).build(),
                    new ItemStack(junk));
            ItemStack hammer = new ItemStack(ToolListMF.hammerStone);
            FakePlayer smith = holding(helper, hammer);
            net.minecraft.world.World world = helper.getWorld();
            try (Overrides ignored = new Overrides().set(() -> world.isRemote, value -> world.isRemote = value, true)) {
                anvil.tryCraft(smith, true);
            }
            assertEquals(0, hammer.getItemDamage());
            int output = anvil.getSizeInventory() - 1;
            anvil.setInventorySlotContents(output, new ItemStack(seed));
            anvil.tryCraft(smith, true);
            assertEquals(0, hammer.getItemDamage());
            assertEquals(0F, anvil.progress, 0F);
            anvil.setInventorySlotContents(output, null);
            anvil.tryCraft(smith, false);
            assertEquals(1, hammer.getItemDamage());
            assertTrue(anvil.progress > 0);
            anvil.setInventorySlotContents(0, new ItemStack(seed));
            anvil.tryCraft(smith, false);
            assertEquals(1, hammer.getItemDamage());
            assertEquals(0F, anvil.progress, 0F);
            assertEquals(0F, anvil.qualityBalance, 0F);
            assertFalse(anvil.hasProject());
            assertSame(seed, anvil.getStackInSlot(0).getItem());
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest
    public static void upsettingTheWorkSavesAndOnlyRuinsOnePiece(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        try {
            TileEntityAnvilMF anvil = anvil(
                    helper,
                    oneCell(new ItemStack(junk), new ItemStack(bar)).time(100).build(),
                    new ItemStack(junk, 2));
            FakePlayer smith = holding(helper, new ItemStack(ToolListMF.hammerStone));
            anvil.progress = 15F;
            net.minecraft.world.chunk.Chunk chunk = helper.getWorld()
                    .getChunkFromBlockCoords(anvil.xCoord, anvil.zCoord);
            chunk.isModified = false;
            anvil.upset(smith);
            assertTrue(chunk.isModified);
            assertEquals(5F, anvil.progress, 0F);
            assertEquals(2, anvil.getStackInSlot(0).stackSize);
            anvil.upset(smith);
            anvil.upset(smith);
            assertEquals(0F, anvil.progress, 0F);
            assertEquals(1, anvil.getStackInSlot(0).stackSize);
            assertNull(anvil.getStackInSlot(anvil.getSizeInventory() - 1));
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest
    public static void anvilRechecksAnUnmatchedGridAfterReload(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        try {
            TileEntityAnvilMF anvil = anvil(
                    helper,
                    oneCell(new ItemStack(junk), new ItemStack(bar)).build(),
                    new ItemStack(junk));
            anvil.setInventorySlotContents(0, new ItemStack(seed));
            anvil.updateEntity();
            assertFalse(anvil.hasProject());
            reload(
                    tx -> tx.add(
                            MFRecipes.ANVIL,
                            id("anvil", "replacement"),
                            oneCell(new ItemStack(seed), new ItemStack(bar)).build(),
                            0));
            anvil.updateEntity();
            assertTrue(anvil.hasProject());
            assertEquals(0F, anvil.progress, 0F);
            assertSame(bar, forge(anvil, holding(helper, new ItemStack(ToolListMF.hammerStone))).getItem());
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest
    public static void anvilWithoutAHammerDoesNotWork(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        try {
            TileEntityAnvilMF anvil = anvil(
                    helper,
                    oneCell(new ItemStack(junk, 2), new ItemStack(bar)).build(),
                    new ItemStack(junk, 3));
            assertNull(forge(anvil, holding(helper, new ItemStack(seed))));
            assertEquals(3, anvil.getStackInSlot(0).stackSize);
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    /**
     * A hit that ruins the work pays for it and ends there: with enough on the grid for more, it does not go on to make
     * the next piece at once, and the next piece is made by the full work.
     */
    @GameTest
    public static void aRuiningHitMakesNothingFromWhatIsLeft(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        try {
            TileEntityAnvilMF anvil = anvil(
                    helper,
                    oneCell(new ItemStack(junk, 2), new ItemStack(bar)).time(10).build(),
                    new ItemStack(junk, 6));
            FakePlayer smith = holding(helper, new ItemStack(ToolListMF.hammerStone));
            int output = anvil.getSizeInventory() - 1;

            anvil.rightHit = 0.1F;
            anvil.qualityBalance = 0.99F;
            anvil.tryCraft(smith, true);
            assertNull("the ruining hit made a piece", anvil.getStackInSlot(output));
            assertEquals("the ruined work was not paid once", 4, anvil.getStackInSlot(0).stackSize);
            assertTrue("the next piece starts with work done", anvil.progress <= 0F);
            assertEquals("the ruin left a balance", 0F, anvil.qualityBalance, 0F);

            ItemStack made = forge(anvil, smith);
            assertNotNull("the next piece was not made", made);
            assertEquals(1, made.stackSize);
            assertEquals("the next piece was not paid once", 2, anvil.getStackInSlot(0).stackSize);
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest
    public static void hotRecipeLeavesTheForgedPieceHot(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        try {
            TileEntityAnvilMF anvil = anvil(
                    helper,
                    oneCell(new ItemStack(ore), new ItemStack(bar)).hot(true).build(),
                    heated(new ItemStack(ore), 300));
            ItemStack made = forge(anvil, holding(helper, new ItemStack(ToolListMF.hammerStone)));
            assertNotNull("the anvil made nothing", made);
            assertEquals("the result comes off the anvil hot", ComponentListMF.hotItem, made.getItem());
            assertEquals(bar, Heatable.getItem(made).getItem());
            assertTrue("it keeps the work heat", Heatable.getTemp(made) > 0);
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    // endregion

    // region spit

    /** A lit firepit with a spit over it, the food put on from a player's hand. */
    private static TileEntityRoast spitOverFire(GameTestHelper helper, ItemStack food) {
        helper.setWeather(Weather.CLEAR);
        helper.setBlock(1, 1, 1, BlockListMF.firepit);
        TileEntityFirepit fire = helper.assertTileEntityPresent(TileEntityFirepit.class, 1, 1, 1);
        fire.fuel = 6000;
        fire.setLit(true);
        helper.setBlock(1, 2, 1, BlockListMF.roast);
        TileEntityRoast spit = helper.assertTileEntityPresent(TileEntityRoast.class, 1, 2, 1);
        FakePlayer cook = holding(helper, food);
        assertTrue("the spit took nothing", spit.interact(cook));
        return spit;
    }

    private static void cookingRecipe(String name, Input input, ItemStack output, int max, boolean canBurn) {
        reload(
                tx -> tx.add(
                        MFRecipes.COOKING,
                        id("cooking", name),
                        CookRecipe.builder(input, output).temperature(50, max).time(3).burnTime(3)
                                .burnt(new ItemStack(junk)).canBurn(canBurn).build(),
                        0));
    }

    @GameTest
    public static void spitSavesAnUnfinishedMeal(GameTestHelper helper) {
        Stations.begin(helper);
        try {
            cookingRecipe("saving", Input.of(seed), new ItemStack(flour), 1000, false);
            TileEntityRoast spit = spitOverFire(helper, new ItemStack(seed));
            net.minecraft.world.chunk.Chunk chunk = helper.getWorld().getChunkFromBlockCoords(spit.xCoord, spit.zCoord);
            chunk.isModified = false;
            spit.cook(100);
            assertTrue(spit.progress > 0 && chunk.isModified);
            assertSame(seed, spit.getStackInSlot(0).getItem());
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest(timeoutTicks = 600)
    public static void spitCooksOverALitFire(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        cookingRecipe("seed", Input.of(seed).amount(2), new ItemStack(flour), 1000, false);
        TileEntityRoast spit = spitOverFire(helper, new ItemStack(seed, 3));
        assertEquals(
                "the spit takes what the recipe asks for; it cooks by "
                        + CookRecipe.find(new ItemStack(seed, 3), false).id,
                2,
                spit.getStackInSlot(0).stackSize);
        Stations.keepUntilFinished();
        helper.succeedWhen(() -> spit.getStackInSlot(0) != null && spit.getStackInSlot(0).getItem() == flour);
    }

    @GameTest(timeoutTicks = 600)
    public static void spitBurnsFoodOverTooMuchHeat(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        // The fire gives 100 to 200; this food burns above 60
        cookingRecipe("ore", Input.of(ore), new ItemStack(bar), 60, true);
        TileEntityRoast spit = spitOverFire(helper, new ItemStack(ore));
        Stations.keepUntilFinished();
        helper.succeedWhen(() -> spit.getStackInSlot(0) != null && spit.getStackInSlot(0).getItem() == junk);
    }

    private static CookRecipe potRecipe(int min) {
        return CookRecipe.builder(Input.of(pot), new ItemStack(flour)).temperature(min, 2000).time(3).burnTime(3)
                .canBurn(false).build();
    }

    @GameTest(timeoutTicks = 800)
    public static void spitTakesALowerHeatAfterAReload(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        // The fire gives 100 to 200: too little for this recipe until a reload lowers what it needs
        reload(tx -> tx.add(MFRecipes.COOKING, id("cooking", "pot"), potRecipe(1000), 0));
        TileEntityRoast spit = spitOverFire(helper, new ItemStack(pot));
        Stations.keepUntilFinished();
        helper.startSequence().thenIdle(60).thenExecute(() -> {
            assertEquals("it cooked below the recipe's heat", pot, spit.getStackInSlot(0).getItem());
            assertEquals(0F, spit.progress, 0F);
            Stations.reload(helper, tx -> tx.add(MFRecipes.COOKING, id("cooking", "pot"), potRecipe(50), 0));
        }).thenWaitUntil(() -> {
            ItemStack food = spit.getStackInSlot(0);
            assertTrue("the food did not cook after the reload", food != null && food.getItem() == flour);
        }).thenSucceed();
    }

    @GameTest
    public static void aRecipeForSeveralDoesNotBlockTheOneForOne(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        try {
            reload(tx -> {
                tx.add(
                        MFRecipes.COOKING,
                        id("cooking", "four"),
                        CookRecipe.builder(Input.of(metaBar).amount(4), new ItemStack(flour)).temperature(50, 500)
                                .time(3).burnTime(3).canBurn(false).build(),
                        10);
                tx.add(
                        MFRecipes.COOKING,
                        id("cooking", "one"),
                        CookRecipe.builder(Input.of(metaBar), new ItemStack(bar)).temperature(50, 500).time(3)
                                .burnTime(3).canBurn(false).build(),
                        0);
            });
            assertEquals(bar, CookRecipe.find(new ItemStack(metaBar, 1), false).recipe.getOutput().getItem());
            assertEquals(flour, CookRecipe.find(new ItemStack(metaBar, 4), false).recipe.getOutput().getItem());

            TileEntityRoast spit = place(new TileEntityRoast());
            assertTrue("one item was refused", spit.interact(holding(helper, new ItemStack(metaBar))));
            assertEquals(1, spit.getStackInSlot(0).stackSize);
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    // endregion

    // region blast furnace

    private static void buildTwoChambers(GameTestHelper helper) {
        helper.setBlock(2, 1, 2, BlockListMF.crucible);
        helper.setBlock(2, 2, 2, BlockListMF.blast_heater);
        for (int[] corner : new int[][] { { 1, 1 }, { 3, 1 }, { 1, 3 }, { 3, 3 } })
            helper.setBlock(corner[0], 2, corner[1], BlockListMF.firebricks);
        for (int y = 3; y <= 4; y++) {
            helper.setBlock(2, y, 2, BlockListMF.blast_chamber);
            for (int[] side : new int[][] { { 1, 2 }, { 3, 2 }, { 2, 1 }, { 2, 3 } })
                helper.setBlock(side[0], y, side[1], BlockListMF.firebricks);
        }
    }

    @GameTest
    public static void blastDoesNotMergeDifferentTagsOrLosePartialOverflow(GameTestHelper helper) {
        Stations.begin(helper);
        try (Overrides overrides = new Overrides()
                .set(() -> ConfigHardcore.HCCreduceIngots, value -> ConfigHardcore.HCCreduceIngots = value, false)) {
            buildTwoChambers(helper);
            TileEntityBlastFH heater = helper.assertTileEntityPresent(TileEntityBlastFH.class, 2, 2, 2);
            TileEntityCrucible pot = helper.assertTileEntityPresent(TileEntityCrucible.class, 2, 1, 2);
            pot.setInventorySlotContents(9, new ItemStack(bar, 63));
            ItemStack tagged = new ItemStack(bar).setStackDisplayName("different");
            heater.dropItem(tagged);
            assertEquals(63, pot.getStackInSlot(9).stackSize);
            assertEquals(1, dropped(bar));
            assertTrue(ItemStack.areItemStacksEqual(tagged, droppedStacks(bar).get(0)));
            ItemStack batch = new ItemStack(bar, 3);
            heater.dropItem(batch);
            assertEquals(64, pot.getStackInSlot(9).stackSize);
            assertEquals(3, dropped(bar));
            assertEquals(3, batch.stackSize);
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest
    public static void blastRejectsContainerInputsAndReturnsWornToolsOutsideTheCrucible(GameTestHelper helper) {
        Stations.begin(helper);
        try (Overrides overrides = new Overrides()
                .set(() -> ConfigHardcore.HCCreduceIngots, value -> ConfigHardcore.HCCreduceIngots = value, true)) {
            RecipeRegistrationException rejected = assertThrows(
                    RecipeRegistrationException.class,
                    () -> reload(
                            tx -> tx.add(
                                    MFRecipes.BLAST_FURNACE,
                                    id("blast_furnace", "jar"),
                                    ProcessRecipe.of(Input.of(jar).usage(Usage.CONTAINER), new ItemStack(bar)),
                                    0)));
            assertTrue(rejected.getMessage().contains("CONTAINER"));
            reload(
                    tx -> tx.add(
                            MFRecipes.BLAST_FURNACE,
                            id("blast_furnace", "tool"),
                            ProcessRecipe.of(Input.of(stackedTool).usage(Usage.damage(1)), new ItemStack(bar)),
                            0));
            buildTwoChambers(helper);
            TileEntityBlastFH heater = helper.assertTileEntityPresent(TileEntityBlastFH.class, 2, 2, 2);
            TileEntityBlastFC low = helper.assertTileEntityPresent(TileEntityBlastFC.class, 2, 3, 2);
            TileEntityCrucible pot = helper.assertTileEntityPresent(TileEntityCrucible.class, 2, 1, 2);
            low.tempUses = 3;
            low.setInventorySlotContents(1, new ItemStack(stackedTool, 2));
            heater.fuel = 10000;
            heater.updateBuild();
            for (int cycle = 1; cycle <= 2; cycle++) {
                heater.updateEntity();
                heater.progress = TileEntityBlastFH.maxProgress - 1;
                heater.updateEntity();
                assertSame(bar, pot.getStackInSlot(9).getItem());
                assertEquals(cycle, pot.getStackInSlot(9).stackSize);
                assertEquals(1, dropped(stackedTool));
                assertEquals(1, droppedStacks(stackedTool).get(0).getItemDamage());
                assertEquals(1, low.getStackInSlot(1).stackSize);
                assertEquals(cycle - 1, low.getStackInSlot(1).getItemDamage());
            }
            assertEquals(1, low.tempUses);
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest
    public static void blastHeaterReturnsOneWrapperPerBurn(GameTestHelper helper) {
        Stations.begin(helper);
        MineFantasyFuels.Fuel registered = MineFantasyFuels.BLAST.addScript(new ItemStack(wrappedFuel), 40);
        try {
            reload(
                    tx -> tx.add(
                            MFRecipes.BLAST_FURNACE,
                            id("blast_furnace", "wrapped"),
                            ProcessRecipe.of(Input.of(junk), new ItemStack(bar)),
                            0));
            buildTwoChambers(helper);
            TileEntityBlastFH heater = helper.assertTileEntityPresent(TileEntityBlastFH.class, 2, 2, 2);
            TileEntityBlastFC low = helper.assertTileEntityPresent(TileEntityBlastFC.class, 2, 3, 2);
            low.tempUses = 3;
            low.setInventorySlotContents(1, new ItemStack(junk));
            heater.setInventorySlotContents(0, new ItemStack(wrappedFuel, 2));
            heater.updateBuild();
            heater.updateEntity();
            assertEquals(1, dropped(emptyJar));
            assertEquals(1, heater.getStackInSlot(0).stackSize);
            assertFalse(heater.canExtractItem(0, heater.getStackInSlot(0), 2));
            heater.fuel = 1;
            heater.updateEntity();
            assertSame(emptyJar, heater.getStackInSlot(0).getItem());
            assertEquals(1, heater.getStackInSlot(0).stackSize);
            assertTrue(heater.canExtractItem(0, heater.getStackInSlot(0), 2));
            heater.updateEntity();
            assertEquals(1, dropped(emptyJar));
        } finally {
            MineFantasyFuels.BLAST.removeScript(registered);
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest
    public static void blastMovesWholeBatchesAndCompletesPartialOnes(GameTestHelper helper) {
        Stations.begin(helper);
        try {
            // The concurrent single-ore smelt also publishes its recipe during this test.
            reload(
                    tx -> tx.add(
                            MFRecipes.BLAST_FURNACE,
                            id("blast_furnace", "pair"),
                            ProcessRecipe.of(Input.of(metaBar).amount(2), new ItemStack(bar)),
                            0));
            buildTwoChambers(helper);
            TileEntityBlastFH heater = helper.assertTileEntityPresent(TileEntityBlastFH.class, 2, 2, 2);
            TileEntityBlastFC low = helper.assertTileEntityPresent(TileEntityBlastFC.class, 2, 3, 2);
            TileEntityBlastFC high = helper.assertTileEntityPresent(TileEntityBlastFC.class, 2, 4, 2);
            TileEntityCrucible pot = helper.assertTileEntityPresent(TileEntityCrucible.class, 2, 1, 2);
            high.setInventorySlotContents(1, new ItemStack(metaBar));
            for (int i = 0; i < 5; i++) high.updateEntity();
            assertNull(low.getStackInSlot(1));
            assertEquals(1, high.getStackInSlot(1).stackSize);
            high.setInventorySlotContents(1, new ItemStack(metaBar, 3));
            net.minecraft.world.chunk.Chunk chunk = helper.getWorld().getChunkFromBlockCoords(low.xCoord, low.zCoord);
            chunk.isModified = false;
            for (int i = 0; i < 10; i++) high.updateEntity();
            assertTrue(chunk.isModified);
            assertEquals(2, low.getStackInSlot(1).stackSize);
            assertEquals(1, high.getStackInSlot(1).stackSize);
            low.tempUses = 3;
            heater.fuel = 10000;
            heater.updateBuild();
            heater.updateEntity();
            heater.progress = TileEntityBlastFH.maxProgress - 1;
            heater.updateEntity();
            assertEquals(1, pot.getStackInSlot(9).stackSize);
            assertNull(low.getStackInSlot(1));
            low.setInventorySlotContents(1, new ItemStack(metaBar).setStackDisplayName("different"));
            for (int i = 0; i < 5; i++) high.updateEntity();
            assertEquals(1, low.getStackInSlot(1).stackSize);
            low.setInventorySlotContents(1, new ItemStack(metaBar));
            for (int i = 0; i < 5; i++) high.updateEntity();
            assertEquals(2, low.getStackInSlot(1).stackSize);
            assertNull(high.getStackInSlot(1));
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest
    public static void blastResumesOnlyItsOriginalChambersAboveAnAutoCrucible(GameTestHelper helper) {
        Stations.begin(helper);
        try {
            reload(
                    tx -> tx.add(
                            MFRecipes.BLAST_FURNACE,
                            id("blast_furnace", "resume"),
                            ProcessRecipe.of(Input.of(ore), new ItemStack(bar)),
                            0));
            buildTwoChambers(helper);
            helper.setBlock(2, 1, 2, BlockListMF.crucibleauto);
            TileEntityCrucible pot = helper.assertTileEntityPresent(TileEntityCrucible.class, 2, 1, 2);
            TileEntityBlastFH heater = helper.assertTileEntityPresent(TileEntityBlastFH.class, 2, 2, 2);
            TileEntityBlastFC low = helper.assertTileEntityPresent(TileEntityBlastFC.class, 2, 3, 2);
            TileEntityBlastFC high = helper.assertTileEntityPresent(TileEntityBlastFC.class, 2, 4, 2);
            low.tempUses = high.tempUses = 2;
            low.setInventorySlotContents(1, new ItemStack(ore));
            heater.fuel = 10000;
            heater.updateBuild();
            heater.updateEntity();
            assertTrue(heater.progress > 0);
            heater.progress = TileEntityBlastFH.maxProgress - 1;
            net.minecraft.nbt.NBTTagCompound saved = new net.minecraft.nbt.NBTTagCompound();
            heater.writeToNBT(saved);
            TileEntityBlastFH restored = new TileEntityBlastFH();
            restored.readFromNBT(saved);
            helper.getWorld().setTileEntity(heater.xCoord, heater.yCoord, heater.zCoord, restored);
            high.setInventorySlotContents(1, new ItemStack(ore));
            restored.updateEntity();
            assertNull(low.getStackInSlot(1));
            assertEquals(1, low.tempUses);
            assertSame(ore, high.getStackInSlot(1).getItem());
            assertEquals(2, high.tempUses);
            ItemStack output = pot.getStackInSlot(9);
            assertSame(bar, output.getItem());
            assertEquals(1, output.stackSize);
            assertTrue(pot.canExtractItem(9, output, 0));
            assertFalse(pot.canInsertItem(0, new ItemStack(ore), 1));
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest
    public static void blastRejectsSwappedAndLateRecipes(GameTestHelper helper) {
        Stations.begin(helper);
        try {
            reload(tx -> {
                tx.add(
                        MFRecipes.BLAST_FURNACE,
                        id("blast_furnace", "first"),
                        ProcessRecipe.of(Input.of(ore), new ItemStack(bar)),
                        0);
                tx.add(
                        MFRecipes.BLAST_FURNACE,
                        id("blast_furnace", "second"),
                        ProcessRecipe.of(
                                Input.of(seed).usage(minefantasy.mf2.api.recipe.Usage.CATALYST),
                                new ItemStack(bar)),
                        0);
            });
            buildTwoChambers(helper);
            TileEntityBlastFH heater = helper.assertTileEntityPresent(TileEntityBlastFH.class, 2, 2, 2);
            TileEntityBlastFC low = helper.assertTileEntityPresent(TileEntityBlastFC.class, 2, 3, 2);
            TileEntityBlastFC high = helper.assertTileEntityPresent(TileEntityBlastFC.class, 2, 4, 2);
            TileEntityCrucible pot = helper.assertTileEntityPresent(TileEntityCrucible.class, 2, 1, 2);
            low.tempUses = high.tempUses = 3;
            low.setInventorySlotContents(1, new ItemStack(ore));
            heater.fuel = 10000;
            heater.updateBuild();
            heater.updateEntity();
            assertTrue(heater.progress > 0);
            heater.progress = TileEntityBlastFH.maxProgress - 1;
            low.setInventorySlotContents(1, new ItemStack(seed));
            heater.updateEntity();
            assertNull(pot.getStackInSlot(9));
            assertEquals(3, low.tempUses);
            assertEquals(1F, heater.progress, 0F);
            heater.progress = TileEntityBlastFH.maxProgress - 1;
            high.setInventorySlotContents(1, new ItemStack(ore));
            heater.updateEntity();
            assertEquals(1, pot.getStackInSlot(9).stackSize);
            assertEquals(2, low.tempUses);
            assertEquals(3, high.tempUses);
            assertSame(ore, high.getStackInSlot(1).getItem());
            heater.updateEntity();
            heater.progress = TileEntityBlastFH.maxProgress - 1;
            heater.updateEntity();
            assertEquals(3, pot.getStackInSlot(9).stackSize);
            assertNull(high.getStackInSlot(1));
            assertEquals(2, high.tempUses);
            net.minecraft.world.chunk.Chunk chunk = helper.getWorld().getChunkFromBlockCoords(low.xCoord, low.zCoord);
            chunk.isModified = false;
            assertFalse(low.shouldRemoveCarbon());
            assertTrue("unrecorded carbon use", chunk.isModified);
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest(timeoutTicks = 200)
    public static void blastFurnaceSmeltsIntoTheCrucibleBelow(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        reload(
                tx -> tx.add(
                        MFRecipes.BLAST_FURNACE,
                        id("blast_furnace", "ore"),
                        ProcessRecipe.of(Input.of(ore), new ItemStack(bar)),
                        0));
        // Crucible, heater with firebricks on its corners, chamber with firebricks on its sides
        helper.setBlock(2, 1, 2, BlockListMF.crucible);
        helper.setBlock(2, 2, 2, BlockListMF.blast_heater);
        helper.setBlock(2, 3, 2, BlockListMF.blast_chamber);
        for (int[] corner : new int[][] { { 1, 1 }, { 3, 1 }, { 1, 3 }, { 3, 3 } }) {
            helper.setBlock(corner[0], 2, corner[1], BlockListMF.firebricks);
        }
        for (int[] side : new int[][] { { 1, 2 }, { 3, 2 }, { 2, 1 }, { 2, 3 } }) {
            helper.setBlock(side[0], 3, side[1], BlockListMF.firebricks);
        }
        TileEntityCrucible crucible = helper.assertTileEntityPresent(TileEntityCrucible.class, 2, 1, 2);
        TileEntityBlastFH heater = helper.assertTileEntityPresent(TileEntityBlastFH.class, 2, 2, 2);
        TileEntityBlastFC chamber = helper.assertTileEntityPresent(TileEntityBlastFC.class, 2, 3, 2);
        heater.updateBuild();
        chamber.updateBuild();
        assertTrue("the heater is not built", heater.isBuilt);
        assertTrue("the chamber is not built", chamber.isBuilt);

        chamber.setInventorySlotContents(0, new ItemStack(carbon));
        chamber.setInventorySlotContents(1, new ItemStack(ore));
        heater.fuel = 10000;
        heater.updateEntity();
        assertTrue("the chamber did not start", heater.progress > 0);
        // Skip most of the long smelt; the last ticks run for real
        heater.progress = TileEntityBlastFH.maxProgress - 5;
        Stations.keepUntilFinished();

        int output = crucible.getSizeInventory() - 1;
        helper.succeedWhen(() -> {
            ItemStack made = crucible.getStackInSlot(output);
            if (made == null) {
                return false;
            }
            assertEquals(bar, made.getItem());
            assertNull("the chamber paid its ore", chamber.getStackInSlot(1));
            assertNull("the carbon item is spent on its first use", chamber.getStackInSlot(0));
            assertEquals("three uses of the carbon are left", 3, chamber.tempUses);
            return true;
        });
    }

    // endregion
}
