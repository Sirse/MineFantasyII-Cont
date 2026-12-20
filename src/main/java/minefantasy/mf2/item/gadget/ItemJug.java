package minefantasy.mf2.item.gadget;

import net.minecraft.block.material.Material;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.EnumAction;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.world.World;
import net.minecraftforge.fluids.IFluidHandler;

import minefantasy.mf2.api.heating.TongsHelper;
import minefantasy.mf2.api.helpers.Drops;
import minefantasy.mf2.api.helpers.PlayerModeHelper;
import minefantasy.mf2.api.helpers.Sounds;
import minefantasy.mf2.api.helpers.Tiles;
import minefantasy.mf2.api.stamina.StaminaBar;
import minefantasy.mf2.block.decor.BlockComponent;
import minefantasy.mf2.fluid.FluidsMF;
import minefantasy.mf2.item.ItemComponentMF;
import minefantasy.mf2.item.food.FoodListMF;
import minefantasy.mf2.item.list.CreativeTabMF;

public class ItemJug extends ItemComponentMF {

    private final String type;

    public ItemJug(String type) {
        super("jug_" + type, 0);
        setCreativeTab(CreativeTabMF.tabFood);
        this.type = type;
    }

    @Override
    public ItemStack onItemRightClick(ItemStack item, World world, EntityPlayer player) {
        if (type.equalsIgnoreCase("uncooked")) {
            return super.onItemRightClick(item, world, player);
        }
        if (type.equalsIgnoreCase("empty")) {
            return rightClickEmpty(item, world, player);
        }
        return useFilled(item, world, player);
    }

    @Override
    public ItemStack onEaten(ItemStack item, World world, EntityPlayer user) {
        if (world.isRemote || item.stackSize <= 0 || PlayerModeHelper.isSpectator(user)) return item;
        return Drops.consumeOne(user, item, getContainerItem(item), () -> {
            if (type.equalsIgnoreCase("milk")) curePotionEffects(user);
            if (StaminaBar.isSystemActive) StaminaBar.modifyStaminaValue(user, 10);
        });
    }

    private void curePotionEffects(EntityPlayer user) {
        user.clearActivePotions();
    }

    /**
     * How long it takes to use or consume an item
     */
    @Override
    public int getMaxItemUseDuration(ItemStack item) {
        return 24;
    }

    /**
     * returns the action that specifies what animation to play when the items is being used
     */
    @Override
    public EnumAction getItemUseAction(ItemStack item) {
        return EnumAction.drink;
    }

    private ItemStack rightClickEmpty(ItemStack item, World world, EntityPlayer player) {
        if (world.isRemote || item.stackSize <= 0 || PlayerModeHelper.isSpectator(player)) return item;
        MovingObjectPosition at = getMovingObjectPositionFromPlayer(world, player, true);
        if (at == null || at.typeOfHit != MovingObjectPosition.MovingObjectType.BLOCK)
            return super.onItemRightClick(item, world, player);
        int x = at.blockX, y = at.blockY, z = at.blockZ;
        // Ordinary surfaces still support jug piles, even when the inventory is full.
        if (world.getBlock(x, y, z).getMaterial() != Material.water && !TongsHelper.isCauldron(world, x, y, z)
                && Tiles.get(world, x, y, z, IFluidHandler.class) == null)
            return super.onItemRightClick(item, world, player);
        if (!world.canMineBlock(player, x, y, z) || !player.canPlayerEdit(x, y, z, at.sideHit, item)) return item;

        ItemStack water = new ItemStack(FoodListMF.jug_water);
        int slot = item.stackSize == 1 ? player.inventory.currentItem : Drops.roomFor(player, water, -1);
        if (slot < 0 || !TongsHelper.drawWater(world, x, y, z, FluidsMF.JUG, player)) return item;
        --item.stackSize;
        player.swingItem();
        Sounds.scoop(world, player);
        if (!Drops.trySpawn(world, player.posX, player.posY, player.posZ, water.copy(), 0)) {
            if (item.stackSize == 0) return water;
            Drops.restoreToSlot(player, slot, water);
        }
        return item;
    }

    public ItemStack useFilled(ItemStack item, World world, EntityPlayer user) {
        if (!world.isRemote && storageType != null) {
            MovingObjectPosition movingobjectposition = this.getMovingObjectPositionFromPlayer(world, user, false);

            if (movingobjectposition == null) {
                return item;
            } else {
                int placed = BlockComponent.useComponent(item, storageType, blocktex, user, movingobjectposition);
                if (placed > 0) {
                    item.stackSize -= placed;
                    return item;
                }
            }
        }
        user.setItemInUse(item, getMaxItemUseDuration(item));
        return item;
    }
}
