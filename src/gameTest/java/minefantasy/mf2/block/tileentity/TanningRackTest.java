package minefantasy.mf2.block.tileentity;

import static minefantasy.mf2.block.tileentity.Stations.*;
import static minefantasy.mf2.gametest.Assert.*;
import static minefantasy.mf2.gametest.TestItems.*;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.item.ItemStack;
import net.minecraftforge.common.util.FakePlayer;

import com.gtnewhorizons.horizonqa.api.GameTestHelper;
import com.gtnewhorizons.horizonqa.api.TestPos;
import com.gtnewhorizons.horizonqa.api.annotation.GameTest;
import com.gtnewhorizons.horizonqa.api.annotation.GameTestHolder;

import minefantasy.mf2.api.cooking.CookRecipe;
import minefantasy.mf2.api.crafting.MFRecipeKeys;
import minefantasy.mf2.api.crafting.MFRecipes;
import minefantasy.mf2.api.recipe.Input;
import minefantasy.mf2.api.recipe.ProcessRecipe;
import minefantasy.mf2.api.recipe.RecipeMetadata;
import minefantasy.mf2.block.list.BlockListMF;
import minefantasy.mf2.gametest.Modders;
import minefantasy.mf2.gametest.Overrides;
import minefantasy.mf2.item.list.ToolListMF;

/**
 * The shabby tanning rack may fall apart as it finishes a hide, one time in ten, as the book warns; the leather still
 * comes out. A properly made rack never breaks.
 */
@GameTestHolder("minefantasy2")
public class TanningRackTest {

    private TanningRackTest() {}

    /** A rack whose every roll comes out 0: a shabby one always falls apart, into no planks. */
    private static TileEntityTanningRack rack(GameTestHelper helper, Block block) throws Exception {
        reload(
                tx -> tx.add(
                        MFRecipes.TANNING,
                        id("tanning", "shabby"),
                        ProcessRecipe.of(
                                Input.of(seed),
                                new ItemStack(flour),
                                RecipeMetadata.builder().put(MFRecipeKeys.TIME, 0.1F).build()),
                        0));
        helper.setBlock(1, 1, 1, block);
        TileEntityTanningRack rack = helper.assertTileEntityPresent(TileEntityTanningRack.class, 1, 1, 1);
        rack.rand = new Random() {

            @Override
            public int nextInt(int bound) {
                return 0;
            }
        };
        rack.setInventorySlotContents(0, new ItemStack(seed));
        rack.updateRecipe();
        return rack;
    }

    private static void cut(GameTestHelper helper, TileEntityTanningRack rack) {
        FakePlayer tanner = Modders.fresh(helper, Modders.SMITH);
        tanner.inventory.currentItem = 0;
        tanner.inventory.setInventorySlotContents(0, new ItemStack(ToolListMF.knifeStone));
        rack.interact(tanner, false, false);
    }

    private static void batches(float time) {
        reload(tx -> {
            tx.add(
                    MFRecipes.TANNING,
                    id("tanning", "batch"),
                    ProcessRecipe.of(
                            Input.of(emptyCell).amount(2),
                            new ItemStack(flour),
                            RecipeMetadata.builder().put(MFRecipeKeys.TIME, time).build()),
                    0);
            tx.add(
                    MFRecipes.COOKING,
                    id("cooking", "batch"),
                    CookRecipe.builder(Input.of(emptyCell).amount(2), new ItemStack(bar)).temperature(50, 500).time(10)
                            .build(),
                    0);
        });
    }

