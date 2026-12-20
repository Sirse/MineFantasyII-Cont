package minefantasy.mf2.item;

import static minefantasy.mf2.gametest.Assert.*;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.common.util.FakePlayer;

import com.gtnewhorizons.horizonqa.api.GameTestHelper;
import com.gtnewhorizons.horizonqa.api.annotation.GameTest;
import com.gtnewhorizons.horizonqa.api.annotation.GameTestHolder;

import minefantasy.mf2.gametest.Modders;
import minefantasy.mf2.gametest.Overrides;
import minefantasy.mf2.item.food.FoodListMF;
import minefantasy.mf2.item.food.ItemFoodMF;

/**
 * Eating the mod's food: a short pause after each meal, and the bowl coming back. (Juicy berries curing poison is left
 * out: a fake player cannot take a potion effect, having no connection to send it through.)
 */
@GameTestHolder("minefantasy2")
public class FoodTest {

    private FoodTest() {}

    private static FakePlayer hungry(GameTestHelper helper) {
        FakePlayer player = Modders.fresh(helper, Modders.SMITH);
        player.getFoodStats().addStats(-20, 0F);
        player.inventory.currentItem = 0;
        return player;
    }

    @GameTest
    public static void drinkingReturnsOneJugOnlyAfterPayment(GameTestHelper helper) throws Exception {
        FakePlayer player = hungry(helper);
        for (int i = 1; i < player.inventory.mainInventory.length; i++)
            player.inventory.setInventorySlotContents(i, new ItemStack(Items.stick, 64));
        ItemStack drink = new ItemStack(FoodListMF.jug_water, 2);
        player.setCurrentItemOrArmor(0, drink);
        FoodListMF.jug_water.onEaten(drink, player.worldObj, player);
        assertEquals(2, drink.stackSize);
        player.inventory.setInventorySlotContents(1, null);
        try (Overrides ignored = new Overrides()
                .set(() -> player.worldObj.isRemote, v -> player.worldObj.isRemote = v, true)) {
            FoodListMF.jug_water.onEaten(drink, player.worldObj, player);
            assertEquals(2, drink.stackSize);
        }
        player.capabilities.isCreativeMode = true;
        FoodListMF.jug_water.onEaten(drink, player.worldObj, player);
        assertEquals(2, drink.stackSize);
        assertNull(player.inventory.getStackInSlot(1));
        player.capabilities.isCreativeMode = false;
        FoodListMF.jug_water.onEaten(drink, player.worldObj, player);
        assertEquals(1, drink.stackSize);
        assertSame(FoodListMF.jug_empty, player.inventory.getStackInSlot(1).getItem());
        ItemStack last = FoodListMF.jug_water.onEaten(drink, player.worldObj, player);
        assertSame(FoodListMF.jug_empty, last.getItem());
        assertEquals(0, drink.stackSize);
        assertSame(drink, FoodListMF.jug_water.onEaten(drink, player.worldObj, player));
        assertEquals(1, player.inventory.getStackInSlot(1).stackSize);
        helper.succeed();
    }

    @GameTest
    public static void stackedFoodNeedsSpaceForItsDish(GameTestHelper helper) {
        FakePlayer player = hungry(helper);
        ItemStack food = new ItemStack(FoodListMF.wolf_cooked, 2);
        ItemFoodMF.setLeftOver(food, new ItemStack(Items.bowl));
        player.setCurrentItemOrArmor(0, food);
        for (int i = 1; i < player.inventory.mainInventory.length; i++)
            player.inventory.setInventorySlotContents(i, new ItemStack(Items.stick, 64));
        int hunger = player.getFoodStats().getFoodLevel();
        food.getItem().onEaten(food, player.worldObj, player);
        assertEquals(2, food.stackSize);
        assertEquals(hunger, player.getFoodStats().getFoodLevel());
        player.inventory.setInventorySlotContents(1, new ItemStack(Items.bowl, 3));
        food.getItem().onEaten(food, player.worldObj, player);
        assertTrue(player.getFoodStats().getFoodLevel() > hunger);
        assertEquals(1, food.stackSize);
        assertEquals(4, player.inventory.getStackInSlot(1).stackSize);
        ItemStack dish = food.getItem().onEaten(food, player.worldObj, player);
        assertSame(Items.bowl, dish.getItem());
        assertEquals(0, food.stackSize);
        assertSame(food, food.getItem().onEaten(food, player.worldObj, player));
        assertEquals(4, player.inventory.getStackInSlot(1).stackSize);
        helper.succeed();
    }

    private static boolean startsEating(FakePlayer player, ItemStack food) {
        player.stopUsingItem();
        player.inventory.setInventorySlotContents(0, food);
        food.getItem().onItemRightClick(food, player.worldObj, player);
        return player.isUsingItem();
    }

    /** After a meal the next one waits half a second, then may start. */
    @GameTest
    public static void thePauseAfterAMealRunsOut(GameTestHelper helper) {
        FakePlayer player = hungry(helper);
        ItemStack stew = new ItemStack(FoodListMF.stew);
        stew.getItem().onEaten(stew, helper.getWorld(), player);
        assertFalse("a meal started right after another", startsEating(player, new ItemStack(FoodListMF.stew)));
        // The pause is ten ticks; counted any other way it would grow or wrap round instead
        for (int tick = 0; tick < 9; tick++) {
            ItemFoodMF.onTick(player);
        }
        assertFalse("the pause ended early", startsEating(player, new ItemStack(FoodListMF.stew)));
        ItemFoodMF.onTick(player);
        assertTrue("the pause after a meal never ran out", startsEating(player, new ItemStack(FoodListMF.stew)));
        helper.succeed();
    }

    @GameTest
    public static void aBowlComesBackFromStew(GameTestHelper helper) {
        FakePlayer player = hungry(helper);
        ItemStack left = FoodListMF.stew.onEaten(new ItemStack(FoodListMF.stew), helper.getWorld(), player);
        assertNotNull("nothing came back", left);
        assertEquals(Items.bowl, left.getItem());
        assertEquals(1, left.stackSize);
        helper.succeed();
    }
}
