package minefantasy.mf2.block.tileentity;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemFood;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.FurnaceRecipes;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.StatCollector;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import minefantasy.mf2.api.crafting.IBasicMetre;
import minefantasy.mf2.api.crafting.IHeatSource;
import minefantasy.mf2.api.crafting.IHeatUser;
import minefantasy.mf2.api.crafting.MineFantasyFuels;
import minefantasy.mf2.api.helpers.CustomToolHelper;
import minefantasy.mf2.api.helpers.Drops;
import minefantasy.mf2.api.helpers.Functions;
import minefantasy.mf2.api.helpers.PlayerModeHelper;
import minefantasy.mf2.api.helpers.SafeStacks;
import minefantasy.mf2.api.helpers.Tiles;
import minefantasy.mf2.api.rpg.RPGElements;
import minefantasy.mf2.api.rpg.SkillList;
import minefantasy.mf2.item.food.FoodListMF;

public class TileEntityFirepit extends TileEntityShown implements IBasicMetre, IHeatSource {

    private static final int MAX_FUEL = 12000; // 10 minutes
    public int fuel = 0;
    private float charcoal = 0;
    private int ticksExisted;
    private Random rand = new Random();

    /** How many ticks this burns here: its firepit fuel, scaled by the wood of a material plank or pane. */
    public static int getItemBurnTime(ItemStack input) {
        if (input == null || input.getItem() == null || input.stackSize <= 0) return 0;
        int ticks = MineFantasyFuels.FIREPIT.get(input);
        return ticks <= 0 ? 0 : (int) (ticks * CustomToolHelper.getBurnModifier(input));
    }

    @Override
    public void updateEntity() {
        super.updateEntity();
        if (worldObj.isRemote) {
            if (isBurning()) {
                fuel--;
            }
            return;
        }

        ++ticksExisted;
        if (isLit()) {
            if (isWet()) {
                extinguish(Blocks.water, 0);
                return;
            }

            if (fuel > 0) {
                fuel--;
                charcoal += (0.25F / 20F / 60F);
                worldObj.markTileEntityChunkModified(xCoord, yCoord, zCoord, this);
            }

            if (fuel <= 0) {
                setLit(false);
            }
        } else if (fuel > 0 && ticksExisted % 10 == 0) {
            if (nearFire()) tryIgnite();
        }
    }

    private boolean isWet() {
        return beside(Material.water) || worldObj.canLightningStrikeAt(xCoord, yCoord + 1, zCoord);
    }

    public int getCharcoalDrop() {
        return (int) (Math.floor(charcoal));
    }

    public boolean isBurning() {
        return isLit() && fuel > 0;
    }

    public boolean isLit() {
        return worldObj.getBlockMetadata(xCoord, yCoord, zCoord) == 1;
    }

    public void setLit(boolean lit) {
        if (worldObj == null || worldObj.isRemote) return;
        ticksExisted = 0;
        worldObj.setBlockMetadataWithNotify(xCoord, yCoord, zCoord, lit ? 1 : 0, 2);
        sendState(true);
    }

    /** Automatic and hand ignition must both survive the same conditions as a burning pit. */
    public boolean tryIgnite() {
        if (worldObj == null || worldObj.isRemote || fuel <= 0 || isLit() || isWet()) return false;
        setLit(true);
        return isBurning();
    }

    private boolean nearFire() {
        return beside(Material.fire) || touches(Material.fire, 0, -1, 0);
    }

    private boolean beside(Material material) {
        return touches(material, -1, 0, 0) || touches(material, 1, 0, 0)
                || touches(material, 0, 0, -1)
                || touches(material, 0, 0, 1)
                || touches(material, 0, 1, 0);
    }

    private boolean touches(Material material, int dx, int dy, int dz) {
        int x = xCoord + dx, y = yCoord + dy, z = zCoord + dz;
        return worldObj.blockExists(x, y, z) && worldObj.getBlock(x, y, z).getMaterial() == material;
    }

    private boolean holds(EntityPlayer player, ItemStack stack) {
        return player != null && player.worldObj == worldObj
                && !PlayerModeHelper.isSpectator(player)
                && stack != null
                && stack.getItem() != null
                && stack == player.getHeldItem()
                && stack.stackSize > 0
                && stack.stackSize <= stack.getMaxStackSize();
    }

    public boolean fuelFrom(EntityPlayer player, ItemStack input) {
        if (!holds(player, input)) return false;
        int amount = getItemBurnTime(input);
        if (amount <= 0 || fuel >= MAX_FUEL) return false;
        return worldObj.isRemote || Drops.useFuel(player, input, () -> addFuel(amount));
    }

    public boolean addFuel(ItemStack input) {
        return addFuel(getItemBurnTime(input));
    }

    private boolean addFuel(int amount) {
        if (amount > 0 && fuel < MAX_FUEL) {
            if (worldObj.isRemote) return true;
            fuel += Math.min(amount, MAX_FUEL - fuel);
            markDirty();
            sendState(true);
            return true;
        }
        return false;
    }

