package minefantasy.mf2.block.tileentity;

import static minefantasy.mf2.gametest.Assert.*;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.common.util.FakePlayer;

import com.gtnewhorizons.horizonqa.api.GameTestHelper;
import com.gtnewhorizons.horizonqa.api.TestPos;
import com.gtnewhorizons.horizonqa.api.annotation.GameTest;
import com.gtnewhorizons.horizonqa.api.annotation.GameTestHolder;

import minefantasy.mf2.api.knowledge.ResearchLogic;
import minefantasy.mf2.block.list.BlockListMF;
import minefantasy.mf2.container.ContainerBombBench;
import minefantasy.mf2.container.ContainerCrossbowBench;
import minefantasy.mf2.container.ContainerMF;
import minefantasy.mf2.gametest.Modders;
import minefantasy.mf2.item.gadget.ItemBomb;
import minefantasy.mf2.item.list.ComponentListMF;
import minefantasy.mf2.item.list.CustomToolListMF;
import minefantasy.mf2.item.list.ToolListMF;
import minefantasy.mf2.knowledge.KnowledgeListMF;

/**
 * The bomb bench takes one of each component per bomb, puts the bomb into its output and the pots of the powder and the
 * filling into its spare slot: all of it, or nothing when the output has no room.
 */
@GameTestHolder("minefantasy2")
public class BombBenchTest {

    private BombBenchTest() {}

    private static final int CASE = 0, POWDER = 1, FILLING = 2, FUSE = 3, OUTPUT = 4, SPARE = 5;

    private static int size(ItemStack stack) {
        return stack == null ? 0 : stack.stackSize;
    }

    private static TileEntityBombBench loaded(GameTestHelper helper, int each) {
        helper.setBlock(1, 1, 1, BlockListMF.bombBench);
        TileEntityBombBench bench = helper.assertTileEntityPresent(TileEntityBombBench.class, 1, 1, 1);
        bench.setInventorySlotContents(CASE, new ItemStack(ComponentListMF.bomb_casing, each));
        bench.setInventorySlotContents(POWDER, new ItemStack(ComponentListMF.blackpowder, each));
        bench.setInventorySlotContents(FILLING, new ItemStack(ComponentListMF.shrapnel, each));
        bench.setInventorySlotContents(FUSE, new ItemStack(ComponentListMF.bomb_fuse, each));
        return bench;
    }

    /** One press of the bomb press: the whole work at once. */
    private static void press(GameTestHelper helper, TileEntityBombBench bench) {
        FakePlayer player = Modders.fresh(helper, Modders.SMITH);
        bench.tryCraft(player, true);
    }

    private static int droppedPots(GameTestHelper helper) {
        TestPos at = helper.absolute(1, 1, 1);
        List<?> items = helper.getWorld().getEntitiesWithinAABB(
                EntityItem.class,
                AxisAlignedBB.getBoundingBox(at.x() - 2, at.y() - 2, at.z() - 2, at.x() + 3, at.y() + 3, at.z() + 3));
        int pots = 0;
        for (Object o : items) {
            ItemStack stack = ((EntityItem) o).getEntityItem();
            if (stack.getItem() == ComponentListMF.clay_pot) pots += stack.stackSize;
        }
        return pots;
    }

    @GameTest
    public static void poweredPressSurvivesReloadUntilPowerIsReleased(GameTestHelper helper) {
        TileEntityBombBench bench = loaded(helper, 3);
        helper.setBlock(1, 2, 1, BlockListMF.bombPress);
        TileEntityBombPress press = helper.assertTileEntityPresent(TileEntityBombPress.class, 1, 2, 1);
        helper.setBlock(2, 2, 1, Blocks.redstone_block);
        Chunk chunk = helper.getWorld().getChunkFromBlockCoords(press.xCoord, press.zCoord);
        chunk.isModified = false;
        press.updateEntity();
        assertTrue(chunk.isModified);
        assertEquals(1, size(bench.getStackInSlot(OUTPUT)));
        NBTTagCompound saved = new NBTTagCompound();
        press.writeToNBT(saved);
        TileEntityBombPress restored = new TileEntityBombPress();
        restored.readFromNBT(saved);
        helper.getWorld().setTileEntity(press.xCoord, press.yCoord, press.zCoord, restored);
        assertSame(restored, helper.getWorld().getTileEntity(press.xCoord, press.yCoord, press.zCoord));
        for (int tick = 0; tick < 30; tick++) restored.updateEntity();
        assertEquals(1, size(bench.getStackInSlot(OUTPUT)));
        helper.setBlock(2, 2, 1, Blocks.air);
        chunk.isModified = false;
        for (int tick = 0; tick < 21; tick++) restored.updateEntity();
        assertTrue(chunk.isModified);
        helper.setBlock(2, 2, 1, Blocks.redstone_block);
        restored.updateEntity();
        assertEquals(2, size(bench.getStackInSlot(OUTPUT)));
        assertEquals(1, size(bench.getStackInSlot(CASE)));
        assertEquals(4, size(bench.getStackInSlot(SPARE)));
        helper.succeed();
    }

