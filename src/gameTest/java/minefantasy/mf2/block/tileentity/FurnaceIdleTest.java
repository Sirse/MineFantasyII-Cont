package minefantasy.mf2.block.tileentity;

import static minefantasy.mf2.block.tileentity.Stations.*;
import static minefantasy.mf2.gametest.Assert.*;
import static minefantasy.mf2.gametest.TestItems.*;
import static minefantasy.mf2.gametest.Ticks.tick;
import static minefantasy.mf2.gametest.Ticks.tickUntil;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

import com.gtnewhorizons.horizonqa.api.GameTestHelper;
import com.gtnewhorizons.horizonqa.api.annotation.GameTest;
import com.gtnewhorizons.horizonqa.api.annotation.GameTestHolder;

import minefantasy.mf2.api.crafting.MFRecipes;
import minefantasy.mf2.api.crafting.MineFantasyFuels;
import minefantasy.mf2.api.heating.AmbientTemperature;
import minefantasy.mf2.api.recipe.Input;
import minefantasy.mf2.api.recipe.ProcessRecipe;
import minefantasy.mf2.block.list.BlockListMF;
import minefantasy.mf2.block.tileentity.blastfurnace.TileEntityBlastFC;
import minefantasy.mf2.block.tileentity.blastfurnace.TileEntityBlastFH;
import minefantasy.mf2.gametest.Overrides;
import minefantasy.mf2.gametest.Templates;

/** Issue #79: furnaces smelt only from fuel they burn, and only what they hold. */
@GameTestHolder("minefantasy2")
public class FurnaceIdleTest {

    private FurnaceIdleTest() {}

    /**
     * The air by a heater is warmer than up at the furnace, as altitude makes it: an unlit heater still smelts nothing.
     */
    @GameTest(timeoutTicks = 100, template = Templates.BIG_FURNACE)
    public static void aColdHeaterDoesNotSmelt(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        int heaterY = helper.absolute(Templates.HEATER).y();
        // The air stays overridden while the furnace ticks between polls; the close runs when the test ends.
        Overrides overrides = new Overrides().air((world, x, y, z) -> y == heaterY ? 25F : 20F);
        helper.afterTest(overrides::close);
        reload(
                tx -> tx.add(
                        MFRecipes.BIG_FURNACE,
                        id("big_furnace", "seed"),
                        ProcessRecipe.of(Input.of(seed), new ItemStack(flour)),
                        0));
        TileEntityBigFurnace furnace = Templates.furnace(helper);
        furnace.setInventorySlotContents(0, new ItemStack(seed));
        Stations.keepUntilFinished();
        int[] ticks = { 0 };
        helper.succeedWhen(() -> {
            if (++ticks[0] < 60) return false;
            TileEntityBigFurnace now = Templates.furnace(helper);
            TileEntityBigFurnace heater = Templates.heater(helper);
            assertTrue("the furnace was never built: heater " + heater.built, now.built);
            assertEquals("a cold heater made progress", 0, now.progress);
            return true;
        });
    }

    /** With nothing to smelt above, the blast heater keeps its fuel and makes no progress. */
    @GameTest(timeoutTicks = 100)
    public static void anEmptyBlastFurnaceKeepsItsFuel(GameTestHelper helper) {
        helper.setBlock(1, 1, 1, BlockListMF.firebricks);
        helper.setBlock(3, 1, 1, BlockListMF.firebricks);
        helper.setBlock(1, 1, 3, BlockListMF.firebricks);
        helper.setBlock(3, 1, 3, BlockListMF.firebricks);
        helper.setBlock(2, 1, 2, BlockListMF.blast_heater);
        TileEntityBlastFH heater = helper.assertTileEntityPresent(TileEntityBlastFH.class, 2, 1, 2);
        heater.updateBuild();
        heater.setInventorySlotContents(0, new ItemStack(Items.coal, 4));
        int[] ticks = { 0 };
        helper.succeedWhen(() -> {
            if (++ticks[0] < 60) return false;
            TileEntityBlastFH now = helper.assertTileEntityPresent(TileEntityBlastFH.class, 2, 1, 2);
            assertTrue("the heater was never built", now.isBuilt);
            assertEquals("fuel burned with nothing to smelt", 4, now.getStackInSlot(0).stackSize);
            assertEquals(0F, now.progress, 0F);
            return true;
        });
    }

