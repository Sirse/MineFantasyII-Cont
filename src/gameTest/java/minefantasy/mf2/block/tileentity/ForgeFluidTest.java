package minefantasy.mf2.block.tileentity;

import static minefantasy.mf2.block.tileentity.Stations.*;
import static minefantasy.mf2.gametest.Assert.*;

import net.minecraft.block.Block;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;
import net.minecraftforge.fluids.FluidContainerRegistry;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.ItemFluidContainer;
import net.minecraftforge.fluids.TileFluidHandler;

import com.gtnewhorizons.horizonqa.api.GameTestHelper;
import com.gtnewhorizons.horizonqa.api.TestPos;
import com.gtnewhorizons.horizonqa.api.annotation.GameTest;
import com.gtnewhorizons.horizonqa.api.annotation.GameTestHolder;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import minefantasy.mf2.api.heating.TongsHelper;
import minefantasy.mf2.api.helpers.FluidContainers;
import minefantasy.mf2.api.tool.ILighter;
import minefantasy.mf2.block.list.BlockListMF;
import minefantasy.mf2.block.tileentity.decor.TileEntityTrough;
import minefantasy.mf2.fluid.FluidsMF;
import minefantasy.mf2.gametest.Modders;
import minefantasy.mf2.gametest.Overrides;
import minefantasy.mf2.item.ItemFilledMould;
import minefantasy.mf2.item.food.FoodListMF;
import minefantasy.mf2.item.heatable.ItemHeated;
import minefantasy.mf2.item.list.ComponentListMF;
import minefantasy.mf2.item.list.ToolListMF;

/**
 * The trough and the kitchen bench as Forge tanks, met the way pipes meet them, and water drawn and quenched from any
 * tank or a cauldron.
 */
@GameTestHolder("minefantasy2")
public class ForgeFluidTest {

    private ForgeFluidTest() {}

    private static final ForgeDirection ANY = ForgeDirection.UNKNOWN;

    private static FluidStack water(int amount) {
        return new FluidStack(FluidRegistry.WATER, amount);
    }

    private static int amount(FluidStack stack) {
        return stack == null ? 0 : stack.amount;
    }

    private static TileEntityTrough placedTrough(GameTestHelper helper) {
        helper.setBlock(1, 1, 3, BlockListMF.trough_wood);
        TestPos at = helper.absolute(1, 1, 3);
        return (TileEntityTrough) world().getTileEntity(at.x(), at.y(), at.z());
    }

    // region trough