    @GameTest
    public static void manualPressRequiresResearchAndCannotRepeatARedstoneStroke(GameTestHelper helper) {
        TileEntityBombBench bench = loaded(helper, 2);
        helper.setBlock(1, 2, 1, BlockListMF.bombPress);
        TileEntityBombPress press = helper.assertTileEntityPresent(TileEntityBombPress.class, 1, 2, 1);
        FakePlayer user = Modders.fresh(helper, Modders.NOVICE);
        assertFalse(ResearchLogic.hasInfoUnlocked(user, KnowledgeListMF.bombs));
        press.use(user);
        press.use(null);
        assertEquals(0F, press.animation, 0F);
        assertEquals(2, size(bench.getStackInSlot(CASE)));
        assertNull(bench.getStackInSlot(OUTPUT));
        helper.setBlock(2, 2, 1, Blocks.redstone_block);
        press.updateEntity();
        FakePlayer smith = Modders.fresh(helper, Modders.SMITH);
        ResearchLogic.forceUnlock(smith, KnowledgeListMF.bombs);
        press.use(smith);
        assertEquals(1, size(bench.getStackInSlot(OUTPUT)));
        assertEquals(1, size(bench.getStackInSlot(CASE)));
        helper.succeed();
    }

    @GameTest
    public static void manualPressDoesNotRetryAgainstAChangedGrid(GameTestHelper helper) {
        TileEntityBombBench bench = loaded(helper, 2);
        helper.setBlock(1, 2, 1, BlockListMF.bombPress);
        TileEntityBombPress press = helper.assertTileEntityPresent(TileEntityBombPress.class, 1, 2, 1);
        FakePlayer user = Modders.fresh(helper, Modders.SMITH);
        ResearchLogic.forceUnlock(user, KnowledgeListMF.bombs);
        bench.setInventorySlotContents(OUTPUT, new ItemStack(Items.stick));
        Chunk chunk = helper.getWorld().getChunkFromBlockCoords(press.xCoord, press.zCoord);
        chunk.isModified = false;
        BlockListMF.bombPress
                .onBlockActivated(helper.getWorld(), press.xCoord, press.yCoord, press.zCoord, user, 1, 0, 0, 0);
        assertTrue(chunk.isModified);
        bench.setInventorySlotContents(OUTPUT, null);
        press.use(user);
        assertNull(bench.getStackInSlot(OUTPUT));
        assertEquals(2, size(bench.getStackInSlot(CASE)));
        for (int tick = 0; tick < 21; tick++) press.updateEntity();
        press.use(user);
        assertEquals(1, size(bench.getStackInSlot(OUTPUT)));
        helper.succeed();
    }

    @GameTest
    public static void shiftClickRoutesPartsAndLeavesOutputsAlone(GameTestHelper helper) {
        helper.setBlock(1, 1, 1, BlockListMF.bombBench);
        helper.setBlock(3, 1, 1, BlockListMF.crossbowBench);
        TileEntityBombBench bomb = helper.assertTileEntityPresent(TileEntityBombBench.class, 1, 1, 1);
        TileEntityCrossbowBench bow = helper.assertTileEntityPresent(TileEntityCrossbowBench.class, 3, 1, 1);
        FakePlayer user = Modders.fresh(helper, Modders.SMITH);
        user.inventory.clearInventory(null, -1);
        user.setPosition(bomb.xCoord + .5, bomb.yCoord + 1, bomb.zCoord + .5);
        ContainerMF bombs = new ContainerBombBench(user.inventory, bomb);
        ContainerMF bows = new ContainerCrossbowBench(user.inventory, bow);
        user.inventory.setInventorySlotContents(9, new ItemStack(ComponentListMF.bomb_fuse));
        bombs.slotClick(6, 0, 1, user);
        assertSame(ComponentListMF.bomb_fuse, bomb.getStackInSlot(3).getItem());
        assertNull(user.inventory.getStackInSlot(9));
        user.inventory.setInventorySlotContents(9, new ItemStack(ComponentListMF.cross_arms_basic));
        bows.slotClick(5, 0, 1, user);
        assertSame(ComponentListMF.cross_arms_basic, bow.getStackInSlot(1).getItem());
        assertNull(user.inventory.getStackInSlot(9));
        for (TileEntityAssemblyBench bench : new TileEntityAssemblyBench[] { bomb, bow }) {
            ContainerMF window = bench == bomb ? bombs : bows;
            user.inventory.setInventorySlotContents(9, new ItemStack(Items.stick));
            window.slotClick(bench.getSizeInventory(), 0, 1, user);
            for (int slot = 4; slot < bench.getSizeInventory(); slot++) {
                assertNull(bench.getStackInSlot(slot));
                assertFalse(window.getSlot(slot).isItemValid(new ItemStack(Items.stick)));
            }
        }
        helper.succeed();
    }