    /** Lava burned in the heater leaves its bucket in the fuel slot, where automation may take it out. */
    @GameTest
    public static void theHeaterGivesBackTheBucketOfItsFuel(GameTestHelper helper) {
        MineFantasyFuels.Fuel lava = MineFantasyFuels.BLAST.addScript(new ItemStack(Items.lava_bucket), 40);
        try {
            helper.setBlock(1, 1, 1, BlockListMF.firebricks);
            helper.setBlock(3, 1, 1, BlockListMF.firebricks);
            helper.setBlock(1, 1, 3, BlockListMF.firebricks);
            helper.setBlock(3, 1, 3, BlockListMF.firebricks);
            helper.setBlock(2, 1, 2, BlockListMF.blast_heater);
            helper.setBlock(1, 2, 2, BlockListMF.firebricks);
            helper.setBlock(3, 2, 2, BlockListMF.firebricks);
            helper.setBlock(2, 2, 1, BlockListMF.firebricks);
            helper.setBlock(2, 2, 3, BlockListMF.firebricks);
            helper.setBlock(2, 2, 2, BlockListMF.blast_chamber);
            TileEntityBlastFH heater = helper.assertTileEntityPresent(TileEntityBlastFH.class, 2, 1, 2);
            TileEntityBlastFC chamber = helper.assertTileEntityPresent(TileEntityBlastFC.class, 2, 2, 2);
            chamber.setInventorySlotContents(0, new ItemStack(Items.coal));
            ItemStack ore = MFRecipes.BLAST_FURNACE.published().all().get(0).getRecipe().getInput().examples().get(0);
            chamber.setInventorySlotContents(1, ore.copy());
            heater.updateBuild();
            chamber.updateBuild();
            heater.setInventorySlotContents(0, new ItemStack(Items.lava_bucket));
            heater.updateEntity();
            assertEquals("the lava was not burned", 40, heater.maxFuel);
            ItemStack left = heater.getStackInSlot(0);
            assertNotNull("the bucket was destroyed", left);
            assertSame(Items.bucket, left.getItem());
            assertTrue("automation may not take the bucket", heater.canExtractItem(0, left, 1));
        } finally {
            MineFantasyFuels.BLAST.removeScript(lava);
        }
        helper.succeed();
    }

    /** Once the fire goes out with no fuel left, progress starts over instead of waiting for the next fuel. */
    @GameTest(timeoutTicks = 100)
    public static void blastProgressStartsOverWhenTheFireDies(GameTestHelper helper) {
        helper.setBlock(1, 1, 1, BlockListMF.firebricks);
        helper.setBlock(3, 1, 1, BlockListMF.firebricks);
        helper.setBlock(1, 1, 3, BlockListMF.firebricks);
        helper.setBlock(3, 1, 3, BlockListMF.firebricks);
        helper.setBlock(2, 1, 2, BlockListMF.blast_heater);
        helper.setBlock(1, 2, 2, BlockListMF.firebricks);
        helper.setBlock(3, 2, 2, BlockListMF.firebricks);
        helper.setBlock(2, 2, 1, BlockListMF.firebricks);
        helper.setBlock(2, 2, 3, BlockListMF.firebricks);
        helper.setBlock(2, 2, 2, BlockListMF.blast_chamber);
        TileEntityBlastFH heater = helper.assertTileEntityPresent(TileEntityBlastFH.class, 2, 1, 2);
        TileEntityBlastFC chamber = helper.assertTileEntityPresent(TileEntityBlastFC.class, 2, 2, 2);
        chamber.setInventorySlotContents(0, new ItemStack(Items.coal));
        ItemStack ore = MFRecipes.BLAST_FURNACE.published().all().get(0).getRecipe().getInput().examples().get(0);
        chamber.setInventorySlotContents(1, ore.copy());
        heater.updateBuild();
        chamber.updateBuild();
        heater.fuel = 5;
        heater.progress = 50;
        int[] ticks = { 0 };
        helper.succeedWhen(() -> {
            if (++ticks[0] < 20) return false;
            TileEntityBlastFH now = helper.assertTileEntityPresent(TileEntityBlastFH.class, 2, 1, 2);
            assertEquals("progress waited for the next fuel", 0F, now.progress, 0F);
            return true;
        });
    }