    @GameTest
    public static void lateHitWorksButReloadDoesNotSpendTheKnife(GameTestHelper helper) {
        Stations.begin(helper);
        try {
            batches(50F);
            helper.setBlock(1, 1, 1, BlockListMF.advTanner);
            TileEntityTanningRack rack = helper.assertTileEntityPresent(TileEntityTanningRack.class, 1, 1, 1);
            FakePlayer user = Modders.fresh(helper, Modders.SMITH);
            user.setCurrentItemOrArmor(0, new ItemStack(emptyCell, 2));
            assertTrue(rack.interact(user, false, false));
            assertNull(user.getHeldItem());
            ItemStack knife = new ItemStack(ToolListMF.knifeStone);
            user.setCurrentItemOrArmor(0, knife);
            user.swingProgress = 0.9F;
            BlockListMF.advTanner.onBlockClicked(helper.getWorld(), rack.xCoord, rack.yCoord, rack.zCoord, user);
            assertTrue(rack.progress > 0);
            int wear = knife.getItemDamage();
            assertTrue(wear > 0);
            batches(75F);
            BlockListMF.advTanner.onBlockClicked(helper.getWorld(), rack.xCoord, rack.yCoord, rack.zCoord, user);
            assertEquals(wear, knife.getItemDamage());
            assertEquals(0F, rack.progress, 0F);
            assertEquals(75F, rack.maxProgress, 0F);
            assertEquals(2, rack.getStackInSlot(0).stackSize);
            rack.interact(user, true, false);
            assertTrue(rack.progress > 0);
            reload(tx -> {});
            rack.interact(user, true, false);
            assertEquals(wear + 1, knife.getItemDamage());
            assertEquals(0F, rack.progress, 0F);
            assertNull(rack.getStackInSlot(1));
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest
    public static void clientClicksLeaveBothBatchesAndToolsAlone(GameTestHelper helper) {
        Stations.begin(helper);
        try {
            batches(50F);
            helper.setBlock(1, 1, 1, BlockListMF.advTanner);
            helper.setBlock(3, 1, 1, BlockListMF.roast);
            TileEntityTanningRack rack = helper.assertTileEntityPresent(TileEntityTanningRack.class, 1, 1, 1);
            TileEntityRoast spit = helper.assertTileEntityPresent(TileEntityRoast.class, 3, 1, 1);
            FakePlayer user = Modders.fresh(helper, Modders.SMITH);
            user.setCurrentItemOrArmor(0, new ItemStack(emptyCell, 5));
            net.minecraft.world.World world = helper.getWorld();
            try (Overrides ignored = new Overrides().set(() -> world.isRemote, value -> world.isRemote = value, true)) {
                assertTrue(rack.interact(user, false, false));
                assertTrue(spit.interact(user));
                assertNull(rack.getStackInSlot(0));
                assertNull(spit.getStackInSlot(0));
                assertEquals(5, user.getHeldItem().stackSize);
            }
            assertTrue(spit.interact(user));
            assertTrue(rack.interact(user, false, false));
            assertEquals(1, user.getHeldItem().stackSize);
            assertEquals(2, rack.getStackInSlot(0).stackSize);
            assertEquals(2, spit.getStackInSlot(0).stackSize);
            user.setCurrentItemOrArmor(0, new ItemStack(ToolListMF.knifeStone));
            try (Overrides ignored = new Overrides().set(() -> world.isRemote, value -> world.isRemote = value, true)) {
                assertTrue(rack.interact(user, true, false));
                assertTrue(rack.interact(user, false, true));
                assertEquals(0, user.getHeldItem().getItemDamage());
                assertEquals(0F, rack.progress, 0F);
                assertSame(emptyCell, rack.getStackInSlot(0).getItem());
            }
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest
    public static void aShabbyRackMayBreakButGivesTheLeather(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        try {
            TileEntityTanningRack rack = rack(helper, BlockListMF.tanner);
            cut(helper, rack);
            TestPos at = helper.absolute(1, 1, 1);
            assertTrue("the shabby rack held", helper.getWorld().isAirBlock(at.x(), at.y(), at.z()));
            assertEquals("the leather was lost with the rack", 1, dropped(flour));
            assertEquals("the hide came back as well", 0, dropped(seed));
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest
    public static void aProperRackNeverBreaks(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        try {
            TileEntityTanningRack rack = rack(helper, BlockListMF.advTanner);
            cut(helper, rack);
            TestPos at = helper.absolute(1, 1, 1);
            assertSame(
                    "the strong rack broke",
                    BlockListMF.advTanner,
                    helper.getWorld().getBlock(at.x(), at.y(), at.z()));
            assertNotNull("the hide was not finished", rack.getStackInSlot(0));
            assertEquals(flour, rack.getStackInSlot(0).getItem());
        } finally {
            Stations.end();
        }
        helper.succeed();
    }
}