    @GameTest
    public static void projectileAssemblyLeavesTheFuseAndReturnsThePot(GameTestHelper helper) {
        TileEntityBombBench bench = loaded(helper, 2);
        bench.setInventorySlotContents(FILLING, null);
        bench.setInventorySlotContents(CASE, new ItemStack(ComponentListMF.bomb_casing_arrow));
        press(helper, bench);
        assertSame(ToolListMF.exploding_arrow, bench.getStackInSlot(OUTPUT).getItem());
        assertEquals(2, size(bench.getStackInSlot(FUSE)));
        assertEquals(1, size(bench.getStackInSlot(POWDER)));
        assertSame(ComponentListMF.clay_pot, bench.getStackInSlot(SPARE).getItem());
        bench.decrStackSize(OUTPUT, 1);
        bench.setInventorySlotContents(FUSE, null);
        bench.setInventorySlotContents(CASE, new ItemStack(ComponentListMF.bomb_casing_bolt));
        press(helper, bench);
        assertSame(ToolListMF.exploding_bolt, bench.getStackInSlot(OUTPUT).getItem());
        assertNull(bench.getStackInSlot(POWDER));
        assertEquals(2, size(bench.getStackInSlot(SPARE)));
        helper.succeed();
    }

    @GameTest
    public static void assemblyResumesAfterSavingButWaitsForOutputSpace(GameTestHelper helper) {
        TileEntityBombBench bomb = loaded(helper, 2);
        helper.setBlock(3, 1, 1, BlockListMF.crossbowBench);
        TileEntityCrossbowBench bow = helper.assertTileEntityPresent(TileEntityCrossbowBench.class, 3, 1, 1);
        bow.setInventorySlotContents(0, new ItemStack(ComponentListMF.crossbow_stock_wood));
        bow.setInventorySlotContents(1, new ItemStack(ComponentListMF.cross_arms_basic));
        FakePlayer user = Modders.fresh(helper, Modders.SMITH);
        user.inventory.currentItem = 0;
        user.inventory.setInventorySlotContents(0, new ItemStack(CustomToolListMF.standard_spanner));
        user.swingProgress = 0.9F;
        ResearchLogic.forceUnlock(user, KnowledgeListMF.bombs);
        ResearchLogic.forceUnlock(user, KnowledgeListMF.crossbows);
        for (TileEntityAssemblyBench bench : new TileEntityAssemblyBench[] { bomb, bow }) {
            Block block = bench.getBlockType();
            block.onBlockClicked(helper.getWorld(), bench.xCoord, bench.yCoord, bench.zCoord, user);
            float work = bench.progress;
            assertTrue(work > 0);
            NBTTagCompound saved = new NBTTagCompound();
            bench.writeToNBT(saved);
            bench.setInventorySlotContents(0, null);
            assertEquals(0F, bench.progress, 0F);
            bench.readFromNBT(saved);
            bench.setInventorySlotContents(OUTPUT, new ItemStack(Items.stick));
            int wear = user.getHeldItem().getItemDamage();
            block.onBlockClicked(helper.getWorld(), bench.xCoord, bench.yCoord, bench.zCoord, user);
            assertEquals(work, bench.progress, 0F);
            assertEquals(wear, user.getHeldItem().getItemDamage());
            assertSame(Items.stick, bench.decrStackSize(OUTPUT, 1).getItem());
            block.onBlockClicked(helper.getWorld(), bench.xCoord, bench.yCoord, bench.zCoord, user);
            assertTrue(bench.progress > work);
            assertTrue(bench.hasRecipe);
        }
        helper.succeed();
    }

