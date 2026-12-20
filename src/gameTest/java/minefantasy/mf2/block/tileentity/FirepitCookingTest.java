package minefantasy.mf2.block.tileentity;

import static minefantasy.mf2.gametest.Assert.*;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.common.util.FakePlayer;

import com.gtnewhorizons.horizonqa.api.GameTestHelper;
import com.gtnewhorizons.horizonqa.api.Weather;
import com.gtnewhorizons.horizonqa.api.annotation.GameTest;
import com.gtnewhorizons.horizonqa.api.annotation.GameTestHolder;

import minefantasy.mf2.api.crafting.MineFantasyFuels;
import minefantasy.mf2.block.list.BlockListMF;
import minefantasy.mf2.gametest.Modders;

@GameTestHolder("minefantasy2")
public class FirepitCookingTest {

    private FirepitCookingTest() {}

    private static TileEntityFirepit pit(GameTestHelper helper) {
        helper.setWeather(Weather.CLEAR);
        helper.setBlock(1, 1, 1, BlockListMF.firepit);
        return helper.assertTileEntityPresent(TileEntityFirepit.class, 1, 1, 1);
    }

    @GameTest
    public static void wetFirepitKeepsTheLighterUntilDry(GameTestHelper helper) {
        TileEntityFirepit pit = pit(helper);
        pit.fuel = 100;
        FakePlayer user = Modders.fresh(helper, Modders.SMITH);
        ItemStack lighter = new ItemStack(Items.flint_and_steel);
        user.setCurrentItemOrArmor(0, lighter);
        helper.setBlock(2, 1, 1, Blocks.water);
        BlockListMF.firepit.onBlockActivated(helper.getWorld(), pit.xCoord, pit.yCoord, pit.zCoord, user, 1, 0, 0, 0);
        assertFalse(pit.isLit());
        assertEquals(0, lighter.getItemDamage());
        assertEquals(100, pit.fuel);
        helper.setBlock(2, 1, 1, Blocks.air);
        BlockListMF.firepit.onBlockActivated(helper.getWorld(), pit.xCoord, pit.yCoord, pit.zCoord, user, 1, 0, 0, 0);
        assertTrue(pit.isBurning());
        assertEquals(1, lighter.getItemDamage());
        pit.updateEntity();
        assertEquals(99, pit.fuel);
        helper.succeed();
    }

    @GameTest
    public static void nearbyFireOnlyLightsADryPit(GameTestHelper helper) {
        TileEntityFirepit pit = pit(helper);
        pit.fuel = 100;
        helper.setBlock(2, 0, 1, Blocks.netherrack);
        helper.setBlock(2, 1, 1, Blocks.fire);
        helper.setBlock(1, 1, 2, Blocks.water);
        for (int tick = 0; tick < 10; tick++) pit.updateEntity();
        assertFalse(pit.isBurning());
        assertEquals(100, pit.fuel);
        helper.setBlock(1, 1, 2, Blocks.air);
        for (int tick = 0; tick < 10; tick++) pit.updateEntity();
        assertTrue(pit.isBurning());
        assertEquals(100, pit.fuel);
        helper.succeed();
    }

    @GameTest
    public static void oversizedFuelValueFillsOnceWithoutOverflow(GameTestHelper helper) {
        TileEntityFirepit pit = pit(helper);
        pit.fuel = 20;
        FakePlayer user = Modders.fresh(helper, Modders.SMITH);
        ItemStack fuel = new ItemStack(Items.stick, 2);
        user.setCurrentItemOrArmor(0, fuel);
        MineFantasyFuels.Fuel override = MineFantasyFuels.FIREPIT.addScript(fuel, Integer.MAX_VALUE);
        try {
            assertFalse(pit.fuelFrom(user, fuel.copy()));
            assertTrue(pit.fuelFrom(user, fuel));
            assertEquals(12000, pit.fuel);
            assertFalse(pit.fuelFrom(user, fuel));
            assertEquals(1, fuel.stackSize);
        } finally {
            MineFantasyFuels.FIREPIT.removeScript(override);
        }
        helper.succeed();
    }

}
