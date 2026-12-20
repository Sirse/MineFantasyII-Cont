package minefantasy.mf2.block.tileentity;

import static minefantasy.mf2.block.tileentity.Stations.*;
import static minefantasy.mf2.gametest.Assert.*;
import static minefantasy.mf2.gametest.TestItems.*;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntityHopper;
import net.minecraftforge.common.util.FakePlayer;

import com.gtnewhorizons.horizonqa.api.GameTestHelper;
import com.gtnewhorizons.horizonqa.api.Weather;
import com.gtnewhorizons.horizonqa.api.annotation.GameTest;
import com.gtnewhorizons.horizonqa.api.annotation.GameTestHolder;

import minefantasy.mf2.api.cooking.CookRecipe;
import minefantasy.mf2.api.crafting.MFRecipes;
import minefantasy.mf2.api.recipe.Input;
import minefantasy.mf2.block.list.BlockListMF;
import minefantasy.mf2.gametest.Modders;

@GameTestHolder("minefantasy2")
public class CookingStationTest {

    private CookingStationTest() {}

    @GameTest
    public static void ovenCooksOneBatchAndClearsProgressOnRemoval(GameTestHelper helper) {
        Stations.begin(helper);
        try {
            reload(
                    tx -> tx.add(
                            MFRecipes.COOKING,
                            id("cooking", "oven_batch"),
                            CookRecipe.builder(Input.of(seed).amount(2), new ItemStack(flour, 2)).oven()
                                    .temperature(50, 500).time(1).canBurn(false).build(),
                            0));
            helper.setWeather(Weather.CLEAR);
            helper.setBlock(1, 1, 1, BlockListMF.firepit);
            TileEntityFirepit pit = helper.assertTileEntityPresent(TileEntityFirepit.class, 1, 1, 1);
            pit.fuel = 100;
            assertTrue(pit.tryIgnite());
            helper.setBlock(1, 2, 1, BlockListMF.oven_stone);
            TileEntityRoast oven = helper.assertTileEntityPresent(TileEntityRoast.class, 1, 2, 1);
            FakePlayer cook = Modders.fresh(helper, Modders.SMITH);
            cook.setCurrentItemOrArmor(0, new ItemStack(seed, 3));
            assertTrue(oven.interact(cook));
            assertEquals(1, cook.getHeldItem().stackSize);
            assertEquals(2, oven.getStackInSlot(0).stackSize);
            assertTrue(oven.hasCookingProject());
            for (int tick = 0; tick < 20; tick++) oven.updateEntity();
            assertSame(flour, oven.getStackInSlot(0).getItem());
            assertEquals(2, oven.getStackInSlot(0).stackSize);
            assertEquals(0F, oven.maxProgress, 0F);
            assertFalse(oven.hasCookingProject());
            assertTrue(oven.interact(cook));
            assertNull(oven.getStackInSlot(0));
            assertEquals("", oven.getResultName());
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest
    public static void spitForgetsRemovedFoodAndRestartsAnIdenticalProduct(GameTestHelper helper) {
        Stations.begin(helper);
        try {
            reload(
                    tx -> tx.add(
                            MFRecipes.COOKING,
                            id("cooking", "repeat"),
                            CookRecipe.builder(Input.of(seed), new ItemStack(seed)).temperature(50, 500).time(2)
                                    .canBurn(false).build(),
                            0));
            helper.setBlock(1, 1, 1, BlockListMF.roast);
            TileEntityRoast spit = helper.assertTileEntityPresent(TileEntityRoast.class, 1, 1, 1);
            spit.setInventorySlotContents(0, new ItemStack(seed));
            spit.cook(100);
            assertEquals(1F, spit.progress, 0F);
            FakePlayer cook = Modders.fresh(helper, Modders.SMITH);
            assertTrue(spit.interact(cook));
            assertFalse(spit.hasCookingProject());
            assertEquals(0F, spit.maxProgress, 0F);
            spit.setInventorySlotContents(0, new ItemStack(seed));
            spit.cook(100);
            assertEquals(1F, spit.progress, 0F);
            spit.cook(100);
            assertEquals(0F, spit.progress, 0F);
            assertSame(seed, spit.getStackInSlot(0).getItem());
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest
    public static void rejectedHopperTransferPreservesCookingProgress(GameTestHelper helper) {
        Stations.begin(helper);
        try {
            reload(
                    tx -> tx.add(
                            MFRecipes.COOKING,
                            id("cooking", "hopper"),
                            CookRecipe.builder(Input.of(seed), new ItemStack(flour)).temperature(50, 500).time(3)
                                    .canBurn(false).build(),
                            0));
            helper.setBlock(1, 1, 1, Blocks.hopper);
            helper.setBlock(1, 2, 1, BlockListMF.roast);
            TileEntityHopper hopper = helper.assertTileEntityPresent(TileEntityHopper.class, 1, 1, 1);
            TileEntityRoast spit = helper.assertTileEntityPresent(TileEntityRoast.class, 1, 2, 1);
            for (int i = 0; i < 5; i++) hopper.setInventorySlotContents(i, new ItemStack(Items.stick, 63));
            spit.setInventorySlotContents(0, new ItemStack(seed));
            spit.cook(100);
            assertFalse(TileEntityHopper.func_145891_a(hopper));
            spit.updateEntity();
            assertEquals(1F, spit.progress, 0F);
            assertSame(seed, spit.getStackInSlot(0).getItem());
            hopper.setInventorySlotContents(0, null);
            assertTrue(TileEntityHopper.func_145891_a(hopper));
            spit.updateEntity();
            assertNull(spit.getStackInSlot(0));
            assertFalse(spit.hasCookingProject());
            assertEquals(0F, spit.progress, 0F);
            assertSame(seed, hopper.getStackInSlot(0).getItem());
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest
    public static void invalidSavedProgressCannotFinishOrStallCooking(GameTestHelper helper) {
        Stations.begin(helper);
        try {
            reload(
                    tx -> tx.add(
                            MFRecipes.COOKING,
                            id("cooking", "saved"),
                            CookRecipe.builder(Input.of(seed), new ItemStack(flour)).temperature(50, 500).time(3)
                                    .canBurn(false).build(),
                            0));
            TileEntityRoast spit = place(new TileEntityRoast());
            spit.setInventorySlotContents(0, new ItemStack(seed));
            NBTTagCompound saved = new NBTTagCompound();
            spit.writeToNBT(saved);
            for (float value : new float[] { Float.NaN, Float.POSITIVE_INFINITY, -1F, 3F, 999F }) {
                saved.setFloat("Progress", value);
                spit.readFromNBT(saved);
                spit.cook(100);
                assertEquals(1F, spit.progress, 0F);
                assertSame(seed, spit.getStackInSlot(0).getItem());
            }
            spit.cook(200);
            assertSame(flour, spit.getStackInSlot(0).getItem());
        } finally {
            Stations.end();
        }
        helper.succeed();
    }
}
