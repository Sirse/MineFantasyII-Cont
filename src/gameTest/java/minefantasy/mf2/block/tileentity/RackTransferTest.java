package minefantasy.mf2.block.tileentity;

import static minefantasy.mf2.gametest.Assert.*;
import static minefantasy.mf2.gametest.TestItems.*;

import net.minecraft.entity.item.EntityItem;
import net.minecraft.item.ItemStack;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;

import com.gtnewhorizons.horizonqa.api.GameTestHelper;
import com.gtnewhorizons.horizonqa.api.annotation.GameTest;
import com.gtnewhorizons.horizonqa.api.annotation.GameTestHolder;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import minefantasy.mf2.block.decor.BlockRack;
import minefantasy.mf2.block.list.BlockListMF;
import minefantasy.mf2.block.tileentity.decor.TileEntityRack;
import minefantasy.mf2.gametest.Modders;

@GameTestHolder("minefantasy2")
public class RackTransferTest {

    private static TileEntityRack rack(GameTestHelper helper) {
        helper.setBlock(1, 1, 1, BlockListMF.rack_wood);
        return helper.assertTileEntityPresent(TileEntityRack.class, 1, 1, 1);
    }

    @GameTest
    public static void rackOnlyMergesIdenticalTools(GameTestHelper helper) {
        TileEntityRack rack = rack(helper);
        FakePlayer user = Modders.fresh(helper, Modders.SMITH);
        user.setCurrentItemOrArmor(0, new ItemStack(stackedTool, 15).setStackDisplayName("first"));
        assertTrue(BlockRack.interact(0, helper.getWorld(), rack, user));
        assertNull(user.getHeldItem());
        user.setCurrentItemOrArmor(0, new ItemStack(stackedTool, 2).setStackDisplayName("second"));
        assertFalse(BlockRack.interact(0, helper.getWorld(), rack, user));
        assertEquals(15, rack.getStackInSlot(0).stackSize);
        assertEquals(2, user.getHeldItem().stackSize);
        assertEquals("second", user.getHeldItem().getDisplayName());
        user.getHeldItem().setStackDisplayName("first");
        Chunk chunk = helper.getWorld().getChunkFromBlockCoords(rack.xCoord, rack.zCoord);
        chunk.isModified = false;
        assertTrue(BlockRack.interact(0, helper.getWorld(), rack, user));
        assertTrue(chunk.isModified);
        assertEquals(16, rack.getStackInSlot(0).stackSize);
        assertEquals(1, user.getHeldItem().stackSize);
        assertFalse(BlockRack.interact(0, helper.getWorld(), rack, user));
        helper.succeed();
    }

    public static final class Watch {

        TileEntityRack rack;
        int calls;
        boolean empty = true;

        @SubscribeEvent
        public void onDrop(EntityJoinWorldEvent event) {
            if (!(event.entity instanceof EntityItem)) return;
            ItemStack stack = ((EntityItem) event.entity).getEntityItem();
            if (stack.getItem() != junk || !"rack return".equals(stack.getDisplayName())) return;
            empty &= rack.getStackInSlot(0) == null;
            if (empty) rack.updateInventory();
            if (++calls == 1) {
                stack.stackSize = 1;
                event.setCanceled(true);
            }
        }
    }

    @GameTest
    public static void canceledRackDropCanBeRetriedOnce(GameTestHelper helper) {
        Stations.begin(helper);
        Watch watch = new Watch();
        try {
            TileEntityRack rack = watch.rack = rack(helper);
            MinecraftForge.EVENT_BUS.register(watch);
            ItemStack expected = new ItemStack(junk, 3).setStackDisplayName("rack return");
            rack.setInventorySlotContents(0, expected.copy());
            assertEquals(1, watch.calls);
            assertTrue(watch.empty);
            assertTrue(ItemStack.areItemStacksEqual(expected, rack.getStackInSlot(0)));
            assertEquals(0, Stations.dropped(junk));
            Chunk chunk = helper.getWorld().getChunkFromBlockCoords(rack.xCoord, rack.zCoord);
            chunk.isModified = false;
            rack.updateInventory();
            assertTrue(chunk.isModified);
            rack.updateInventory();
            assertNull(rack.getStackInSlot(0));
            assertEquals(2, watch.calls);
            assertTrue(watch.empty);
            assertEquals(3, Stations.dropped(junk));
            assertTrue(ItemStack.areItemStacksEqual(expected, Stations.droppedStacks(junk).get(0)));
        } finally {
            MinecraftForge.EVENT_BUS.unregister(watch);
            Stations.end();
        }
        helper.succeed();
    }
}