    @Override
    public void writeToNBT(NBTTagCompound nbt) {
        super.writeToNBT(nbt);
        nbt.setInteger("fuel", fuel);
        nbt.setInteger("ticksExisted", ticksExisted);
        nbt.setFloat("charcoal", charcoal);
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        super.readFromNBT(nbt);
        show(nbt);
        ticksExisted = nbt.getInteger("ticksExisted");
        charcoal = nbt.getFloat("charcoal");
        if (!Float.isFinite(charcoal) || charcoal < 0) charcoal = 0;
    }

    /** The fuel left; the client counts it down itself while the pit burns. */
    @Override
    protected NBTTagCompound describe() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("fuel", fuel);
        return tag;
    }

    @Override
    public void show(NBTTagCompound state) {
        fuel = Math.max(0, Math.min(MAX_FUEL, state.getInteger("fuel")));
    }

    @Override
    public boolean canPlaceAbove() {
        return true;
    }

    @Override
    public int getHeat() {
        if (!isBurning()) {
            return 0;
        }
        return Functions.getIntervalWave1_i(ticksExisted, 30, 100, 200);// 100*-300*
    }

    @Override
    @SideOnly(Side.CLIENT)
    public boolean shouldShowMetre() {
        return fuel > 0;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public int getMetreScale(int width) {
        return this.fuel * width / (MAX_FUEL);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public String getLocalisedName() {
        int seconds = (int) Math.floor(fuel / 20);
        int mins = (int) Math.floor(seconds / 60);
        seconds -= mins * 60;

        String s = "";
        if (seconds < 10) {
            s += "0";
        }

        return "150C " + StatCollector.translateToLocal("forge.fuel.name") + " " + mins + ":" + s + seconds;
    }

    public void extinguish(Block block, int meta) {
        worldObj.playSoundEffect(
                xCoord + 0.5F,
                yCoord + 0.25F,
                zCoord + 0.5F,
                "random.fizz",
                0.4F,
                2.0F + this.rand.nextFloat() * 0.4F);
        worldObj.spawnParticle("largesmoke", xCoord + 0.5D, yCoord + 0.5D, zCoord + 0.5D, 0.0D, 0.0D, 0.0D);
        worldObj.spawnParticle(
                "tilecrack_" + block + "_" + meta,
                xCoord + 0.5D,
                yCoord + 0.5D,
                zCoord + 0.5D,
                0.0D,
                0.0D,
                0.0D);

        setLit(false);
    }

    public boolean tryCook(EntityPlayer player, ItemStack held) {
        if (!holds(player, held) || !(held.getItem() instanceof ItemFood) || !isBurning()) return false;
        player.swingItem();
        if (worldObj.isRemote) return false;
        ItemStack result = FurnaceRecipes.smelting().getSmeltingResult(held);
        if (result == null || result.getItem() == null || rand.nextInt(10) != 0) return false;

        int skill = RPGElements.isSystemActive ? RPGElements.getLevel(player, SkillList.provisioning) : 0;
        boolean success = rand.nextFloat() * 100 < 75 + skill / 4;
        ItemStack meal = success ? result.copy() : new ItemStack(FoodListMF.burnt_food);
        if (!serve(player, held, meal)) return false;
        SkillList.provisioning.addXP(player, success ? 2 : 1);
        return true;
    }

    /** Reserve both fallback slots before spending the food. Either drop can be canceled independently. */
    private boolean serve(EntityPlayer player, ItemStack held, ItemStack meal) {
        if (meal.stackSize <= 0 || meal.stackSize > SafeStacks.room(null, meal, 64)) return false;
        boolean spend = !player.capabilities.isCreativeMode;
        ItemStack before = held.copy();
        ItemStack container = spend ? SafeStacks.containerOf(held) : null;
        boolean last = spend && held.stackSize == 1;
        int wrapperSlot = -1;
        if (!last && container != null) {
            wrapperSlot = Drops.roomFor(player, container, -1);
            if (wrapperSlot < 0) return false;
        }
        int mealSlot = last && container == null ? player.inventory.currentItem
                : Drops.roomFor(player, meal, wrapperSlot);
        if (mealSlot < 0 || !holds(player, held) || !ItemStack.areItemStacksEqual(before, held) || !isBurning())
            return false;
        if (spend && --held.stackSize == 0) player.setCurrentItemOrArmor(0, container);
        if (wrapperSlot >= 0) Drops.dropOrRestore(player, container, wrapperSlot);
        Drops.dropOrRestore(player, meal, mealSlot);
        return true;
    }

    public boolean hasBlockAbove() {
        IHeatUser user = Tiles.get(worldObj, xCoord, yCoord + 1, zCoord, IHeatUser.class);
        return user != null && user.canAccept(this);
    }
}