    @GameTest
    public static void advancedForgeCoolsAfterFuelEnds(GameTestHelper helper) {
        try (Overrides overrides = new Overrides().air((world, x, y, z) -> 20F)) {
            helper.setBlock(2, 1, 2, BlockListMF.forge_metal_active);
            TileEntityForge forge = helper.assertTileEntityPresent(TileEntityForge.class, 2, 1, 2);
            forge.temperature = 120F;
            forge.fuel = 0;
            tick(forge, 60);
            assertEquals("an empty advanced forge kept its heat", 20F, forge.temperature, 0F);
            assertEquals(0, forge.getHeat());
            forge.fuel = 10;
            forge.fuelTemperature = 600F;
            tick(forge, 15);
            assertTrue("a fueled forge must still heat up", forge.temperature > 20F);
        }
        helper.succeed();
    }

    @GameTest
    public static void crucibleUsesHeatAboveTheSourcesAir(GameTestHelper helper) {
        Stations.begin(helper);
        int forgeY = helper.absolute(2, 1, 2).y();
        try (Overrides overrides = new Overrides().air((world, x, y, z) -> y == forgeY ? 25F : 20F)) {
            reload(
                    tx -> tx.add(
                            MFRecipes.ALLOY,
                            id("alloy", "air"),
                            new minefantasy.mf2.api.refine.Alloy(
                                    new ItemStack(flour),
                                    0,
                                    java.util.Arrays.asList(new ItemStack(seed))),
                            0));
            helper.setBlock(2, 1, 2, BlockListMF.forge_metal_active);
            helper.setBlock(2, 2, 2, BlockListMF.crucible);
            TileEntityForge forge = helper.assertTileEntityPresent(TileEntityForge.class, 2, 1, 2);
            TileEntityCrucible crucible = helper.assertTileEntityPresent(TileEntityCrucible.class, 2, 2, 2);
            forge.temperature = 25F;
            forge.fuel = 0;
            crucible.setInventorySlotContents(0, new ItemStack(seed));
            tick(60, forge, crucible);
            assertEquals(20F, crucible.temperature, 0F);
            assertEquals("air made smelting progress", 0F, crucible.progress, 0F);
            assertTrue(crucible.getStackInSlot(9) == null);
            assertEquals(1, crucible.getStackInSlot(0).stackSize);
            forge.temperature = 600F;
            forge.fuelTemperature = 600F;
            forge.fuel = 1000;
            tickUntil(() -> crucible.getStackInSlot(9) != null, 2000, forge, crucible);
            assertTrue("a hot forge must still smelt", crucible.getStackInSlot(9) != null);
            assertSame(flour, crucible.getStackInSlot(9).getItem());
            assertTrue(crucible.getStackInSlot(0) == null);
            AmbientTemperature.setProvider((world, x, y, z) -> -15F);
            helper.setBlock(2, 1, 2, BlockListMF.forge_metal);
            forge = helper.assertTileEntityPresent(TileEntityForge.class, 2, 1, 2);
            forge.temperature = -15F;
            crucible.setInventorySlotContents(9, null);
            crucible.setInventorySlotContents(0, new ItemStack(seed));
            tick(20, forge, crucible);
            assertEquals("an unlit forge warmed a freezing crucible", -15F, crucible.temperature, 0F);
            assertEquals(0F, crucible.progress, 0F);
            assertTrue(crucible.getStackInSlot(9) == null);
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest(template = Templates.BIG_FURNACE)
    public static void bigHeaterLightsOnlyForWorkThatFits(GameTestHelper helper) {
        Stations.begin(helper);
        try {
            reload(
                    tx -> tx.add(
                            MFRecipes.BIG_FURNACE,
                            id("big_furnace", "idle"),
                            ProcessRecipe.of(Input.of(seed), new ItemStack(flour)),
                            0));
            TileEntityBigFurnace furnace = Templates.furnace(helper);
            TileEntityBigFurnace heater = Templates.heater(helper);
            heater.setInventorySlotContents(0, new ItemStack(Items.coal, 4));
            tick(30, furnace, heater);
            assertTrue(furnace.built && heater.built);
            assertEquals("empty furnace burned fuel", 4, heater.getStackInSlot(0).stackSize);
            furnace.setInventorySlotContents(0, new ItemStack(Items.stick));
            heater.updateEntity();
            assertEquals("unusable input burned fuel", 4, heater.getStackInSlot(0).stackSize);
            furnace.setInventorySlotContents(0, new ItemStack(seed));
            furnace.setInventorySlotContents(4, new ItemStack(flour, 64));
            heater.updateEntity();
            assertEquals("blocked output burned fuel", 4, heater.getStackInSlot(0).stackSize);
            furnace.setInventorySlotContents(4, null);
            heater.updateEntity();
            assertEquals(3, heater.getStackInSlot(0).stackSize);
            assertTrue(heater.fuel > 0);
            heater.fuel = 0;
            furnace.setInventorySlotContents(0, null);
            heater.updateEntity();
            assertEquals("changed input lit more fuel", 3, heater.getStackInSlot(0).stackSize);
            furnace.setInventorySlotContents(0, new ItemStack(seed));
            heater.updateEntity();
            assertEquals(2, heater.getStackInSlot(0).stackSize);
            heater.heat = heater.maxHeat = 5000;
            tickUntil(() -> furnace.getStackInSlot(4) != null, 100, heater, furnace);
            assertTrue("valid work must still pay out", furnace.getStackInSlot(4) != null);
            assertSame(flour, furnace.getStackInSlot(4).getItem());
            assertTrue(furnace.getStackInSlot(0) == null);
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest
    public static void neighbouringForgesExchangeOnlyExcessHeat(GameTestHelper helper) {
        int sourceX = helper.absolute(1, 1, 1).x();
        try (Overrides overrides = new Overrides().air((world, x, y, z) -> x == sourceX ? 20F : 40F)) {
            helper.setBlock(1, 1, 1, BlockListMF.forge_metal_active);
            helper.setBlock(2, 1, 1, BlockListMF.forge_metal);
            TileEntityForge source = helper.assertTileEntityPresent(TileEntityForge.class, 1, 1, 1);
            TileEntityForge other = helper.assertTileEntityPresent(TileEntityForge.class, 2, 1, 1);
            source.temperature = source.fuelTemperature = 60F;
            source.fuel = 100;
            other.temperature = 40F;
            tick(source, 10);
            assertEquals("sharing reset a warm neighbour", 40F, other.temperature, 0F);
            assertEquals(2F, other.getWorkingHeat(), 0F);
            AmbientTemperature.setProvider((world, x, y, z) -> x == sourceX ? 20F : -15F);
            source.temperature = 20F;
            source.fuelTemperature = 0F;
            other.temperature = -15F;
            tick(source, 10);
            assertEquals("air generated heat in a freezing neighbour", -15F, other.temperature, 0F);
        }
        helper.succeed();
    }

    @GameTest(template = Templates.BIG_FURNACE)
    public static void specialFurnaceRechecksInputsAndTaggedOutputSpace(GameTestHelper helper) {
        TileEntityBigFurnace heater = Templates.heater(helper);
        heater.fuel = 100;
        heater.heat = heater.maxHeat = 600F;
        heater.updateEntity();
        TileEntityBigFurnace original = Templates.furnace(helper);
        TileEntityBigFurnace furnace = new TileEntityBigFurnace() {

            @Override
            public int getMaxTime() {
                return 1;
            }

            @Override
            public ItemStack getSpecialResult() {
                return inv[0] == null ? null : new ItemStack(Items.iron_ingot, 2).setStackDisplayName("batch");
            }
        };
        helper.getWorld().setTileEntity(original.xCoord, original.yCoord, original.zCoord, furnace);
        try {
            furnace.setInventorySlotContents(0, new ItemStack(Items.coal));
            furnace.setInventorySlotContents(4, new ItemStack(Items.iron_ingot, 60));
            for (int i = 5; i < 8; i++) furnace.setInventorySlotContents(i, new ItemStack(Items.stick, 64));
            tick(furnace, 2);
            assertEquals(0, furnace.progress);
            assertEquals(60, furnace.getStackInSlot(4).stackSize);
            furnace.setInventorySlotContents(5, null);
            furnace.updateEntity();
            assertTrue(furnace.progress > 0);
            furnace.setInventorySlotContents(0, new ItemStack(Items.gold_ingot));
            furnace.updateEntity();
            assertNull(furnace.getStackInSlot(5));
            assertSame(Items.gold_ingot, furnace.getStackInSlot(0).getItem());
            furnace.updateEntity();
            assertNull(furnace.getStackInSlot(0));
            assertEquals(2, furnace.getStackInSlot(5).stackSize);
            assertEquals("batch", furnace.getStackInSlot(5).getDisplayName());
        } finally {
            helper.getWorld().setTileEntity(original.xCoord, original.yCoord, original.zCoord, original);
        }
        helper.succeed();
    }

    @GameTest
    public static void bellowsStrokeAndRecoveryAreSaved(GameTestHelper helper) {
        helper.setBlock(1, 1, 1, BlockListMF.bellows);
        TileEntityBellows bellows = helper.assertTileEntityPresent(TileEntityBellows.class, 1, 1, 1);
        net.minecraft.world.chunk.Chunk chunk = helper.getWorld()
                .getChunkFromBlockCoords(bellows.xCoord, bellows.zCoord);
        chunk.isModified = false;
        bellows.interact(null, Float.NaN);
        assertEquals(0, bellows.press);
        bellows.interact(null, 1F);
        assertTrue(chunk.isModified);
        assertEquals(50, bellows.press);
        chunk.isModified = false;
        bellows.updateEntity();
        assertTrue(chunk.isModified);
        bellows.interact(null, 1F);
        assertEquals(48, bellows.press);
        helper.succeed();
    }

    @GameTest(template = Templates.BIG_FURNACE)
    public static void stableHeaterStillSavesSpentFuel(GameTestHelper helper) {
        try (Overrides ignored = new Overrides().air((world, x, y, z) -> 20F)) {
            TileEntityBigFurnace heater = Templates.heater(helper);
            heater.fuel = heater.maxFuel = 200;
            heater.heat = heater.maxHeat = 600F;
            heater.updateEntity();
            assertTrue(heater.built);
            net.minecraft.world.chunk.Chunk chunk = helper.getWorld()
                    .getChunkFromBlockCoords(heater.xCoord, heater.zCoord);
            chunk.isModified = false;
            heater.updateEntity();
            assertEquals(600F, heater.heat, 0F);
            assertEquals(198, heater.fuel);
            assertTrue("constant heat hid fuel consumption", chunk.isModified);
        }
        helper.succeed();
    }

    @GameTest
    public static void bellowsOnlyHeatLoadedNeighboursOncePerStroke(GameTestHelper helper) {
        try (Overrides ignored = new Overrides().air((world, x, y, z) -> 20F)) {
            helper.setBlock(1, 1, 1, BlockListMF.forge_metal_active);
            helper.setBlock(2, 1, 1, BlockListMF.forge_metal_active);
            TileEntityForge source = helper.assertTileEntityPresent(TileEntityForge.class, 1, 1, 1);
            TileEntityForge neighbour = helper.assertTileEntityPresent(TileEntityForge.class, 2, 1, 1);
            source.fuel = neighbour.fuel = 100;
            source.fuelTemperature = neighbour.fuelTemperature = 600F;
            source.onUsedWithBellows(Float.NaN);
            source.onUsedWithBellows(Float.POSITIVE_INFINITY);
            assertEquals(0, source.justShared);
            source.onUsedWithBellows(1F);
            neighbour.onUsedWithBellows(1F);
            assertEquals(500F, source.getWorkingHeat(), .01F);
            assertEquals(450F, neighbour.getWorkingHeat(), .01F);
        }
        helper.succeed();
    }

    @GameTest(template = Templates.BIG_FURNACE)
    public static void clientBellowsCannotChangeHeaterHeat(GameTestHelper helper) {
        TileEntityBigFurnace heater = Templates.heater(helper);
        heater.fuel = 200;
        heater.maxHeat = 600F;
        heater.heat = 300F;
        net.minecraft.world.World world = helper.getWorld();
        try (Overrides ignored = new Overrides().set(() -> world.isRemote, value -> world.isRemote = value, true)) {
            heater.onUsedWithBellows(1F);
            assertEquals(300F, heater.heat, 0F);
        }
        tick(heater, 5);
        float before = heater.getWorkingHeat();
        heater.onUsedWithBellows(1F);
        heater.onUsedWithBellows(1F);
        assertEquals(before + 50F, heater.getWorkingHeat(), .01F);
        helper.succeed();
    }

    @GameTest
    public static void bellowsWorkOnALitForgeBelowZeroButNotAnUnlitOne(GameTestHelper helper) {
        try (Overrides overrides = new Overrides().air((world, x, y, z) -> -15F)) {
            helper.setBlock(2, 1, 2, BlockListMF.forge_metal_active);
            TileEntityForge forge = helper.assertTileEntityPresent(TileEntityForge.class, 2, 1, 2);
            forge.temperature = -15F;
            forge.fuelTemperature = 600F;
            forge.fuel = 100;
            forge.onUsedWithBellows(1F);
            assertTrue("a lit freezing forge rejected bellows", forge.temperature > -15F);
            helper.setBlock(2, 1, 2, BlockListMF.forge_metal);
            forge = helper.assertTileEntityPresent(TileEntityForge.class, 2, 1, 2);
            forge.temperature = -15F;
            forge.fuelTemperature = 600F;
            forge.fuel = 100;
            forge.onUsedWithBellows(1F);
            assertEquals("unlit stored fuel became heat", -15F, forge.temperature, 0F);
        }
        helper.succeed();
    }

    /**
     * A furnace saved mid-smelt, iron ore in, bars out and coal in a hot heater, comes back from its saved data built
     * and smelting on.
     */
    @GameTest(template = Templates.BIG_FURNACE_WORKING)
    public static void aSavedWorkingFurnaceSmeltsOn(GameTestHelper helper) {
        TileEntityBigFurnace furnace = Templates.furnace(helper);
        TileEntityBigFurnace heater = Templates.heater(helper);
        // What the template holds, whatever the amounts: ore in, bars out, coal in a heater that is hot
        assertNotNull("the ore was not restored", furnace.getStackInSlot(0));
        assertNotNull("the bars were not restored", furnace.getStackInSlot(4));
        assertNotNull("the coal was not restored", heater.getStackInSlot(0));
        assertTrue("the heat was not restored", heater.heat > 0F);
        int ore = furnace.getStackInSlot(0).stackSize, bars = furnace.getStackInSlot(4).stackSize;
        tickUntil(
                () -> furnace.getStackInSlot(0) == null || furnace.getStackInSlot(0).stackSize < ore,
                2400,
                heater,
                furnace);
        assertTrue("the structure was not found", furnace.built && heater.built);
        assertTrue(
                "the furnace did not smelt on",
                furnace.getStackInSlot(0) == null || furnace.getStackInSlot(0).stackSize < ore);
        assertTrue("the smelted ore made no bar", furnace.getStackInSlot(4).stackSize > bars);
        helper.succeed();
    }
}
