package minefantasy.mf2.block.tileentity;

import static minefantasy.mf2.gametest.Assert.*;

import java.util.Arrays;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.common.util.FakePlayer;

import com.gtnewhorizons.horizonqa.api.GameTestHelper;
import com.gtnewhorizons.horizonqa.api.TestPos;
import com.gtnewhorizons.horizonqa.api.annotation.GameTest;
import com.gtnewhorizons.horizonqa.api.annotation.GameTestHolder;

import minefantasy.mf2.block.list.BlockListMF;
import minefantasy.mf2.entity.EntityCogwork;
import minefantasy.mf2.gametest.DenyAll;
import minefantasy.mf2.gametest.Modders;
import minefantasy.mf2.gametest.Overrides;
import minefantasy.mf2.item.list.ComponentListMF;
import minefantasy.mf2.item.list.CustomToolListMF;

@GameTestHolder("minefantasy2")
public class CogworkServiceTest {

    private static FakePlayer frame(GameTestHelper helper) {
        helper.setBlock(1, 4, 1, BlockListMF.frame_block);
        helper.setBlock(0, 4, 1, BlockListMF.frame_block);
        helper.setBlock(2, 4, 1, BlockListMF.frame_block);
        helper.setBlock(1, 4, 2, BlockListMF.frame_block);
        TestPos at = helper.absolute(1, 1, 1);
        FakePlayer user = Modders.fresh(helper, Modders.SMITH);
        user.setPosition(at.x() + .5, at.y(), at.z() + .5);
        user.inventory.mainInventory = Arrays.copyOf(user.inventory.mainInventory, 40);
        user.setCurrentItemOrArmor(0, CustomToolListMF.standard_spanner.construct("Iron", "OakWood"));
        return user;
    }

    private static boolean build(GameTestHelper helper, FakePlayer user) {
        TestPos pos = helper.absolute(1, 4, 1);
        return helper.getWorld().getBlock(pos.x(), pos.y(), pos.z())
                .onBlockActivated(helper.getWorld(), pos.x(), pos.y(), pos.z(), user, 1, .5F, 1F, .5F);
    }

    @GameTest
    public static void frameChargesOnlyOnePulleyAfterPermission(GameTestHelper helper) {
        FakePlayer user = frame(helper);
        ItemStack extra = new ItemStack(ComponentListMF.cogwork_pulley);
        user.inventory.mainInventory[36] = extra;
        assertFalse(build(helper, user));
        ItemStack pulleys = new ItemStack(ComponentListMF.cogwork_pulley, 2);
        user.inventory.setInventorySlotContents(35, pulleys);
        try (Overrides ignored = new Overrides().listen(new DenyAll())) {
            assertFalse(build(helper, user));
            assertEquals(2, pulleys.stackSize);
            helper.assertBlockPresent(BlockListMF.frame_block, 1, 4, 1);
        }
        assertTrue(build(helper, user));
        helper.assertBlockPresent(BlockListMF.cogwork_builder, 1, 4, 1);
        assertFalse(build(helper, user));
        assertEquals(1, pulleys.stackSize);
        assertSame(extra, user.inventory.mainInventory[36]);
        helper.succeed();
    }

    @GameTest
    public static void platingIgnoresEmptyAndEquipmentBolts(GameTestHelper helper) {
        FakePlayer user = frame(helper);
        helper.setBlock(1, 4, 1, BlockListMF.cogwork_builder);
        EntityCogwork suit = new EntityCogwork(helper.getWorld(), user.posX, user.posY, user.posZ);
        user.setCurrentItemOrArmor(0, ComponentListMF.cogwork_armour.createComm("Iron", 1, .25F));
        ItemStack extra = new ItemStack(ComponentListMF.bolt);
        user.inventory.mainInventory[36] = extra;
        user.inventory.mainInventory[1] = new ItemStack(ComponentListMF.bolt, 0);
        assertTrue(suit.interactFirst(user));
        assertEquals(0, suit.getBolts());
        user.isSwingInProgress = false;
        user.inventory.setInventorySlotContents(35, new ItemStack(ComponentListMF.bolt));
        assertTrue(suit.interactFirst(user));
        assertEquals(1, suit.getBolts());
        assertNull(user.inventory.getStackInSlot(35));
        assertEquals(1, extra.stackSize);
        assertSame(extra, user.inventory.mainInventory[36]);
        helper.succeed();
    }

    @GameTest
    public static void loadingBareSuitClearsOldPlatingAndInvalidFuel(GameTestHelper helper) {
        EntityCogwork suit = new EntityCogwork(helper.getWorld());
        suit.setHealth(12F);
        NBTTagCompound saved = new NBTTagCompound();
        suit.writeEntityToNBT(saved);
        saved.setFloat("Fuel", Float.NaN);
        suit.setCustomMaterial("Iron");
        suit.readEntityFromNBT(saved);
        assertNull(suit.getPlating());
        assertEquals(12F, suit.getHealth(), 0F);
        assertEquals(0F, suit.getFuel(), 0F);
        suit.setFuel(Float.MAX_VALUE);
        assertEquals(EntityCogwork.base_fuel_minutes * 1200F, suit.getFuel(), 0F);
        helper.succeed();
    }
}
