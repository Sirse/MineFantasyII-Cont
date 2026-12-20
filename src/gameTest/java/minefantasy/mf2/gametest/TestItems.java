package minefantasy.mf2.gametest;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.WeightedRandomChestContent;
import net.minecraftforge.common.ChestGenHooks;
import net.minecraftforge.fluids.FluidContainerRegistry;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.ItemFluidContainer;
import net.minecraftforge.oredict.OreDictionary;

import cpw.mods.fml.common.registry.GameRegistry;
import minefantasy.mf2.api.crafting.MineFantasyFuels;
import minefantasy.mf2.api.crafting.exotic.ISpecialCraftItem;
import minefantasy.mf2.api.heating.IHotItem;
import minefantasy.mf2.api.material.CustomMaterial;
import minefantasy.mf2.item.gadget.ItemLootSack;

/** The items and materials the game tests use, registered by {@link GameTestMod}. */
public final class TestItems {

    public static Item ore, bar, metaBar, seed, flour, pot, junk, carbon;
    /** A tool that breaks after ten uses. */
    public static Item hammer;
    /** A single water container that leaves a bucket, which stacks to 16. */
    public static Item water, bucket;
    /** A stackable container that leaves an empty jar. */
    public static Item jar, emptyJar, wrappedFuel;
    /** A worn tool with 100 uses, for repairs. */
    public static Item blade, stackedTool;
    /** A hot piece: its NBT carries the item inside and its temperatures, as the forge writes them. */
    public static Item hot;
    /** Made carbon by a script only: the ore dictionary cannot take it back, so nothing else uses it. */
    public static Item fuel;
    /** Another mod's water cell pair, registered with Forge's container registry: 500 mB, stacks to 16. */
    public static Item cell, emptyCell;
    /** A tank that keeps its own fluid, as universal cells do: up to 4000 mB, stacking to 4 while empty. */
    public static Item tank;
    /** Another mod's copper ingot, listed under ingotCopper after MineFantasy's own. */
    public static Item foreignCopper;
    /** Counts design discovery calls through the real script action path. */
    public static DesignProbe designProbe;

    /** A metal whose craft time modifier is 3 and whose tiers are 3; a second metal; a wood. */
    public static CustomMaterial steel, bronze, oak;

    /** One guaranteed roll, independent of production loot tables. */
    public static Item sack, toolSack;

    private static final class TestSack extends ItemLootSack {

        TestSack(String name, Item reward, int count) {
            super(name, 1, 0);
            pool = "minefantasy2.qa." + name;
            ChestGenHooks.addItem(pool, new WeightedRandomChestContent(new ItemStack(reward), count, count, 1));
        }
    }

    private TestItems() {}

    static void register() {
        designProbe = new DesignProbe();
        item("design_probe", designProbe);
        ore = item("ore", new Item());
        bar = item("bar", new Item());
        metaBar = item("meta_bar", new Item().setHasSubtypes(true));
        seed = item("seed", new Item());
        sack = new TestSack("qa_loot_sack", seed, 8);
        flour = item("flour", new Item());
        pot = item("pot", new Item());
        junk = item("junk", new Item());
        carbon = item("carbon", new Item());
        hammer = item("hammer", new Item().setMaxDamage(10).setMaxStackSize(1));
        toolSack = new TestSack("qa_tool_sack", hammer, 3);
        bucket = item("bucket", new Item().setMaxStackSize(16));
        water = item("water", new Item().setContainerItem(bucket).setMaxStackSize(1));
        emptyJar = item("empty_jar", new Item());
        jar = item("jar", new Item().setContainerItem(emptyJar).setMaxStackSize(16));
        wrappedFuel = item("wrapped_fuel", new Item() {

            @Override
            public boolean hasContainerItem(ItemStack stack) {
                return stack.stackSize == 1;
            }

            @Override
            public ItemStack getContainerItem(ItemStack stack) {
                int count = stack.stackSize;
                stack.stackSize = 0;
                return new ItemStack(emptyJar, count);
            }
        });
        stackedTool = item("stacked_tool", new Item() {

            @Override
            public boolean isItemTool(ItemStack stack) {
                return true;
            }
        }.setMaxDamage(100).setMaxStackSize(16));
        blade = item("blade", new Item().setMaxDamage(100).setMaxStackSize(1));
        hot = item("hot", new HotItem());
        fuel = item("fuel", new Item());
        foreignCopper = item("foreign_copper", new Item());
        emptyCell = item("empty_cell", new Item().setMaxStackSize(16));
        cell = item("cell", new Item().setMaxStackSize(16));
        FluidContainerRegistry.registerFluidContainer(
                new FluidStack(FluidRegistry.WATER, 500),
                new ItemStack(cell),
                new ItemStack(emptyCell));
        tank = item("tank", new ItemFluidContainer(0, 4000).setMaxStackSize(4));
        OreDictionary.registerOre("ingotCopper", foreignCopper);

        // Carbon burns for four items
        MineFantasyFuels.addCarbon(carbon, 4);

        steel = new CustomMaterial("teststeel", "metal", 3, 1F, 1F, 1F, 1F, 0.5F, 1F).setCrafterTiers(3).register();
        bronze = new CustomMaterial("testbronze", "metal", 2, 1F, 1F, 1F, 1F, 0.5F, 1F).setCrafterTiers(2).register();
        oak = new CustomMaterial("testoak", "wood", 1, 1F, 1F, 1F, 1F, 0.5F, 1F).setCrafterTiers(1).register();
    }

    private static Item item(String name, Item item) {
        item.setUnlocalizedName(GameTestMod.MODID + "." + name);
        GameRegistry.registerItem(item, name);
        return item;
    }

    public static final class DesignProbe extends Item implements ISpecialCraftItem {

        public int reads;

        @Override
        public String getDesign(ItemStack stack) {
            reads++;
            return "qa_design";
        }
    }

    private static final class HotItem extends Item implements IHotItem {

        @Override
        public boolean isHot(ItemStack item) {
            return true;
        }

        @Override
        public boolean isCoolable(ItemStack item) {
            return true;
        }
    }
}