    @GameTest
    public static void coveredBenchesAndOldAssemblySaves(GameTestHelper helper) {
        TileEntityBombBench bomb = loaded(helper, 2);
        helper.setBlock(3, 1, 1, BlockListMF.crossbowBench);
        TileEntityCrossbowBench bow = helper.assertTileEntityPresent(TileEntityCrossbowBench.class, 3, 1, 1);
        bow.setInventorySlotContents(0, new ItemStack(ComponentListMF.crossbow_stock_wood));
        bow.setInventorySlotContents(1, new ItemStack(ComponentListMF.cross_arms_basic));
        FakePlayer user = Modders.fresh(helper, Modders.NOVICE);
        user.inventory.setInventorySlotContents(0, new ItemStack(CustomToolListMF.standard_spanner));
        user.swingProgress = 0.9F;
        ResearchLogic.forceUnlock(user, KnowledgeListMF.bombs);
        assertFalse(ResearchLogic.hasInfoUnlocked(user, KnowledgeListMF.crossbows));
        BlockListMF.crossbowBench.onBlockClicked(helper.getWorld(), bow.xCoord, bow.yCoord, bow.zCoord, user);
        assertEquals(0F, bow.progress, 0F);
        ResearchLogic.forceUnlock(user, KnowledgeListMF.crossbows);
        for (TileEntityAssemblyBench bench : new TileEntityAssemblyBench[] { bomb, bow }) {
            NBTTagCompound saved = new NBTTagCompound();
            bench.writeToNBT(saved);
            saved.setFloat("progress", Float.NaN);
            if (bench == bomb) saved.removeTag("maxProgress");
            else saved.setFloat("maxProgress", Float.POSITIVE_INFINITY);
            bench.readFromNBT(saved);
            int x = bench == bomb ? 1 : 3;
            helper.setBlock(x, 2, 1, Blocks.stone);
            bench.getBlockType().onBlockClicked(helper.getWorld(), bench.xCoord, bench.yCoord, bench.zCoord, user);
            bench.getBlockType()
                    .onBlockActivated(helper.getWorld(), bench.xCoord, bench.yCoord, bench.zCoord, user, 1, 0, 0, 0);
            assertEquals(0F, bench.progress, 0F);
            helper.setBlock(x, 2, 1, Blocks.air);
            bench.getBlockType().onBlockClicked(helper.getWorld(), bench.xCoord, bench.yCoord, bench.zCoord, user);
            assertTrue(bench.progress > 0);
            assertEquals(25F, bench.maxProgress, 0F);
            assertNull(bench.getStackInSlot(4));
        }
        helper.succeed();
    }

    @GameTest
    public static void aSpannerWorksOnlyOnTheCurrentBomb(GameTestHelper helper) {
        TileEntityBombBench bench = loaded(helper, 2);
        FakePlayer user = Modders.fresh(helper, Modders.SMITH);
        user.inventory.setInventorySlotContents(0, new ItemStack(CustomToolListMF.standard_spanner));
        user.swingProgress = 0.9F;
        Chunk chunk = helper.getWorld().getChunkFromBlockCoords(bench.xCoord, bench.zCoord);
        chunk.isModified = false;
        assertTrue(bench.tryCraft(user, false));
        assertTrue("late swing did not advance", bench.progress > 0);
        assertTrue("unsaved bomb", chunk.isModified);
        bench.setInventorySlotContents(FILLING, null);
        assertEquals(0F, bench.progress, 0F);
        assertTrue(bench.tryCraft(user, false));
        assertTrue(bench.progress > 0);
        bench.setInventorySlotContents(OUTPUT, new ItemStack(Items.stick));
        float before = bench.progress;
        bench.tryCraft(user, false);
        assertEquals(before, bench.progress, 0F);
        bench.setInventorySlotContents(OUTPUT, null);
        bench.progress = bench.maxProgress - 0.1F;
        bench.tryCraft(user, false);
        assertNotNull(bench.getStackInSlot(OUTPUT));
        assertEquals(1, size(bench.getStackInSlot(POWDER)));
        assertEquals(0F, bench.progress, 0F);
        bench.tryCraft(null, true);
        assertEquals(2, size(bench.getStackInSlot(OUTPUT)));
        assertNull(bench.getStackInSlot(POWDER));
        helper.succeed();
    }