    @GameTest
    public static void aPipeFillsAndDrainsTheTroughExactly(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        try {
            TileEntityTrough trough = place(new TileEntityTrough());
            assertEquals("a simulated fill was not offered", 100, trough.fill(ANY, water(100), false));
            assertNull("a simulated fill changed the trough", trough.getTankInfo(ANY)[0].fluid);
            for (int i = 0; i < 10; i++) {
                assertEquals(10, trough.fill(ANY, water(10), true));
            }
            assertEquals("100 mB is not one unit and a remainder", 1, trough.fill);
            assertEquals(100, amount(trough.getTankInfo(ANY)[0].fluid));
            assertEquals("a simulated drain", 100, amount(trough.drain(ANY, 1000, false)));
            assertEquals(100, amount(trough.drain(ANY, water(1000), true)));
            assertNull("an empty trough gave water", trough.drain(ANY, 1, true));
            assertEquals(0, trough.fill);
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest
    public static void theTroughTakesAndGivesOnlyWater(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        try {
            TileEntityTrough trough = place(new TileEntityTrough());
            trough.fill = 16;
            assertEquals("lava was taken", 0, trough.fill(ANY, new FluidStack(FluidRegistry.LAVA, 1000), true));
            assertNull("water was given as lava", trough.drain(ANY, new FluidStack(FluidRegistry.LAVA, 1000), true));
            assertEquals(0, trough.fill(ANY, null, true));
            assertEquals(0, trough.fill(ANY, water(-5), true));
            assertNull(trough.drain(ANY, -5, true));
            assertFalse(trough.canFill(ANY, FluidRegistry.LAVA));
            assertEquals(16, trough.fill);
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest
    public static void aFullTroughTakesOnlyItsRoom(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        try {
            TileEntityTrough trough = place(new TileEntityTrough());
            int capacity = trough.getTankInfo(ANY)[0].capacity;
            assertEquals(capacity, trough.fill(ANY, water(capacity + 500), true));
            assertEquals(trough.getCapacity(), trough.fill);
            assertEquals("a full trough took water", 0, trough.fill(ANY, water(1), true));
            assertEquals("a full trough is not at 15", 15, trough.comparatorSignal());
            trough.drain(ANY, capacity, true);
            assertEquals("an empty trough gives a signal", 0, trough.comparatorSignal());
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    /** Water a pipe poured in marks the chunk for saving and is saved to the drop. */
    @GameTest
    public static void pipedWaterIsSaved(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        try {
            TileEntityTrough trough = placedTrough(helper);
            world().getChunkFromBlockCoords(trough.xCoord, trough.zCoord).isModified = false;
            trough.fill(ANY, water(1100), true);
            assertTrue(
                    "piped water did not mark the chunk for saving",
                    world().getChunkFromBlockCoords(trough.xCoord, trough.zCoord).isModified);
            NBTTagCompound nbt = new NBTTagCompound();
            trough.writeToNBT(nbt);
            TileEntityTrough loaded = new TileEntityTrough();
            loaded.readFromNBT(nbt);
            assertEquals(1100, amount(loaded.getTankInfo(ANY)[0].fluid));
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    /** A jug is a Forge container of 250 mB: four trough units, as four jugs are filled from one bucket. */
    @GameTest
    public static void aJugIsAQuarterBucket(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        try {
            FluidStack inside = FluidContainerRegistry.getFluidForFilledItem(new ItemStack(FoodListMF.jug_water));
            assertNotNull("the jug is not a Forge container", inside);
            assertEquals(250, inside.amount);
            TileEntityTrough trough = place(new TileEntityTrough());
            FakePlayer player = Modders.fresh(helper, Modders.SMITH);
            player.setCurrentItemOrArmor(0, new ItemStack(FoodListMF.jug_water));
            assertTrue(trough.interact(player, player.getHeldItem()));
            assertEquals("a jug is not four units", 4, trough.fill);
            assertSame(FoodListMF.jug_empty, player.getHeldItem().getItem());
            assertTrue(trough.interact(player, player.getHeldItem()));
            assertSame(FoodListMF.jug_water, player.getHeldItem().getItem());
            assertEquals(0, trough.fill);
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    // endregion

    // region kitchen bench

    @GameTest
    public static void aPipeWashesTheBenchOnlyWhileDirty(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        try {
            TileEntityKitchenBench bench = place(new TileEntityKitchenBench());
            bench.setDirtyMax(50F);
            assertEquals("a clean bench took water", 0, bench.fill(ANY, water(1000), true));
            bench.dirtyProgress = 80F;
            assertEquals("a simulated fill", 500, bench.fill(ANY, water(1000), false));
            assertEquals("a simulated fill washed", 80F, bench.dirtyProgress, 0F);
            assertEquals("a partial wash was refused", 249, bench.fill(ANY, water(249), true));
            assertEquals("a partial wash cleaned the bench", 80F, bench.dirtyProgress, 0F);
            assertEquals("lava washed", 0, bench.fill(ANY, new FluidStack(FluidRegistry.LAVA, 1000), true));
            assertEquals("more than cleans it was taken", 251, bench.fill(ANY, water(1000), true));
            assertEquals(0F, bench.dirtyProgress, 0F);
            assertNull("the bench gave water", bench.drain(ANY, 1000, true));
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    // endregion

    @GameTest
    public static void smallPipedPortionsAccumulateAndSave(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        try {
            TileEntityKitchenBench bench = place(new TileEntityKitchenBench());
            world().setTileEntity(bench.xCoord, bench.yCoord, bench.zCoord, bench);
            bench.dirtyProgress = 80F;
            world().getChunkFromBlockCoords(bench.xCoord, bench.zCoord).isModified = false;
            assertEquals(100, bench.fill(ANY, water(100), false));
            assertNull(bench.getTankInfo(ANY)[0].fluid);
            assertFalse(world().getChunkFromBlockCoords(bench.xCoord, bench.zCoord).isModified);
            assertEquals(100, bench.fill(ANY, water(100), true));
            assertTrue(world().getChunkFromBlockCoords(bench.xCoord, bench.zCoord).isModified);
            NBTTagCompound saved = new NBTTagCompound();
            bench.writeToNBT(saved);
            TileEntityKitchenBench loaded = place(new TileEntityKitchenBench());
            loaded.readFromNBT(saved);
            assertEquals(100, amount(loaded.getTankInfo(ANY)[0].fluid));
            assertEquals(100, loaded.fill(ANY, water(100), true));
            assertEquals(80F, loaded.dirtyProgress, 0F);
            assertEquals(100, loaded.fill(ANY, water(100), true));
            assertTrue("accumulated water did not wash", loaded.dirtyProgress < 80F);
            int accepted = 300;
            for (int i = 0; i < 100; i++) {
                accepted += loaded.fill(ANY, water(100), true);
            }
            assertEquals("the pipe overpaid", 500, accepted);
            assertEquals(0F, loaded.dirtyProgress, 0F);
            assertNull(loaded.getTankInfo(ANY)[0].fluid);
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    // region drawing and quenching

    @GameTest
    public static void changingContainerCannotMoveWater(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        try {
            FakePlayer smith = Modders.fresh(helper, Modders.SMITH);
            TileEntityTrough trough = placedTrough(helper);
            trough.fill = 4;
            ItemFluidContainer liar = new ItemFluidContainer(0, 1000) {

                @Override
                public int fill(ItemStack stack, FluidStack offered, boolean commit) {
                    return commit ? 1 : super.fill(stack, offered, false);
                }

                @Override
                public FluidStack drain(ItemStack stack, int max, boolean commit) {
                    return commit ? water(1) : super.drain(stack, max, false);
                }

                @Override
                public FluidStack getFluid(ItemStack stack) {
                    return stack.getItemDamage() == 0 ? null : water(250);
                }
            };
            for (int damage = 0; damage <= 1; damage++) {
                ItemStack held = new ItemStack(liar, 1, damage);
                smith.setCurrentItemOrArmor(0, held);
                assertEquals(0, FluidContainers.exchange(smith, trough, ANY));
                assertTrue(smith.getHeldItem() == held);
                assertEquals(4, trough.fill);
            }
            smith.setCurrentItemOrArmor(0, new ItemStack(Items.water_bucket));
            assertEquals(1000, FluidContainers.exchange(smith, trough, ANY));
            assertEquals(20, trough.fill);
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest
    public static void tankExchangeRollsBackShortTransfers(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        try {
            FakePlayer smith = Modders.fresh(helper, Modders.SMITH);
            TileFluidHandler tank = new TileFluidHandler() {

                @Override
                public int fill(ForgeDirection side, FluidStack offered, boolean commit) {
                    if (commit && offered.amount == 1000) return super.fill(side, water(500), true);
                    return super.fill(side, offered, commit);
                }
            };
            smith.setCurrentItemOrArmor(0, new ItemStack(Items.water_bucket));
            assertEquals(0, FluidContainers.exchange(smith, tank, ANY));
            assertTrue(smith.getHeldItem().getItem() == Items.water_bucket);
            assertEquals(0, amount(tank.drain(ANY, 1000, false)));
            ChangingTank shortTank = new ChangingTank();
            shortTank.actual = water(500);
            smith.setCurrentItemOrArmor(0, new ItemStack(Items.bucket));
            assertEquals(0, FluidContainers.exchange(smith, shortTank, ANY));
            assertTrue(smith.getHeldItem().getItem() == Items.bucket);
            assertEquals(500, amount(shortTank.refund));
            shortTank.actual = water(1000);
            assertEquals(1000, FluidContainers.exchange(smith, shortTank, ANY));
            assertTrue(smith.getHeldItem().getItem() == Items.water_bucket);
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest
    public static void crucibleChecksSpaceBeforeTakingMetal(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        MouldWatch watch = new MouldWatch();
        watch.cancel = 4;
        MinecraftForge.EVENT_BUS.register(watch);
        try {
            TestPos at = helper.absolute(1, 1, 1);
            helper.setBlock(1, 1, 1, BlockListMF.crucible);
            TileEntityCrucible tile = (TileEntityCrucible) world().getTileEntity(at.x(), at.y(), at.z());
            int out = tile.getSizeInventory() - 1;
            tile.setInventorySlotContents(out, new ItemStack(Items.iron_ingot, 2));
            FakePlayer smith = Modders.fresh(helper, Modders.SMITH);
            for (int i = 0; i < smith.inventory.mainInventory.length; i++)
                smith.inventory.setInventorySlotContents(i, new ItemStack(Items.stick, 64));
            ItemStack empty = new ItemStack(ComponentListMF.ingot_mould, 2);
            smith.setCurrentItemOrArmor(0, empty);
            activateTop(BlockListMF.crucible, at, smith);
            assertEquals(2, empty.stackSize);
            assertEquals(2, tile.getStackInSlot(out).stackSize);
            smith.inventory.setInventorySlotContents(12, null);
            try (Overrides ignored = new Overrides().set(() -> world().isRemote, v -> world().isRemote = v, true)) {
                activateTop(BlockListMF.crucible, at, smith);
                assertEquals(2, empty.stackSize);
                assertEquals(2, tile.getStackInSlot(out).stackSize);
            }
            activateTop(BlockListMF.crucible, at, smith);
            assertEquals(1, empty.stackSize);
            assertEquals(1, tile.getStackInSlot(out).stackSize);
            assertEquals(0, dropped(ComponentListMF.ingot_mould_filled));
            activateTop(BlockListMF.crucible, at, smith);
            assertTrue(tile.getStackInSlot(out) == null);
            for (ItemStack filled : new ItemStack[] { smith.getHeldItem(), smith.inventory.getStackInSlot(12) }) {
                assertTrue(filled.getItem() == ComponentListMF.ingot_mould_filled);
                ItemStack metal = ((ItemFilledMould) filled.getItem()).getHeldItem(filled);
                assertTrue(metal.getItem() == Items.iron_ingot);
                assertEquals(1, metal.stackSize);
            }
        } finally {
            MinecraftForge.EVENT_BUS.unregister(watch);
            Stations.end();
        }
        helper.succeed();
    }

    public static final class CancelJug {

        int attempts;

        @SubscribeEvent
        public void onDrop(EntityJoinWorldEvent event) {
            if (!(event.entity instanceof EntityItem)) return;
            ItemStack stack = ((EntityItem) event.entity).getEntityItem();
            if (stack.getItem() != FoodListMF.jug_water) return;
            if (++attempts <= 2) {
                stack.stackSize = 0;
                event.setCanceled(true);
            }
        }
    }

    @GameTest
    public static void jugSurvivesRejectedDrops(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        CancelJug watch = new CancelJug();
        try (Overrides ignored = new Overrides().listen(watch)) {
            TestPos at = helper.absolute(1, 1, 1);
            helper.setBlock(1, 1, 1, Blocks.cauldron);
            world().setBlockMetadataWithNotify(at.x(), at.y(), at.z(), 3, 2);
            FakePlayer player = Modders.fresh(helper, Modders.SMITH);
            player.setPositionAndRotation(at.x() + .5, at.y() + 2, at.z() + .5, 0F, 90F);
            ItemStack empty = new ItemStack(FoodListMF.jug_empty, 2);
            for (int i = 0; i < player.inventory.mainInventory.length; i++)
                player.inventory.setInventorySlotContents(i, new ItemStack(Items.stick, 64));
            player.setCurrentItemOrArmor(0, empty);
            empty.getItem().onItemRightClick(empty, world(), player);
            assertEquals(2, empty.stackSize);
            assertEquals(3, world().getBlockMetadata(at.x(), at.y(), at.z()));
            player.inventory.setInventorySlotContents(12, null);
            empty.getItem().onItemRightClick(empty, world(), player);
            assertEquals(1, empty.stackSize);
            assertSame(FoodListMF.jug_water, player.inventory.getStackInSlot(12).getItem());
            ItemStack last = empty.getItem().onItemRightClick(empty, world(), player);
            assertSame(FoodListMF.jug_water, last.getItem());
            assertEquals(1, last.stackSize);
            empty.getItem().onItemRightClick(empty, world(), player);
            assertEquals(2, watch.attempts);
            assertEquals(1, world().getBlockMetadata(at.x(), at.y(), at.z()));
            empty = new ItemStack(FoodListMF.jug_empty);
            player.setCurrentItemOrArmor(0, empty);
            empty.getItem().onItemRightClick(empty, world(), player);
            assertEquals(0, empty.stackSize);
            assertEquals(1, dropped(FoodListMF.jug_water));
            assertEquals(0, world().getBlockMetadata(at.x(), at.y(), at.z()));
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest
    public static void firepitUsesServerIgnition(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        try {
            helper.setBlock(1, 1, 1, BlockListMF.firepit);
            TestPos at = helper.absolute(1, 1, 1);
            TileEntityFirepit pit = helper.assertTileEntityPresent(TileEntityFirepit.class, 1, 1, 1);
            pit.fuel = 200;
            FakePlayer smith = Modders.fresh(helper, Modders.SMITH);
            TestLighter lighter = new TestLighter();
            ItemStack tool = new ItemStack(lighter.setMaxDamage(16));
            smith.setCurrentItemOrArmor(0, tool);
            try (Overrides ignored = new Overrides().set(() -> world().isRemote, v -> world().isRemote = v, true)) {
                activateTop(BlockListMF.firepit, at, smith);
                assertEquals(0, lighter.rolls);
                assertFalse(pit.isLit());
            }
            activateTop(BlockListMF.firepit, at, smith);
            assertFalse(pit.isLit());
            assertEquals(0, tool.getItemDamage());
            activateTop(BlockListMF.firepit, at, smith);
            assertTrue(pit.isBurning());
            activateTop(BlockListMF.firepit, at, smith);
            assertEquals(2, lighter.rolls);
            assertEquals(1, tool.getItemDamage());
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    private static final class TestLighter extends Item implements ILighter {

        int rolls;

        public boolean canLight() {
            return true;
        }

        public double getChance() {
            return ++rolls == 1 ? 0D : 1D;
        }
    }

    @GameTest
    public static void onlyServerRollsAndWearsLighter(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        try {
            TestPos at = helper.absolute(1, 1, 1);
            helper.setBlock(1, 1, 1, BlockListMF.forge);
            FakePlayer smith = Modders.fresh(helper, Modders.SMITH);
            TestLighter lighter = new TestLighter();
            ItemStack tool = new ItemStack(lighter.setMaxDamage(16));
            smith.setCurrentItemOrArmor(0, tool);
            TileEntityForge tile = (TileEntityForge) world().getTileEntity(at.x(), at.y(), at.z());
            tile.setInventorySlotContents(0, new ItemStack(Items.iron_ingot, 3));
            try (Overrides ignored = new Overrides().set(() -> world().isRemote, v -> world().isRemote = v, true)) {
                activateTop(BlockListMF.forge, at, smith);
                assertEquals(0, lighter.rolls);
                assertFalse(tile.isLit());
            }
            activateTop(BlockListMF.forge, at, smith);
            assertEquals(1, lighter.rolls);
            assertEquals(0, tool.getItemDamage());
            assertFalse(tile.isLit());
            activateTop(BlockListMF.forge, at, smith);
            assertEquals(2, lighter.rolls);
            assertEquals(1, tool.getItemDamage());
            assertSame(BlockListMF.forge_active, world().getBlock(at.x(), at.y(), at.z()));
            assertEquals(
                    3,
                    ((TileEntityForge) world().getTileEntity(at.x(), at.y(), at.z())).getStackInSlot(0).stackSize);
            helper.setBlock(1, 1, 1, BlockListMF.forge_metal);
            tool = new ItemStack(Items.flint_and_steel);
            smith.setCurrentItemOrArmor(0, tool);
            activateTop(BlockListMF.forge_metal, at, smith);
            assertEquals(0, tool.getItemDamage());
            assertSame(BlockListMF.forge_metal, world().getBlock(at.x(), at.y(), at.z()));
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    public static final class MouldWatch {

        int cancel;

        @SubscribeEvent
        public void onDrop(EntityJoinWorldEvent event) {
            if (!(event.entity instanceof EntityItem)) return;
            ItemStack stack = ((EntityItem) event.entity).getEntityItem();
            int bit = stack.getItem() == Items.iron_ingot ? 1 : stack.getItem() == ComponentListMF.ingot_mould ? 2 : 0;
            if (stack.getItem() == ComponentListMF.ingot_mould_filled) bit = 4;
            if ((cancel & bit) != 0) {
                stack.stackSize = 0;
                event.setCanceled(true);
            }
        }
    }

    @GameTest
    public static void mouldReturnsEachCancelledOutputOnce(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        MouldWatch watch = new MouldWatch();
        MinecraftForge.EVENT_BUS.register(watch);
        try {
            TestPos at = helper.absolute(1, 1, 1);
            helper.setBlock(1, 1, 1, Blocks.cauldron);
            FakePlayer smith = Modders.fresh(helper, Modders.SMITH);
            smith.setPositionAndRotation(at.x() + .5, at.y() + 2, at.z() + .5, 0F, 90F);
            for (int mask = 0; mask <= 3; mask++) {
                watch.cancel = mask;
                world().setBlockMetadataWithNotify(at.x(), at.y(), at.z(), 3, 2);
                ItemStack source = ItemFilledMould.createMould(new ItemStack(Items.iron_ingot, 2));
                smith.setCurrentItemOrArmor(0, source);
                int metal = dropped(Items.iron_ingot), mould = dropped(ComponentListMF.ingot_mould);
                ItemStack result = source.getItem().onItemRightClick(source, world(), smith);
                assertEquals(0, source.stackSize);
                source.getItem().onItemRightClick(source, world(), smith);
                assertEquals(2, world().getBlockMetadata(at.x(), at.y(), at.z()));
                assertEquals((mask & 1) == 0 ? 2 : 0, dropped(Items.iron_ingot) - metal);
                assertEquals((mask & 2) == 0 ? 1 : 0, dropped(ComponentListMF.ingot_mould) - mould);
                if ((mask & 1) != 0) {
                    assertTrue(result.getItem() == Items.iron_ingot);
                    assertEquals(2, result.stackSize);
                }
                int returned = 0;
                for (ItemStack stack : smith.inventory.mainInventory)
                    if (stack != null && stack.getItem() == ComponentListMF.ingot_mould) returned += stack.stackSize;
                assertEquals(Math.max(0, mask - 1), returned);
            }
        } finally {
            MinecraftForge.EVENT_BUS.unregister(watch);
            Stations.end();
        }
        helper.succeed();
    }

    private static void activateTop(Block block, TestPos at, FakePlayer player) {
        block.onBlockActivated(world(), at.x(), at.y(), at.z(), player, 1, .5F, 1F, .5F);
    }

    @GameTest
    public static void tongsTransferWholeStacksOnTheServer(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        try {
            FakePlayer smith = Modders.fresh(helper, Modders.SMITH);
            TestPos at = helper.absolute(1, 1, 1);
            for (Block block : new Block[] { BlockListMF.forge, BlockListMF.anvilStone }) {
                helper.setBlock(1, 1, 1, block);
                TileEntityStation station = (TileEntityStation) world().getTileEntity(at.x(), at.y(), at.z());
                int output = block == BlockListMF.forge ? 0 : station.getSizeInventory() - 1;
                ItemStack tongs = new ItemStack(ToolListMF.tongsStone);
                smith.setCurrentItemOrArmor(0, tongs);
                ItemStack hot = ItemHeated.createHotItem(new ItemStack(Items.iron_ingot, 3), 800);
                station.setInventorySlotContents(output, hot);
                try (Overrides ignored = new Overrides().set(() -> world().isRemote, v -> world().isRemote = v, true)) {
                    activateTop(block, at, smith);
                    assertTrue(station.getStackInSlot(output) == hot);
                    assertFalse(TongsHelper.hasHeldItem(tongs));
                }
                activateTop(block, at, smith);
                assertTrue(station.getStackInSlot(output) == null);
                assertEquals(3, TongsHelper.getHeldItem(tongs).stackSize);
                if (output > 0) station.setInventorySlotContents(0, new ItemStack(Items.stick));
                try (Overrides ignored = new Overrides().set(() -> world().isRemote, v -> world().isRemote = v, true)) {
                    activateTop(block, at, smith);
                    assertTrue(station.getStackInSlot(output == 0 ? 0 : 1) == null);
                    assertTrue(TongsHelper.hasHeldItem(tongs));
                }
                activateTop(block, at, smith);
                assertFalse(TongsHelper.hasHeldItem(tongs));
                assertEquals(1, tongs.getItemDamage());
                assertEquals(3, station.getStackInSlot(output == 0 ? 0 : 1).stackSize);
                if (output > 0) assertTrue(station.getStackInSlot(0).getItem() == Items.stick);
            }
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    public static final class ChangingTank extends TileFluidHandler {

        FluidStack actual, refund;

        @Override
        public FluidStack drain(ForgeDirection side, int amount, boolean commit) {
            return commit ? actual : water(amount);
        }

        @Override
        public FluidStack drain(ForgeDirection side, FluidStack wanted, boolean commit) {
            return drain(side, wanted.amount, commit);
        }

        @Override
        public int fill(ForgeDirection side, FluidStack stack, boolean commit) {
            if (commit) refund = stack.copy();
            return stack.amount;
        }
    }

    @GameTest
    public static void tankMustDeliverThePromisedFluid(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        TestPos at = helper.absolute(1, 1, 1);
        int x = at.x(), y = at.y(), z = at.z();
        try {
            FakePlayer smith = Modders.fresh(helper, Modders.SMITH);
            helper.setBlock(1, 1, 1, Blocks.chest);
            ChangingTank tank = new ChangingTank();
            world().setTileEntity(x, y, z, tank);
            int cost = TongsHelper.QUENCH_FLUID;
            for (FluidStack actual : new FluidStack[] { null, water(cost - 1),
                    new FluidStack(FluidRegistry.LAVA, cost) }) {
                tank.actual = actual;
                tank.refund = null;
                assertTrue(TongsHelper.findQuench(world(), x, y, z, smith) == null);
                assertEquals(amount(actual), amount(tank.refund));
                if (actual != null) assertTrue(actual.isFluidEqual(tank.refund));
                tank.refund = null;
                assertFalse(TongsHelper.drawWater(world(), x, y, z, cost, smith));
                assertEquals(amount(actual), amount(tank.refund));
            }
            tank.actual = water(cost);
            tank.refund = null;
            assertTrue(TongsHelper.findQuench(world(), x, y, z, smith) != null);
            assertTrue(TongsHelper.drawWater(world(), x, y, z, cost, smith));
            assertTrue(tank.refund == null);
        } finally {
            world().removeTileEntity(x, y, z);
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest
    public static void troughPreviewDoesNotSpendWater(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        try {
            TileEntityTrough trough = placedTrough(helper);
            trough.fill = 1;
            try (Overrides ignored = new Overrides().set(() -> world().isRemote, v -> world().isRemote = v, true)) {
                assertTrue(trough.quench() == 0F);
                assertEquals(1, trough.fill);
            }
            assertTrue(trough.quench() == 0F);
            assertEquals(0, trough.fill);
            assertTrue(trough.quench() < 0F);
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest
    public static void handQuenchOnlyConsumesOnServer(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        try {
            TestPos at = helper.absolute(1, 1, 1);
            helper.setBlock(1, 1, 1, Blocks.cauldron);
            world().setBlockMetadataWithNotify(at.x(), at.y(), at.z(), 3, 2);
            FakePlayer player = Modders.fresh(helper, Modders.SMITH);
            player.setPositionAndRotation(at.x() + .5, at.y() + 2, at.z() + .5, 0F, 90F);
            ItemStack hot = ItemHeated.createHotItem(new ItemStack(Items.iron_ingot, 3), 800);
            player.setCurrentItemOrArmor(0, hot);
            try (Overrides ignored = new Overrides().set(() -> world().isRemote, v -> world().isRemote = v, true)) {
                assertTrue(hot.getItem().onItemRightClick(hot, world(), player) == hot);
                assertEquals(3, hot.stackSize);
            }
            ItemStack result = hot.getItem().onItemRightClick(hot, world(), player);
            assertTrue(result.getItem() == Items.iron_ingot);
            assertEquals(3, result.stackSize);
            assertEquals(0, hot.stackSize);
            hot.getItem().onItemRightClick(hot, world(), player);
            assertEquals(2, world().getBlockMetadata(at.x(), at.y(), at.z()));
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    public static final class DropWatch {

        final ItemStack tongs = new ItemStack(ToolListMF.tongsStone);
        int attempts;

        @SubscribeEvent
        public void onDrop(EntityJoinWorldEvent event) {
            if (!(event.entity instanceof EntityItem)) return;
            ItemStack stack = ((EntityItem) event.entity).getEntityItem();
            if (stack.getItem() != Items.iron_ingot) return;
            assertFalse(TongsHelper.hasHeldItem(tongs));
            if (++attempts <= 2) {
                stack.stackSize = 1;
                event.setCanceled(true);
            }
        }
    }

    @GameTest
    public static void cancelledQuenchDropKeepsTheCooledStack(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        DropWatch watch = new DropWatch();
        MinecraftForge.EVENT_BUS.register(watch);
        try {
            TestPos at = helper.absolute(1, 1, 1);
            helper.setBlock(1, 1, 1, Blocks.cauldron);
            world().setBlockMetadataWithNotify(at.x(), at.y(), at.z(), 3, 2);
            FakePlayer player = Modders.fresh(helper, Modders.SMITH);
            player.setPositionAndRotation(at.x() + .5, at.y() + 2, at.z() + .5, 0F, 90F);
            ItemStack tongs = watch.tongs;
            ItemStack hot = ItemHeated.createHotItem(new ItemStack(Items.iron_ingot, 3), 800);
            assertTrue(TongsHelper.trySetHeldItem(tongs, hot));
            assertFalse(TongsHelper.trySetHeldItem(tongs, hot));
            player.setCurrentItemOrArmor(0, tongs);
            for (int i = 1; i <= 2; i++) {
                tongs.getItem().onItemRightClick(tongs, world(), player);
                assertEquals(i, watch.attempts);
                ItemStack held = TongsHelper.getHeldItem(tongs);
                assertTrue(held.getItem() == Items.iron_ingot);
                assertEquals(3, held.stackSize);
                assertEquals(0, tongs.getItemDamage());
            }
            tongs.getItem().onItemRightClick(tongs, world(), player);
            tongs.getItem().onItemRightClick(tongs, world(), player);
            assertFalse(TongsHelper.hasHeldItem(tongs));
            assertEquals(3, watch.attempts);
            assertEquals(3, dropped(Items.iron_ingot));
            assertEquals(1, tongs.getItemDamage());
            assertEquals(2, world().getBlockMetadata(at.x(), at.y(), at.z()));
        } finally {
            MinecraftForge.EVENT_BUS.unregister(watch);
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest
    public static void aJugDrawsAQuarterBucketFromATank(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        try {
            TileEntityTrough trough = placedTrough(helper);
            trough.fill = 6;
            int x = trough.xCoord, y = trough.yCoord, z = trough.zCoord;
            assertTrue(TongsHelper.drawWater(world(), x, y, z, FluidsMF.JUG, Modders.fresh(helper, Modders.SMITH)));
            assertEquals("a jug did not take four units", 2, trough.fill);
            assertFalse(
                    "a jug was filled from too little",
                    TongsHelper.drawWater(world(), x, y, z, 250, Modders.fresh(helper, Modders.SMITH)));
            assertEquals(2, trough.fill);
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest
    public static void aCauldronIsNotEndless(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        try {
            TestPos at = helper.absolute(2, 1, 3);
            world().setBlock(at.x(), at.y(), at.z(), Blocks.cauldron, 3, 2);
            assertTrue(
                    TongsHelper.drawWater(world(), at.x(), at.y(), at.z(), 250, Modders.fresh(helper, Modders.SMITH)));
            assertEquals("drawing left the cauldron full", 2, world().getBlockMetadata(at.x(), at.y(), at.z()));
            assertTrue(
                    TongsHelper.findQuench(world(), at.x(), at.y(), at.z(), Modders.fresh(helper, Modders.SMITH))
                            != null);
            assertEquals("quenching left the cauldron as it was", 1, world().getBlockMetadata(at.x(), at.y(), at.z()));
            TongsHelper.findQuench(world(), at.x(), at.y(), at.z(), Modders.fresh(helper, Modders.SMITH));
            assertFalse(
                    "an empty cauldron gave water",
                    TongsHelper.drawWater(world(), at.x(), at.y(), at.z(), 250, Modders.fresh(helper, Modders.SMITH)));
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    /** A jug filled from a water block leaves it, as a bottle does; quenching still boils it away. */
    @GameTest
    public static void aJugLeavesTheWaterBlock(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        try {
            TestPos at = helper.absolute(3, 1, 3);
            world().setBlock(at.x(), at.y(), at.z(), Blocks.water, 0, 2);
            assertTrue(
                    TongsHelper.drawWater(world(), at.x(), at.y(), at.z(), 250, Modders.fresh(helper, Modders.SMITH)));
            assertSame("the jug took the water block", Blocks.water, world().getBlock(at.x(), at.y(), at.z()));
            assertTrue(
                    TongsHelper.findQuench(world(), at.x(), at.y(), at.z(), Modders.fresh(helper, Modders.SMITH))
                            != null);
            assertSame(Blocks.air, world().getBlock(at.x(), at.y(), at.z()));
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    // endregion
}
