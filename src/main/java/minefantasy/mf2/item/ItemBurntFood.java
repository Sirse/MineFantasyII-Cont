package minefantasy.mf2.item;

import java.util.Random;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import minefantasy.mf2.api.helpers.Drops;
import minefantasy.mf2.api.helpers.SafeStacks;
import minefantasy.mf2.block.tileentity.StationReturns;
import minefantasy.mf2.item.food.FoodListMF;

public class ItemBurntFood extends ItemComponentMF {

    private Random rand = new Random();

    public ItemBurntFood(String name) {
        super(name, -1);
        setTextureName("minefantasy2:food/" + name);
    }

    @Override
    public ItemStack onItemRightClick(ItemStack item, World world, EntityPlayer player) {
        if (world.isRemote || world != player.worldObj
                || item == null
                || item.getItem() != this
                || item != player.getHeldItem()
                || player.capabilities.isCreativeMode)
            return item;
        boolean loose = this == FoodListMF.burnt_food;
        int amount = loose ? 1 : item.stackSize;
        ItemStack dish = loose ? null : SafeStacks.containerOf(item);
        if ((!loose && dish == null) || !Drops.spendHeld(player, item, amount)) return item;
        if (!loose) {
            Drops.returnContainers(player, dish, amount);
            StationReturns.drop(
                    world,
                    player.posX,
                    player.posY,
                    player.posZ,
                    new ItemStack(FoodListMF.burnt_food, amount),
                    10);
        } else if (rand.nextInt(5) == 0) {
            StationReturns.drop(world, player.posX, player.posY, player.posZ, new ItemStack(Items.coal, 1, 1), 10);
        }
        return player.getHeldItem() == null ? item : player.getHeldItem();
    }

    @Override
    public ItemStack getContainerItem(ItemStack itemStack) {
        return getContainerItem() == null ? null : new ItemStack(getContainerItem(), itemStack.stackSize);
    }
}