    @GameTest
    public static void aBombTakesOneOfEachAndReturnsThePots(GameTestHelper helper) {
        TileEntityBombBench bench = loaded(helper, 2);
        press(helper, bench);
        ItemStack bomb = bench.getStackInSlot(OUTPUT);
        assertNotNull("no bomb was made", bomb);
        assertTrue(bomb.getItem() instanceof ItemBomb);
        assertEquals(1, bomb.stackSize);
        for (int slot : new int[] { CASE, POWDER, FILLING, FUSE }) {
            assertEquals("slot " + slot + " paid the wrong amount", 1, size(bench.getStackInSlot(slot)));
        }
        assertEquals(ComponentListMF.clay_pot, bench.getStackInSlot(SPARE).getItem());
        assertEquals("powder and filling each return a pot", 2, size(bench.getStackInSlot(SPARE)));

        press(helper, bench);
        assertEquals("the second bomb did not stack", 2, size(bench.getStackInSlot(OUTPUT)));
        for (int slot : new int[] { CASE, POWDER, FILLING, FUSE }) {
            assertNull("slot " + slot + " was not used up", bench.getStackInSlot(slot));
        }
        assertEquals(4, size(bench.getStackInSlot(SPARE)));
        helper.succeed();
    }

    @GameTest
    public static void aTakenOutputMakesNothingAndTakesNothing(GameTestHelper helper) {
        TileEntityBombBench bench = loaded(helper, 2);
        bench.setInventorySlotContents(OUTPUT, new ItemStack(Items.stick));
        press(helper, bench);
        assertEquals("the output was replaced", Items.stick, bench.getStackInSlot(OUTPUT).getItem());
        for (int slot : new int[] { CASE, POWDER, FILLING, FUSE }) {
            assertEquals("slot " + slot + " paid for nothing", 2, size(bench.getStackInSlot(slot)));
        }
        assertNull("a pot came back for nothing", bench.getStackInSlot(SPARE));
        assertEquals(0, droppedPots(helper));
        helper.succeed();
    }

    @GameTest
    public static void aFullSpareSlotThrowsThePotsOut(GameTestHelper helper) {
        TileEntityBombBench bench = loaded(helper, 1);
        bench.setInventorySlotContents(SPARE, new ItemStack(Items.stick, 64));
        press(helper, bench);
        assertNotNull("the bomb waited for room for the pot", bench.getStackInSlot(OUTPUT));
        assertEquals(64, size(bench.getStackInSlot(SPARE)));
        assertEquals("the pots were lost", 2, droppedPots(helper));
        helper.succeed();
    }

    private static boolean sticky(ItemStack bomb) {
        return bomb.hasTagCompound() && bomb.getTagCompound().hasKey("stickyBomb");
    }

    /** Right-clicks the bench with this much slime in hand; returns what is left in the hand. */
    private static ItemStack slime(GameTestHelper helper, TileEntityBombBench bench, int balls) {
        FakePlayer player = Modders.fresh(helper, Modders.SMITH);
        ResearchLogic.forceUnlock(player, KnowledgeListMF.stickybomb);
        player.inventory.clearInventory(null, -1);
        player.inventory.currentItem = 0;
        player.inventory.setInventorySlotContents(0, new ItemStack(Items.slime_ball, balls));
        bench.tryCraft(player, false);
        return player.inventory.getStackInSlot(0);
    }

    /** Slime coats a stack of bombs a ball for each; too little in hand coats none and spends none. */
    @GameTest
    public static void slimeCoatsEachBombWithABall(GameTestHelper helper) {
        TileEntityBombBench bench = loaded(helper, 3);
        for (int i = 0; i < 3; i++) press(helper, bench);
        ItemStack bombs = bench.getStackInSlot(OUTPUT);
        assertEquals(3, size(bombs));

        assertEquals("too little slime was spent", 2, size(slime(helper, bench, 2)));
        assertTrue("too little slime coated the stack", !sticky(bench.getStackInSlot(OUTPUT)));

        assertEquals("three bombs took other than three balls", 2, size(slime(helper, bench, 5)));
        assertTrue("the stack was not coated", sticky(bench.getStackInSlot(OUTPUT)));

        assertEquals("a coated stack took slime again", 5, size(slime(helper, bench, 5)));
        helper.succeed();
    }
}
