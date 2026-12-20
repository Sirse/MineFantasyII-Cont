package minefantasy.mf2.block.tileentity;

import static minefantasy.mf2.block.tileentity.Stations.*;
import static minefantasy.mf2.gametest.Assert.*;
import static minefantasy.mf2.gametest.TestItems.*;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.WeightedRandomChestContent;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.common.ChestGenHooks;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;

import com.gtnewhorizons.horizonqa.api.GameTestHelper;
import com.gtnewhorizons.horizonqa.api.TestPos;
import com.gtnewhorizons.horizonqa.api.annotation.GameTest;
import com.gtnewhorizons.horizonqa.api.annotation.GameTestHolder;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import minefantasy.mf2.api.archery.AmmoMechanicsMF;
import minefantasy.mf2.api.crafting.GridRecipe;
import minefantasy.mf2.api.crafting.MFRecipeKeys;
import minefantasy.mf2.api.crafting.MFRecipes;
import minefantasy.mf2.api.crafting.MineFantasyFuels;
import minefantasy.mf2.api.crafting.Salvage;
import minefantasy.mf2.api.crafting.exotic.SpecialForging;
import minefantasy.mf2.api.crafting.refine.BloomRecipe;
import minefantasy.mf2.api.heating.ForgeFuel;
import minefantasy.mf2.api.heating.ForgeItemHandler;
import minefantasy.mf2.api.heating.Heatable;
import minefantasy.mf2.api.helpers.CustomToolHelper;
import minefantasy.mf2.api.helpers.TacticalManager;
import minefantasy.mf2.api.knowledge.ResearchLogic;
import minefantasy.mf2.api.recipe.Input;
import minefantasy.mf2.api.recipe.ProcessRecipe;
import minefantasy.mf2.api.recipe.RecipeMetadata;
import minefantasy.mf2.api.recipe.Usage;
import minefantasy.mf2.api.refine.Alloy;
import minefantasy.mf2.api.rpg.SkillList;
import minefantasy.mf2.block.decor.BlockAmmoBox;
import minefantasy.mf2.block.list.BlockListMF;
import minefantasy.mf2.entity.EntityCogwork;
import minefantasy.mf2.gametest.Modders;
import minefantasy.mf2.gametest.Overrides;
import minefantasy.mf2.item.food.FoodListMF;
import minefantasy.mf2.item.heatable.ItemHeated;
import minefantasy.mf2.item.list.ComponentListMF;
import minefantasy.mf2.item.list.CustomToolListMF;
import minefantasy.mf2.item.list.ToolListMF;
import minefantasy.mf2.knowledge.KnowledgeListMF;

/**
 * The stations no other test drives: salvage, special forging, the forge's heat, the paint brush, and the crucible over
 * a fire, each built from its blocks and used the way a player uses it.
 */
@GameTestHolder("minefantasy2")
public class WorldProcessTest {

    private WorldProcessTest() {}

    private static FakePlayer holding(GameTestHelper helper, ItemStack held) {
        FakePlayer player = helper.spawnFakePlayer(Modders.SMITH);
        player.inventory.currentItem = 0;
        player.inventory.setInventorySlotContents(0, held);
        return player;
    }

    private static List<Item> items(List<ItemStack> stacks) {
        List<Item> items = new ArrayList<>();
        for (ItemStack stack : stacks) {
            for (int i = 0; i < stack.stackSize; i++) {
                items.add(stack.getItem());
            }
        }
        return items;
    }

    // region salvage

    /** The blade salvages into two bars and an ore; an ornate craft makes flour out of a bar. */
    private static void salvageRecipes() {
        reload(tx -> {
            ItemStack worn = new ItemStack(blade);
            tx.set(
                    MFRecipes.SALVAGE,
                    Salvage.partsId(worn),
                    Salvage.SalvageRecipe.parts(worn, new Object[] { new ItemStack(bar, 2), new ItemStack(ore) }),
                    0);
            SpecialForging.stage(tx, new SpecialForging.SpecialCraft("ornate", blade, flour), 0);
            tx.set(
                    MFRecipes.SALVAGE,
                    Salvage.partsId(new ItemStack(bar)),
                    Salvage.SalvageRecipe.parts(new ItemStack(bar), new Object[] { new ItemStack(ore, 3) }),
                    0);
        });
    }

    @GameTest
    public static void salvageGivesTheRegisteredParts(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        try {
            salvageRecipes();
            FakePlayer player = holding(helper, null);
            // A drop rate this high makes every part come out
            List<ItemStack> parts = Salvage.salvage(player, new ItemStack(blade), 2F);
            assertEquals(Arrays.asList(bar, bar, ore), items(parts));
            // The ornate form salvages like its base
            assertEquals(Arrays.asList(bar, bar, ore), items(Salvage.salvage(player, new ItemStack(flour), 2F)));
            assertNull("junk without parts salvages into nothing", Salvage.salvage(player, new ItemStack(junk), 2F));
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest
    public static void salvageBenchTakesTheItemOnTopAndDropsOnlyItsParts(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        try {
            salvageRecipes();
            helper.setBlock(1, 1, 1, BlockListMF.salvage_basic);
            TestPos bench = helper.absolute(1, 1, 1);
            EntityItem junkOnTop = new EntityItem(
                    helper.getWorld(),
                    bench.x() + 0.5D,
                    bench.y() + 1.1D,
                    bench.z() + 0.5D,
                    new ItemStack(blade));
            helper.getWorld().spawnEntityInWorld(junkOnTop);
            FakePlayer smith = holding(helper, new ItemStack(ToolListMF.hammerStone));

            assertTrue(
                    "the bench did nothing",
                    BlockListMF.salvage_basic.onBlockActivated(
                            helper.getWorld(),
                            bench.x(),
                            bench.y(),
                            bench.z(),
                            smith,
                            1,
                            0F,
                            0F,
                            0F));
            assertTrue("the salvaged item is still there", junkOnTop.isDead);
            // Each part drops by chance: never more than the item is made of, and nothing else
            assertTrue(dropped(bar) <= 2);
            assertTrue(dropped(ore) <= 1);
            assertEquals(0, dropped(blade));
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    // endregion

    public static final class SalvageWatch {

        EntityItem source;
        boolean paid;

        @SubscribeEvent
        public void onDrop(EntityJoinWorldEvent event) {
            if (event.entity instanceof EntityItem && ((EntityItem) event.entity).getEntityItem().getItem() == seed) {
                paid = source.isDead;
            }
        }
    }

    @GameTest
    public static void salvagePaysBeforeAmmoAndUpdatesTheStack(GameTestHelper helper) {
        Stations.begin(helper);
        SalvageWatch watch = new SalvageWatch();
        try {
            salvageRecipes();
            helper.setBlock(1, 1, 1, BlockListMF.salvage_basic);
            TestPos at = helper.absolute(1, 1, 1);
            FakePlayer smith = holding(helper, new ItemStack(ToolListMF.hammerStone));
            ItemStack bars = new ItemStack(bar, 5);
            AmmoMechanicsMF.setAmmo(bars, new ItemStack(seed));
            watch.source = new EntityItem(helper.getWorld(), at.x() + 0.5, at.y() + 1.1, at.z() + 0.5, bars);
            helper.getWorld().spawnEntityInWorld(watch.source);
            MinecraftForge.EVENT_BUS.register(watch);
            BlockListMF.salvage_basic.onBlockActivated(helper.getWorld(), at.x(), at.y(), at.z(), smith, 1, 0, 0, 0);
            assertEquals(1, watch.source.getEntityItem().stackSize);
            assertNotSame(bars, watch.source.getEntityItem());
            assertEquals(0, dropped(seed));
            BlockListMF.salvage_basic.onBlockActivated(helper.getWorld(), at.x(), at.y(), at.z(), smith, 1, 0, 0, 0);
            assertTrue("ammo appeared before the last item was taken", watch.paid);
            BlockListMF.salvage_basic.onBlockActivated(helper.getWorld(), at.x(), at.y(), at.z(), smith, 1, 0, 0, 0);
            assertEquals(1, dropped(seed));
        } finally {
            MinecraftForge.EVENT_BUS.unregister(watch);
            Stations.end();
        }
        helper.succeed();
    }

    private static final class SpecialParts extends Item implements minefantasy.mf2.api.crafting.ISpecialSalvage {

        final ItemStack shared = new ItemStack(ore, 2);

        @Override
        public Object[] getSalvage(ItemStack item) {
            assertEquals(1, item.stackSize);
            item.stackSize = 0;
            return new Object[] { shared };
        }
    }

    @GameTest
    public static void specialSalvageIsolatesTheInputAndSharedParts(GameTestHelper helper) {
        SpecialParts special = new SpecialParts();
        ItemStack source = new ItemStack(special, 4);
        Object[] parts = Salvage.getSalvage(source);
        ((ItemStack) parts[0]).stackSize = 42;
        assertEquals(4, source.stackSize);
        assertEquals(2, special.shared.stackSize);
        source.stackSize = 0;
        assertNull(Salvage.getSalvage(source));
        helper.succeed();
    }

    public static final class ReplaceSource {

        EntityItem source;
        boolean replaced;

        @SubscribeEvent
        public void onDrop(EntityJoinWorldEvent event) {
            if (!replaced && event.entity instanceof EntityItem
                    && ((EntityItem) event.entity).getEntityItem().getItem() == ore) {
                replaced = true;
                source.setEntityItemStack(new ItemStack(blade));
            }
        }
    }

    @GameTest
    public static void salvageStopsWhenAPayoutReplacesTheSource(GameTestHelper helper) {
        Stations.begin(helper);
        try {
            salvageRecipes();
            helper.setBlock(1, 1, 1, BlockListMF.salvage_basic);
            TestPos at = helper.absolute(1, 1, 1);
            FakePlayer smith = holding(helper, new ItemStack(new SalvageSaw()));
            ReplaceSource watch = new ReplaceSource();
            watch.source = new EntityItem(world(), at.x() + .5, at.y() + 1.1, at.z() + .5, new ItemStack(bar, 2));
            world().spawnEntityInWorld(watch.source);
            try (Overrides ignored = new Overrides().listen(watch)) {
                BlockListMF.salvage_basic.onBlockActivated(world(), at.x(), at.y(), at.z(), smith, 1, 0, 0, 0);
            }
            assertTrue(watch.replaced);
            assertFalse(watch.source.isDead);
            assertSame(blade, watch.source.getEntityItem().getItem());
            assertEquals(3, dropped(ore));
            assertEquals(0, dropped(bar));
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    public static final class RejectPayout {

        final TestPos at;
        EntityCogwork suit;
        EntityItem source;
        int seeds, parts, bolts, plates, arrows;

        RejectPayout(TestPos at) {
            this.at = at;
        }

        @SubscribeEvent
        public void onDrop(EntityJoinWorldEvent event) {
            if (!(event.entity instanceof EntityItem) || Math.abs(event.entity.posX - at.x() - .5) > 1
                    || Math.abs(event.entity.posZ - at.z() - .5) > 1)
                return;
            ItemStack stack = ((EntityItem) event.entity).getEntityItem();
            if (stack.getItem() == seed) seeds += stack.stackSize;
            else if (stack.getItem() == ore) parts += stack.stackSize;
            else if (stack.getItem() == ComponentListMF.bolt) bolts += stack.stackSize;
            else if (stack.getItem() == ComponentListMF.cogwork_armour) plates += stack.stackSize;
            else if (stack.getItem() == Items.arrow) arrows += stack.stackSize;
            else return;
            if (source != null) assertTrue(source.isDead);
            if (suit != null) {
                assertNull(suit.getPlating());
                assertEquals(0, suit.getBolts());
            }
            stack.stackSize = 0;
            event.setCanceled(true);
        }
    }

    @GameTest
    public static void disarmRetriesARefusedDropOnlyOnce(GameTestHelper helper) {
        Stations.begin(helper);
        try {
            TestPos at = helper.absolute(1, 1, 1);
            FakePlayer player = Modders.fresh(helper, Modders.SMITH);
            player.setPosition(at.x() + .5, at.y(), at.z() + .5);
            player.setCurrentItemOrArmor(0, new ItemStack(Items.arrow, 3));
            RejectPayout watch = new RejectPayout(at);
            try (Overrides ignored = new Overrides().listen(watch)) {
                assertTrue(TacticalManager.tryDisarm(player));
                assertNull(player.getHeldItem());
                assertFalse(TacticalManager.tryDisarm(player));
                assertEquals(3, watch.arrows);
                assertEquals(0, dropped(Items.arrow));
            }
            retryTwice();
            assertEquals(3, dropped(Items.arrow));
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    private static void retryTwice() {
        StationReturns.of(world()).retry(world());
        StationReturns.of(world()).retry(world());
    }

    /** Guarantees the test exercises the part drops even on an unlucky roll. */
    private static final class SalvageSaw extends Item implements minefantasy.mf2.api.tool.IToolMF {

        public int getTier(ItemStack stack) {
            return 1;
        }

        public float getEfficiency(ItemStack stack) {
            return 10F;
        }

        public String getToolType(ItemStack stack) {
            return "saw";
        }
    }

    @GameTest
    public static void salvageRetriesOnlyPaidPartsAndAmmo(GameTestHelper helper) {
        Stations.begin(helper);
        try {
            salvageRecipes();
            helper.setBlock(1, 1, 1, BlockListMF.salvage_basic);
            TestPos at = helper.absolute(1, 1, 1);
            FakePlayer smith = holding(helper, new ItemStack(new SalvageSaw()));
            ItemStack input = new ItemStack(bar);
            AmmoMechanicsMF.setAmmo(input, new ItemStack(seed, 3));
            AmmoMechanicsMF.putAmmoOnFirearm(input, new ItemStack(Items.arrow, 2));
            RejectPayout watch = new RejectPayout(at);
            watch.source = new EntityItem(world(), at.x() + .5, at.y() + 1.1, at.z() + .5, input);
            world().spawnEntityInWorld(watch.source);
            try (Overrides ignored = new Overrides().listen(watch)) {
                BlockListMF.salvage_basic.onBlockActivated(world(), at.x(), at.y(), at.z(), smith, 1, 0, 0, 0);
                assertTrue(watch.source.isDead);
                assertEquals(3, watch.seeds);
                assertEquals(2, watch.arrows);
                assertEquals(0, dropped(seed));
                assertEquals(0, dropped(ore));
                assertEquals(0, dropped(Items.arrow));
            }
            retryTwice();
            assertEquals(3, watch.parts);
            assertEquals(3, dropped(ore));
            assertEquals(3, dropped(seed));
            assertEquals(2, dropped(Items.arrow));
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest
    public static void refusedCrateReturnsEveryStackOnce(GameTestHelper helper) {
        Stations.begin(helper);
        try {
            TestPos at = helper.absolute(1, 1, 1);
            ItemStack crate = new ItemStack(BlockListMF.ammo_box_basic);
            NBTTagCompound tag = new NBTTagCompound();
            tag.setTag(BlockAmmoBox.NBT_Ammo, new ItemStack(Items.arrow).writeToNBT(new NBTTagCompound()));
            tag.setInteger(BlockAmmoBox.NBT_Stock, 70);
            crate.setTagCompound(tag);
            RejectPayout watch = new RejectPayout(at);
            try (Overrides ignored = new Overrides().listen(watch)) {
                for (int i = 0; i < 2; i++)
                    AmmoMechanicsMF.dropAmmoCrate(world(), crate, at.x() + .5, at.y(), at.z() + .5);
                assertEquals(70, watch.arrows);
                assertEquals(0, BlockAmmoBox.getStock(crate, false));
                assertEquals(0, dropped(Items.arrow));
            }
            retryTwice();
            assertEquals(70, dropped(Items.arrow));
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest
    public static void cancelledSackKeepsOnlyTheUnclaimedRoll(GameTestHelper helper) {
        Stations.begin(helper);
        try {
            TestPos at = helper.absolute(1, 1, 1);
            FakePlayer player = Modders.fresh(helper, Modders.SMITH);
            player.setPosition(at.x() + .5, at.y(), at.z() + .5);
            ItemStack bags = new ItemStack(sack, 2);
            player.setCurrentItemOrArmor(0, bags);
            fillBackpack(player);
            player.inventory.setInventorySlotContents(1, new ItemStack(seed, 62));
            try (Overrides client = new Overrides().set(() -> world().isRemote, v -> world().isRemote = v, true)) {
                sack.onItemRightClick(bags, world(), player);
                assertEquals(2, bags.stackSize);
                assertEquals(62, player.inventory.getStackInSlot(1).stackSize);
            }
            RejectPayout watch = new RejectPayout(at);
            try (Overrides ignored = new Overrides().listen(watch)) {
                sack.onItemRightClick(bags, world(), player);
                player.isSwingInProgress = true;
                sack.onItemRightClick(bags, world(), player);
                assertEquals(1, bags.stackSize);
                assertEquals(64, player.inventory.getStackInSlot(1).stackSize);
                assertEquals(6, watch.seeds);
                assertEquals(0, dropped(seed));
            }
            retryTwice();
            assertEquals(6, dropped(seed));
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest
    public static void armourDetachesBeforeGivingBoltsAndPlate(GameTestHelper helper) {
        Stations.begin(helper);
        try {
            helper.setBlock(1, 4, 1, BlockListMF.cogwork_builder);
            helper.setBlock(0, 4, 1, BlockListMF.frame_block);
            helper.setBlock(2, 4, 1, BlockListMF.frame_block);
            helper.setBlock(1, 4, 2, BlockListMF.frame_block);
            TestPos at = helper.absolute(1, 1, 1);
            FakePlayer smith = Modders.fresh(helper, Modders.SMITH);
            smith.setPosition(at.x() + .5, at.y(), at.z() + .5);
            EntityCogwork suit = new EntityCogwork(world(), smith.posX, smith.posY, smith.posZ);
            assertTrue(suit.isUnderRepairFrame());
            suit.setBolts(EntityCogwork.maxBolts - 1);
            ItemStack plating = ComponentListMF.cogwork_armour.createComm("Iron", 1, .25F);
            smith.setCurrentItemOrArmor(0, plating);
            smith.inventory.setInventorySlotContents(1, new ItemStack(ComponentListMF.bolt));
            try (Overrides client = new Overrides().set(() -> world().isRemote, v -> world().isRemote = v, true)) {
                assertTrue(suit.interactFirst(smith));
                assertEquals(EntityCogwork.maxBolts - 1, suit.getBolts());
                assertNotNull(smith.inventory.getStackInSlot(1));
            }
            assertTrue(suit.interactFirst(smith));
            assertEquals(EntityCogwork.maxBolts, suit.getBolts());
            assertNull(smith.inventory.getStackInSlot(1));
            smith.isSwingInProgress = false;
            assertTrue(suit.interactFirst(smith));
            assertNotNull(suit.getPlating());
            assertNull(smith.getHeldItem());
            smith.isSwingInProgress = false;
            smith.setCurrentItemOrArmor(0, CustomToolListMF.standard_spanner.construct("Iron", "OakWood"));
            fillBackpack(smith);
            smith.inventory.setInventorySlotContents(1, new ItemStack(ComponentListMF.bolt, 62));
            try (Overrides client = new Overrides().set(() -> world().isRemote, v -> world().isRemote = v, true)) {
                assertTrue(suit.interactFirst(smith));
                assertNotNull(suit.getPlating());
                assertEquals(EntityCogwork.maxBolts, suit.getBolts());
            }
            RejectPayout watch = new RejectPayout(at);
            watch.suit = suit;
            try (Overrides ignored = new Overrides().listen(watch)) {
                assertTrue(suit.interactFirst(smith));
                assertEquals(64, smith.inventory.getStackInSlot(1).stackSize);
                assertEquals(EntityCogwork.maxBolts - 2, watch.bolts);
                assertEquals(1, watch.plates);
                assertNull(suit.getPlating());
                assertEquals(0, suit.getBolts());
            }
            retryTwice();
            assertEquals(EntityCogwork.maxBolts - 2, dropped(ComponentListMF.bolt));
            assertEquals(1, dropped(ComponentListMF.cogwork_armour));
            ItemStack returned = droppedStacks(ComponentListMF.cogwork_armour).get(0);
            assertSame(
                    CustomToolHelper.getCustomPrimaryMaterial(plating),
                    CustomToolHelper.getCustomPrimaryMaterial(returned));
            assertTrue(Math.abs(plating.getItemDamage() - returned.getItemDamage()) <= 1);
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    public static final class RejectReturn {

        final TileEntityStation station;
        int attempts;

        RejectReturn(TileEntityStation station) {
            this.station = station;
        }

        @SubscribeEvent
        public void onDrop(EntityJoinWorldEvent event) {
            if (!(event.entity instanceof EntityItem)) return;
            ItemStack stack = ((EntityItem) event.entity).getEntityItem();
            if (stack.getItem() != seed && stack.getItem() != emptyJar) return;
            if (Math.abs(event.entity.posX - station.xCoord - .5) > 1
                    || Math.abs(event.entity.posZ - station.zCoord - .5) > 1)
                return;
            attempts++;
            stack.stackSize = 0;
            event.setCanceled(true);
        }
    }

    @GameTest
    public static void cancelledPickupReturnsOnlyTheRemainder(GameTestHelper helper) {
        Stations.begin(helper);
        try {
            helper.setBlock(1, 1, 1, BlockListMF.roast);
            TileEntityRoast spit = helper.assertTileEntityPresent(TileEntityRoast.class, 1, 1, 1);
            spit.setInventorySlotContents(0, new ItemStack(seed, 3));
            FakePlayer player = Modders.fresh(helper, Modders.SMITH);
            player.setPosition(spit.xCoord + .5, spit.yCoord, spit.zCoord + .5);
            for (int i = 0; i < 36; i++) player.inventory.setInventorySlotContents(i, new ItemStack(Items.stick, 64));
            player.inventory.setInventorySlotContents(1, new ItemStack(seed, 63));
            RejectReturn watch = new RejectReturn(spit);
            Chunk chunk = clean(spit);
            try (Overrides ignored = new Overrides().listen(watch)) {
                assertTrue(spit.interact(player));
                assertTrue(chunk.isModified);
                assertEquals(64, player.inventory.getStackInSlot(1).stackSize);
                assertEquals(2, spit.getStackInSlot(0).stackSize);
                player.capabilities.isCreativeMode = true;
                assertTrue(spit.interact(player));
                assertEquals(2, spit.getStackInSlot(0).stackSize);
                assertEquals(2, watch.attempts);
                for (int i = 36; i < player.inventory.mainInventory.length; i++)
                    assertNull(player.inventory.mainInventory[i]);
                assertEquals(0, dropped(seed));
            }
            player.capabilities.isCreativeMode = false;
            assertTrue(spit.interact(player));
            assertNull(spit.getStackInSlot(0));
            assertEquals(2, dropped(seed));
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest
    public static void rejectedJarSurvivesRemovalAndRetry(GameTestHelper helper) {
        Stations.begin(helper);
        try {
            reload(
                    tx -> tx.add(
                            MFRecipes.QUERN,
                            id("quern", "return_after_cancel"),
                            ProcessRecipe.of(
                                    Input.of(jar).usage(Usage.CONTAINER),
                                    new ItemStack(bar),
                                    RecipeMetadata.builder().put(MFRecipeKeys.CONSUME_POT, false).build()),
                            0));
            helper.setBlock(1, 1, 1, BlockListMF.quern);
            TileEntityQuern quern = helper.assertTileEntityPresent(TileEntityQuern.class, 1, 1, 1);
            quern.setInventorySlotContents(0, new ItemStack(jar, 2));
            StationReturns returns = StationReturns.of(world());
            RejectReturn watch = new RejectReturn(quern);
            try (Overrides ignored = new Overrides().listen(watch)) {
                assertTrue(quern.onRevolutionComplete());
                assertEquals(1, quern.getStackInSlot(0).stackSize);
                assertSame(bar, quern.getStackInSlot(2).getItem());
                assertTrue(returns.isDirty());
                assertEquals(1, watch.attempts);
                helper.setBlock(1, 1, 1, Blocks.air);
                NBTTagCompound saved = new NBTTagCompound();
                returns.writeToNBT(saved);
                returns.readFromNBT(saved);
                returns.retry(world());
                assertEquals(2, watch.attempts);
                assertEquals(0, dropped(emptyJar));
            }
            returns.setDirty(false);
            returns.retry(world());
            assertTrue(returns.isDirty());
            returns.retry(world());
            assertEquals(1, dropped(emptyJar));
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    private static void fillBackpack(FakePlayer user) {
        for (int i = 1; i < 36; i++) user.inventory.setInventorySlotContents(i, new ItemStack(Items.stick, 64));
    }

    @GameTest
    public static void fuelWaitsForWrapperSpace(GameTestHelper helper) {
        MineFantasyFuels.Fuel pitFuel = MineFantasyFuels.FIREPIT.addScript(new ItemStack(wrappedFuel), 200);
        ForgeFuel fuel = new ForgeFuel(new ItemStack(wrappedFuel), 200, 800, false, true);
        ForgeItemHandler.addScript(fuel);
        try {
            helper.setBlock(1, 1, 1, BlockListMF.firepit);
            TileEntityFirepit pit = helper.assertTileEntityPresent(TileEntityFirepit.class, 1, 1, 1);
            FakePlayer user = fuelUser(helper);
            fillBackpack(user);
            BlockListMF.firepit
                    .onBlockActivated(helper.getWorld(), pit.xCoord, pit.yCoord, pit.zCoord, user, 1, 0, 0, 0);
            assertEquals(0, pit.fuel);
            assertEquals(3, user.getHeldItem().stackSize);
            for (int i = 36; i < user.inventory.mainInventory.length; i++) assertNull(user.inventory.mainInventory[i]);
            EntityCogwork suit = new EntityCogwork(helper.getWorld());
            suit.setFuel(0);
            assertTrue(suit.interactFirst(user));
            assertEquals(0F, suit.getFuel(), 0F);
            assertEquals(3, user.getHeldItem().stackSize);
            user.inventory.setInventorySlotContents(1, new ItemStack(emptyJar, 2));
            assertTrue(suit.interactFirst(user));
            assertTrue(suit.getFuel() > 0);
            assertEquals(2, user.getHeldItem().stackSize);
            assertEquals(3, user.inventory.getStackInSlot(1).stackSize);
            fillBackpack(user);
            user.getHeldItem().stackSize = 1;
            BlockListMF.firepit
                    .onBlockActivated(helper.getWorld(), pit.xCoord, pit.yCoord, pit.zCoord, user, 1, 0, 0, 0);
            assertTrue(pit.fuel > 0);
            assertSame(emptyJar, user.getHeldItem().getItem());
        } finally {
            ForgeItemHandler.removeScript(fuel);
            MineFantasyFuels.FIREPIT.removeScript(pitFuel);
        }
        helper.succeed();
    }

    private static void oneFuelSpent(FakePlayer user) {
        assertSame(wrappedFuel, user.getHeldItem().getItem());
        assertEquals(2, user.getHeldItem().stackSize);
        assertSame(emptyJar, user.inventory.getStackInSlot(1).getItem());
        assertEquals(1, user.inventory.getStackInSlot(1).stackSize);
    }

    private static FakePlayer fuelUser(GameTestHelper helper) {
        FakePlayer user = Modders.fresh(helper, Modders.SMITH);
        user.inventory.setInventorySlotContents(0, new ItemStack(wrappedFuel, 3));
        return user;
    }

    public static final class RejectMeal {

        int meals, bowls;

        @SubscribeEvent
        public void onDrop(EntityJoinWorldEvent event) {
            if (!(event.entity instanceof EntityItem)) return;
            ItemStack stack = ((EntityItem) event.entity).getEntityItem();
            if (stack.getItem() == Items.bowl) bowls++;
            else if (stack.getItem() == Items.cooked_beef || stack.getItem() == FoodListMF.burnt_food) meals++;
            else return;
            stack.stackSize = 0;
            event.setCanceled(true);
        }
    }

    @GameTest
    public static void rejectedMealAndWrapperReturnOnce(GameTestHelper helper) {
        helper.setBlock(1, 1, 1, BlockListMF.firepit);
        TileEntityFirepit pit = helper.assertTileEntityPresent(TileEntityFirepit.class, 1, 1, 1);
        pit.fuel = 200;
        pit.setLit(true);
        FakePlayer cook = Modders.fresh(helper, Modders.SMITH);
        ItemStack raw = new ItemStack(Items.beef, 2);
        cook.setCurrentItemOrArmor(0, raw);
        RejectMeal watch = new RejectMeal();
        try (minefantasy.mf2.gametest.Overrides ignored = new minefantasy.mf2.gametest.Overrides()
                .set(() -> Items.beef.getContainerItem(), item -> Items.beef.setContainerItem(item), Items.bowl)
                .listen(watch)) {
            for (int i = 0; i < 512 && watch.meals == 0; i++) BlockListMF.firepit
                    .onBlockActivated(helper.getWorld(), pit.xCoord, pit.yCoord, pit.zCoord, cook, 1, 0, 0, 0);
            assertEquals(1, raw.stackSize);
            assertEquals(1, watch.bowls);
            assertEquals(1, watch.meals);
            int meals = 0, bowls = 0;
            for (ItemStack item : cook.inventory.mainInventory) {
                if (item == null) continue;
                if (item.getItem() == Items.bowl) bowls += item.stackSize;
                if (item.getItem() == FoodListMF.burnt_food || item.getItem() == Items.cooked_beef)
                    meals += item.stackSize;
            }
            assertEquals(1, meals);
            assertEquals(1, bowls);
        }
        helper.succeed();
    }

    public static final class CookingWatch {

        EntityPlayer cook;
        int meals;
        int remaining;

        @SubscribeEvent
        public void onDrop(EntityJoinWorldEvent event) {
            if (!(event.entity instanceof EntityItem)) return;
            Item item = ((EntityItem) event.entity).getEntityItem().getItem();
            if (item != Items.cooked_beef && item != FoodListMF.burnt_food) return;
            meals++;
            remaining = cook.getHeldItem() == null ? 0 : cook.getHeldItem().stackSize;
        }
    }

    @GameTest
    public static void firepitSpendsFoodBeforeSpawningTheMeal(GameTestHelper helper) {
        helper.setBlock(1, 1, 1, BlockListMF.firepit);
        TileEntityFirepit pit = helper.assertTileEntityPresent(TileEntityFirepit.class, 1, 1, 1);
        pit.fuel = 200;
        pit.setLit(true);
        CookingWatch watch = new CookingWatch();
        EntityPlayer cook = watch.cook = Modders.fresh(helper, Modders.SMITH);
        cook.inventory.setInventorySlotContents(0, new ItemStack(Items.beef, 2));
        MinecraftForge.EVENT_BUS.register(watch);
        try {
            for (int meal = 1; meal <= 3; meal++) {
                cook.capabilities.isCreativeMode = meal == 2;
                assertFalse(pit.tryCook(cook, new ItemStack(Items.beef)));
                for (int attempt = 0; attempt < 512 && watch.meals < meal; attempt++) {
                    BlockListMF.firepit
                            .onBlockActivated(helper.getWorld(), pit.xCoord, pit.yCoord, pit.zCoord, cook, 1, 0, 0, 0);
                }
                assertEquals(meal, watch.meals);
                assertEquals(meal == 3 ? 0 : 1, watch.remaining);
            }
            assertNull(cook.getHeldItem());
        } finally {
            MinecraftForge.EVENT_BUS.unregister(watch);
        }
        helper.succeed();
    }

    @GameTest
    public static void firepitSavesFuelAndReturnsOneWrapper(GameTestHelper helper) {
        MineFantasyFuels.Fuel fuel = MineFantasyFuels.FIREPIT.addScript(new ItemStack(wrappedFuel), 200);
        try {
            helper.setWeather(com.gtnewhorizons.horizonqa.api.Weather.CLEAR);
            helper.setBlock(1, 1, 1, BlockListMF.firepit);
            TileEntityFirepit pit = helper.assertTileEntityPresent(TileEntityFirepit.class, 1, 1, 1);
            FakePlayer user = fuelUser(helper);
            Chunk chunk = helper.getWorld().getChunkFromBlockCoords(pit.xCoord, pit.zCoord);
            chunk.isModified = false;
            BlockListMF.firepit
                    .onBlockActivated(helper.getWorld(), pit.xCoord, pit.yCoord, pit.zCoord, user, 1, 0, 0, 0);
            assertTrue("unsaved fuel", chunk.isModified && pit.fuel > 1);
            oneFuelSpent(user);
            pit.setLit(true);
            int before = pit.fuel;
            chunk.isModified = false;
            pit.updateEntity();
            assertEquals(before - 1, pit.fuel);
            assertTrue("unsaved burn", chunk.isModified);
        } finally {
            MineFantasyFuels.FIREPIT.removeScript(fuel);
        }
        helper.succeed();
    }

    @GameTest
    public static void forgeAndCogworkSpendOneFuelEach(GameTestHelper helper) {
        ForgeFuel fuel = new ForgeFuel(new ItemStack(wrappedFuel), 200, 800, false, true);
        ForgeItemHandler.addScript(fuel);
        try {
            helper.setBlock(1, 1, 1, BlockListMF.forge);
            TestPos at = helper.absolute(1, 1, 1);
            FakePlayer smith = fuelUser(helper);
            Chunk chunk = helper.getWorld().getChunkFromBlockCoords(at.x(), at.z());
            chunk.isModified = false;
            BlockListMF.forge.onBlockActivated(helper.getWorld(), at.x(), at.y(), at.z(), smith, 1, 0, 0, 0);
            oneFuelSpent(smith);
            assertTrue("unsaved forge fuel", chunk.isModified);
            FakePlayer pilot = fuelUser(helper);
            EntityCogwork suit = new EntityCogwork(helper.getWorld());
            suit.setFuel(0);
            assertTrue(suit.interactFirst(pilot));
            assertTrue(suit.getFuel() > 0);
            oneFuelSpent(pilot);
        } finally {
            ForgeItemHandler.removeScript(fuel);
        }
        helper.succeed();
    }

    private static Chunk clean(TileEntityStation tile) {
        Chunk chunk = tile.getWorldObj().getChunkFromBlockCoords(tile.xCoord, tile.zCoord);
        chunk.isModified = false;
        return chunk;
    }

    @GameTest
    public static void crossbowWorkFollowsTheParts(GameTestHelper helper) {
        helper.setBlock(1, 1, 1, BlockListMF.crossbowBench);
        TileEntityCrossbowBench bench = helper.assertTileEntityPresent(TileEntityCrossbowBench.class, 1, 1, 1);
        bench.setInventorySlotContents(0, new ItemStack(ComponentListMF.crossbow_stock_wood));
        bench.setInventorySlotContents(1, new ItemStack(ComponentListMF.cross_arms_basic));
        FakePlayer user = holding(helper, new ItemStack(CustomToolListMF.standard_spanner));
        user.swingProgress = 0.9F;
        Chunk chunk = clean(bench);
        assertTrue(bench.tryCraft(user));
        assertTrue("late swing lost work", bench.progress > 0);
        assertTrue("unsaved crossbow work", chunk.isModified);
        bench.setInventorySlotContents(1, new ItemStack(ComponentListMF.cross_arms_light));
        assertEquals(0F, bench.progress, 0F);
        user.swingProgress = 0;
        for (int i = 0; i < 130 && bench.getStackInSlot(4) == null; i++) bench.tryCraft(user);
        ItemStack made = bench.getStackInSlot(4);
        assertNotNull(made);
        assertNull(bench.getStackInSlot(0));
        assertNull(bench.getStackInSlot(1));
        bench.tryCraft(user);
        assertSame(made, bench.getStackInSlot(4));
        helper.succeed();
    }

    @GameTest
    public static void hammeringABloomSavesTheRemainingMetal(GameTestHelper helper) {
        helper.setBlock(1, 1, 1, BlockListMF.bloomery);
        TileEntityBloomery furnace = helper.assertTileEntityPresent(TileEntityBloomery.class, 1, 1, 1);
        furnace.setInventorySlotContents(2, new ItemStack(Items.iron_ingot, 2));
        FakePlayer user = holding(helper, new ItemStack(ToolListMF.hammerStone));
        Chunk chunk = clean(furnace);
        for (int i = 0; i < 80 && furnace.getStackInSlot(2).stackSize == 2; i++) {
            user.inventory.setInventorySlotContents(0, new ItemStack(ToolListMF.hammerStone));
            furnace.tryHammer(user);
        }
        assertEquals(1, furnace.getStackInSlot(2).stackSize);
        assertTrue("unsaved metal", chunk.isModified);
        helper.succeed();
    }

    @GameTest
    public static void fullBackpackLeavesComponentsOnThePile(GameTestHelper helper) {
        helper.setBlock(1, 0, 1, Blocks.stone);
        helper.setBlock(1, 1, 1, BlockListMF.components);
        TileEntityComponent pile = helper.assertTileEntityPresent(TileEntityComponent.class, 1, 1, 1);
        pile.setItem(new ItemStack(Items.iron_ingot), "bar", "bar", 16, 3);
        FakePlayer user = Modders.fresh(helper, Modders.SMITH);
        user.setCurrentItemOrArmor(0, new ItemStack(Items.stick, 64));
        user.inventory.mainInventory = Arrays.copyOf(user.inventory.mainInventory, 40);
        fillBackpack(user);
        ItemStack extra = new ItemStack(Items.iron_ingot, 1);
        user.inventory.mainInventory[36] = extra;
        pile.interact(user, user.getHeldItem(), true);
        assertEquals(3, pile.stackSize);
        assertEquals(1, extra.stackSize);
        assertNull(user.inventory.mainInventory[37]);
        user.inventory.setInventorySlotContents(35, null);
        pile.interact(user, user.getHeldItem(), true);
        assertEquals(2, pile.stackSize);
        assertSame(Items.iron_ingot, user.inventory.getStackInSlot(35).getItem());
        assertEquals(1, extra.stackSize);
        helper.succeed();
    }

    @GameTest
    public static void componentPileSavesBothDirections(GameTestHelper helper) {
        helper.setBlock(1, 0, 1, Blocks.stone);
        helper.setBlock(1, 1, 1, BlockListMF.components);
        TileEntityComponent pile = helper.assertTileEntityPresent(TileEntityComponent.class, 1, 1, 1);
        pile.setItem(new ItemStack(Items.iron_ingot), "bar", "bar", 16, 3);
        FakePlayer user = Modders.fresh(helper, Modders.SMITH);
        Chunk chunk = helper.getWorld().getChunkFromBlockCoords(pile.xCoord, pile.zCoord);
        chunk.isModified = false;
        pile.interact(user, null, true);
        assertEquals(2, pile.stackSize);
        assertTrue(chunk.isModified);
        chunk.isModified = false;
        pile.interact(user, user.getHeldItem(), false);
        assertEquals(3, pile.stackSize);
        assertTrue(chunk.isModified);
        helper.succeed();
    }

    @GameTest
    public static void lastSackUsesItsOwnSlotAndRejectsCopies(GameTestHelper helper) {
        Stations.begin(helper);
        try {
            FakePlayer player = Modders.fresh(helper, Modders.SMITH);
            TestPos at = helper.absolute(1, 1, 1);
            player.setPosition(at.x() + .5, at.y(), at.z() + .5);
            ItemStack bag = new ItemStack(sack);
            player.setCurrentItemOrArmor(0, bag);
            fillBackpack(player);
            sack.onItemRightClick(bag.copy(), world(), player);
            assertFalse(player.isSwingInProgress);
            assertEquals(0, dropped(seed));
            assertSame(bag, player.getHeldItem());
            ItemStack reward = sack.onItemRightClick(bag, world(), player);
            assertEquals(0, bag.stackSize);
            assertSame(player.getHeldItem(), reward);
            assertSame(seed, reward.getItem());
            assertEquals(8, reward.stackSize);
            assertEquals(0, dropped(seed));
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest
    public static void emptyLootPoolLeavesTheSackUnopened(GameTestHelper helper) {
        FakePlayer user = Modders.fresh(helper, Modders.SMITH);
        ItemStack bag = new ItemStack(sack);
        user.setCurrentItemOrArmor(0, bag);
        String pool = "minefantasy2.qa.qa_loot_sack";
        WeightedRandomChestContent[] saved = ChestGenHooks.getInfo(pool).getItems(user.worldObj.rand);
        assertEquals(1, saved.length);
        ChestGenHooks.removeItem(pool, new ItemStack(seed));
        try {
            assertSame(bag, sack.onItemRightClick(bag, user.worldObj, user));
            assertEquals(1, bag.stackSize);
            assertFalse(user.isSwingInProgress);
        } finally {
            ChestGenHooks.addItem(pool, saved[0]);
        }
        helper.succeed();
    }

    @GameTest
    public static void creativeSackKeepsItsStackAndGivesOneRoll(GameTestHelper helper) {
        FakePlayer user = Modders.fresh(helper, Modders.SMITH);
        user.capabilities.isCreativeMode = true;
        ItemStack bag = new ItemStack(sack);
        user.setCurrentItemOrArmor(0, bag);
        assertSame(bag, sack.onItemRightClick(bag, user.worldObj, user));
        assertEquals(1, bag.stackSize);
        assertSame(seed, user.inventory.getStackInSlot(1).getItem());
        assertEquals(8, user.inventory.getStackInSlot(1).stackSize);
        helper.succeed();
    }

    @GameTest
    public static void oneRollMayGiveSeveralTools(GameTestHelper helper) {
        FakePlayer user = Modders.fresh(helper, Modders.SMITH);
        ItemStack bag = new ItemStack(toolSack);
        user.setCurrentItemOrArmor(0, bag);
        toolSack.onItemRightClick(bag, user.worldObj, user);
        assertEquals(0, bag.stackSize);
        user.isSwingInProgress = false;
        toolSack.onItemRightClick(bag, user.worldObj, user);
        int tools = 0;
        for (ItemStack stack : user.inventory.mainInventory) {
            if (stack != null && stack.getItem() == hammer) {
                assertEquals(1, stack.stackSize);
                tools++;
            }
        }
        assertEquals(3, tools);
        helper.succeed();
    }

    private static void openSack(GameTestHelper helper, int space) {
        Stations.begin(helper);
        try {
            FakePlayer player = Modders.fresh(helper, Modders.SMITH);
            TestPos at = helper.absolute(1, 1, 1);
            player.setPosition(at.x() + 0.5D, at.y(), at.z() + 0.5D);
            ItemStack bags = new ItemStack(sack, 2);
            player.inventory.setInventorySlotContents(0, bags);
            player.inventory.setInventorySlotContents(1, new ItemStack(seed, 64 - space));
            for (int i = 2; i < 36; i++) player.inventory.setInventorySlotContents(i, new ItemStack(Items.stick, 64));
            sack.onItemRightClick(bags, player.worldObj, player);
            assertEquals(1, bags.stackSize);
            assertEquals(64 - space + Math.min(space, 8), player.inventory.getStackInSlot(1).stackSize);
            assertEquals(Math.max(0, 8 - space), dropped(seed));
            // A second use during the same swing must not roll again.
            player.isSwingInProgress = true;
            sack.onItemRightClick(bags, player.worldObj, player);
            assertEquals(1, bags.stackSize);
            assertEquals(Math.max(0, 8 - space), dropped(seed));
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest
    public static void sackGivesTheWholeRoll(GameTestHelper helper) {
        openSack(helper, 12);
    }

    @GameTest
    public static void sackDropsOnlyWhatDidNotFit(GameTestHelper helper) {
        openSack(helper, 2);
    }

    @GameTest
    public static void sackDropsTheWholeRollWhenFull(GameTestHelper helper) {
        openSack(helper, 0);
    }

    @GameTest
    public static void partialPickupDropsOnlyTheRemainder(GameTestHelper helper) {
        Stations.begin(helper);
        try {
            helper.setBlock(1, 1, 1, BlockListMF.roast);
            TileEntityRoast spit = helper.assertTileEntityPresent(TileEntityRoast.class, 1, 1, 1);
            spit.setInventorySlotContents(0, new ItemStack(seed, 3));
            FakePlayer player = Modders.fresh(helper, Modders.SMITH);
            player.setPosition(spit.xCoord + 0.5, spit.yCoord, spit.zCoord + 0.5);
            for (int i = 0; i < 36; i++) player.inventory.setInventorySlotContents(i, new ItemStack(Items.stick, 64));
            player.inventory.setInventorySlotContents(1, new ItemStack(seed, 63));
            assertTrue(spit.interact(player));
            assertNull(spit.getStackInSlot(0));
            assertEquals(64, player.inventory.getStackInSlot(1).stackSize);
            assertEquals(2, dropped(seed));
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest
    public static void bloomerySavesFireAndProgress(GameTestHelper helper) {
        Stations.begin(helper);
        try {
            reload(
                    tx -> tx.add(
                            MFRecipes.BLOOMERY,
                            id("bloomery", "saving"),
                            BloomRecipe.of(Input.of(ore), new ItemStack(bar)),
                            0));
            helper.setBlock(1, 1, 1, BlockListMF.bloomery);
            TileEntityBloomery furnace = helper.assertTileEntityPresent(TileEntityBloomery.class, 1, 1, 1);
            furnace.setInventorySlotContents(0, new ItemStack(ore));
            furnace.setInventorySlotContents(1, new ItemStack(carbon));
            Chunk chunk = clean(furnace);
            assertTrue(furnace.light(null));
            assertTrue(chunk.isModified);
            clean(furnace);
            furnace.updateEntity();
            assertTrue(furnace.progress > 0 && chunk.isModified);
            furnace.setInventorySlotContents(0, null);
            clean(furnace);
            furnace.updateEntity();
            assertTrue(furnace.progress == 0 && chunk.isModified);
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest
    public static void alloyWorkFollowsTheRecipe(GameTestHelper helper) {
        Stations.begin(helper);
        try {
            reload(tx -> {
                tx.add(
                        MFRecipes.ALLOY,
                        id("alloy", "one"),
                        new Alloy(new ItemStack(bar), 0, Arrays.asList(new ItemStack(ore))),
                        0);
                tx.add(
                        MFRecipes.ALLOY,
                        id("alloy", "two"),
                        new Alloy(new ItemStack(flour), 0, Arrays.asList(new ItemStack(seed))),
                        0);
            });
            helper.setBlock(1, 1, 1, Blocks.lava);
            helper.setBlock(1, 2, 1, BlockListMF.crucible);
            TileEntityCrucible pot = helper.assertTileEntityPresent(TileEntityCrucible.class, 1, 2, 1);
            pot.setInventorySlotContents(0, new ItemStack(ore));
            pot.updateEntity();
            Chunk chunk = clean(pot);
            pot.updateEntity();
            assertTrue(pot.progress > 0 && chunk.isModified);
            pot.setInventorySlotContents(0, new ItemStack(seed));
            assertEquals(0F, pot.progress, 0F);
            pot.updateEntity();
            assertTrue(pot.progress > 0);
            pot.progress = pot.progressMax - 0.01F;
            reload(
                    tx -> tx.add(
                            MFRecipes.ALLOY,
                            id("alloy", "two"),
                            new Alloy(new ItemStack(bar), 0, Arrays.asList(new ItemStack(seed))),
                            0));
            pot.updateEntity();
            assertNull(pot.getStackInSlot(pot.getSizeInventory() - 1));
            assertNotNull(pot.getStackInSlot(0));
            pot.progress = pot.progressMax - 0.01F;
            pot.updateEntity();
            assertSame(bar, pot.getStackInSlot(pot.getSizeInventory() - 1).getItem());
            assertNull(pot.getStackInSlot(0));
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    private static void swordRecipe() {
        reload(tx -> {
            tx.add(
                    MFRecipes.ANVIL,
                    id("anvil", "last_smith"),
                    GridRecipe
                            .shaped(
                                    GridRecipe.Grid.ANVIL,
                                    1,
                                    1,
                                    new Object[] { new ItemStack(junk) },
                                    null,
                                    new ItemStack(Items.iron_sword))
                            .tool("hammer", 0).time(50).skill(SkillList.artisanry).build(),
                    0);
            SpecialForging.stage(
                    tx,
                    new SpecialForging.SpecialCraft(SpecialForging.DRAGONFORGE, Items.iron_sword, Items.diamond_sword),
                    0);
        });
    }

    @GameTest
    public static void theLastSmithSignsTheBlade(GameTestHelper helper) {
        Stations.begin(helper);
        try {
            swordRecipe();
            helper.setBlock(1, 1, 1, BlockListMF.anvilStone);
            TileEntityAnvilMF anvil = helper.assertTileEntityPresent(TileEntityAnvilMF.class, 1, 1, 1);
            anvil.setInventorySlotContents(0, new ItemStack(junk));
            anvil.updateCraftingData();
            FakePlayer first = holding(helper, new ItemStack(ToolListMF.hammerStone));
            FakePlayer last = Modders.fresh(helper, Modders.NOVICE);
            last.inventory.setInventorySlotContents(0, new ItemStack(ToolListMF.hammerStone));
            Chunk chunk = clean(anvil);
            anvil.tryCraft(first, true);
            assertTrue(anvil.progress > 0 && chunk.isModified);
            anvil.progress = anvil.progressMax - 0.1F;
            anvil.tryCraft(last, false);
            ItemStack sword = anvil.getStackInSlot(anvil.getSizeInventory() - 1);
            assertNotNull(sword);
            assertEquals(last.getCommandSenderName(), sword.getTagCompound().getString("MF_CraftedByName"));
            assertNull(anvil.getStackInSlot(0));
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest
    public static void failedAnvilPaymentKeepsTheHeart(GameTestHelper helper) {
        Stations.begin(helper);
        try {
            swordRecipe();
            TileEntityForge forge = place(new TileEntityForge());
            forge.dragonHeartPower = 1;
            TileEntityAnvilMF anvil = place(new TileEntityAnvilMF() {

                @Override
                TileEntityForge heartedForge(EntityPlayer player) {
                    // Simulate a changed ingredient after the last recipe check, before payment.
                    slots()[0] = new ItemStack(seed);
                    return forge;
                }
            });
            anvil.setInventorySlotContents(0, new ItemStack(junk));
            anvil.updateCraftingData();
            FakePlayer last = holding(helper, new ItemStack(ToolListMF.hammerStone));
            int xp = SkillList.artisanry.getXP(last)[0];
            anvil.progress = anvil.progressMax - 0.1F;
            anvil.tryCraft(last, false);
            assertSame(seed, anvil.getStackInSlot(0).getItem());
            assertNull(anvil.getStackInSlot(anvil.getSizeInventory() - 1));
            assertEquals(1F, forge.dragonHeartPower, 0F);
            assertEquals(xp, SkillList.artisanry.getXP(last)[0]);
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    // region special forging

    private static TileEntityAnvilMF batchAnvil(GameTestHelper helper, FakePlayer smith) {
        helper.setBlock(1, 1, 1, BlockListMF.anvilStone);
        TileEntityAnvilMF anvil = helper.assertTileEntityPresent(TileEntityAnvilMF.class, 1, 1, 1);
        anvil.tier = 5;
        smith.setCurrentItemOrArmor(0, CustomToolListMF.standard_hammer.construct("Steel", "OakWood"));
        return anvil;
    }

    private static TileEntityAnvilMF coalFluxBatch(GameTestHelper helper, FakePlayer smith) {
        TileEntityAnvilMF anvil = batchAnvil(helper, smith);
        ResearchLogic.forceUnlock(smith, KnowledgeListMF.coalflux);
        anvil.setInventorySlotContents(0, new ItemStack(ComponentListMF.flux_pot, 3));
        anvil.setInventorySlotContents(GridRecipe.Grid.ANVIL.width, new ItemStack(Items.coal, 3));
        anvil.updateCraftingData();
        assertTrue(anvil.canCraft());
        return anvil;
    }

    private static void finishBatchHit(TileEntityAnvilMF anvil, FakePlayer smith) {
        anvil.progress = anvil.progressMax - .1F;
        assertTrue(anvil.tryCraft(smith, true));
    }

    @GameTest
    public static void coalFluxStacksAndTheSmithKeepsThePots(GameTestHelper helper) {
        Stations.begin(helper);
        try {
            FakePlayer smith = Modders.fresh(helper, Modders.SMITH);
            TileEntityAnvilMF anvil = coalFluxBatch(helper, smith);
            int output = anvil.getSizeInventory() - 1;
            for (int i = 1; i <= 3; i++) {
                finishBatchHit(anvil, smith);
                assertNotNull(anvil.getStackInSlot(output));
                assertSame(ComponentListMF.coal_flux, anvil.getStackInSlot(output).getItem());
                assertEquals(i * 2, anvil.getStackInSlot(output).stackSize);
                assertEquals(i, smith.inventory.getStackInSlot(1).stackSize);
                assertSame(ComponentListMF.clay_pot, smith.inventory.getStackInSlot(1).getItem());
            }
            assertNull(anvil.getStackInSlot(0));
            assertNull(anvil.getStackInSlot(GridRecipe.Grid.ANVIL.width));
            assertEquals(0, dropped(ComponentListMF.coal_flux));
            assertEquals(0, dropped(ComponentListMF.clay_pot));
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest
    public static void ruinedFluxReturnsPotsOnceForEitherHit(GameTestHelper helper) {
        Stations.begin(helper);
        try {
            FakePlayer smith = Modders.fresh(helper, Modders.SMITH);
            TileEntityAnvilMF anvil = coalFluxBatch(helper, smith);
            anvil.rightHit = .1F;
            anvil.qualityBalance = .99F;
            assertTrue(anvil.tryCraft(smith, true));
            assertEquals(2, anvil.getStackInSlot(0).stackSize);
            assertSame(ComponentListMF.clay_pot, smith.inventory.getStackInSlot(1).getItem());
            assertEquals(1, smith.inventory.getStackInSlot(1).stackSize);
            anvil.progress = anvil.progressMax / 20F;
            anvil.upset(smith);
            anvil.upset(smith);
            assertEquals(1, anvil.getStackInSlot(0).stackSize);
            assertEquals(2, smith.inventory.getStackInSlot(1).stackSize);
            assertNull(anvil.getStackInSlot(anvil.getSizeInventory() - 1));
            assertEquals(0, dropped(ComponentListMF.clay_pot));
            finishBatchHit(anvil, smith);
            assertEquals(3, smith.inventory.getStackInSlot(1).stackSize);
            assertEquals(2, anvil.getStackInSlot(anvil.getSizeInventory() - 1).stackSize);
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    private static TileEntityAnvilMF steelBatch(GameTestHelper helper, FakePlayer smith) {
        TileEntityAnvilMF anvil = batchAnvil(helper, smith);
        ResearchLogic.forceUnlock(smith, KnowledgeListMF.smeltSteel);
        ItemStack iron = ItemHeated.createHotItem(ComponentListMF.bar("PigIron", 2), true);
        ItemHeated.setTemp(iron, Heatable.getWorkTemp(iron) + 1);
        anvil.setInventorySlotContents(0, new ItemStack(ComponentListMF.coalDust, 2));
        anvil.setInventorySlotContents(GridRecipe.Grid.ANVIL.width, iron);
        anvil.updateCraftingData();
        return anvil;
    }

    @GameTest
    public static void steelBatchMixesHeatButPreservesOtherTags(GameTestHelper helper) {
        Stations.begin(helper);
        try {
            FakePlayer smith = Modders.fresh(helper, Modders.SMITH);
            TileEntityAnvilMF anvil = steelBatch(helper, smith);
            finishBatchHit(anvil, smith);
            int slot = anvil.getSizeInventory() - 1;
            ItemStack first = anvil.getStackInSlot(slot);
            int temperature = Heatable.getTemp(first);
            first.stackSize = 2;
            ItemHeated.setTemp(first, temperature - 5);
            first.getTagCompound().setBoolean("custom", true);
            anvil.updateCraftingData();
            assertFalse(anvil.canCraft());
            anvil.tryCraft(smith, true);
            assertEquals(1, anvil.getStackInSlot(0).stackSize);
            assertEquals(1, smith.inventory.getStackInSlot(1).stackSize);
            assertEquals(temperature - 5, Heatable.getTemp(first));
            first.getTagCompound().removeTag("custom");
            anvil.updateCraftingData();
            assertTrue(anvil.canCraft());
            finishBatchHit(anvil, smith);
            ItemStack batch = anvil.getStackInSlot(slot);
            assertEquals(3, batch.stackSize);
            assertEquals(temperature - 3, Heatable.getTemp(batch));
            assertEquals(2, smith.inventory.getStackInSlot(1).stackSize);
            assertEquals(0, dropped(ComponentListMF.hotItem));
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest
    public static void steelBatchReturnsTheCoalDustPots(GameTestHelper helper) {
        Stations.begin(helper);
        try {
            FakePlayer smith = Modders.fresh(helper, Modders.SMITH);
            TileEntityAnvilMF anvil = steelBatch(helper, smith);
            for (int i = 1; i <= 2; i++) {
                assertTrue(anvil.canCraft());
                finishBatchHit(anvil, smith);
                ItemStack output = anvil.getStackInSlot(anvil.getSizeInventory() - 1);
                assertNotNull(output);
                assertEquals(i, output.stackSize);
                assertTrue(ItemStack.areItemStacksEqual(ComponentListMF.bar("Steel"), Heatable.getItem(output)));
                assertSame(ComponentListMF.clay_pot, smith.inventory.getStackInSlot(1).getItem());
                assertEquals(i, smith.inventory.getStackInSlot(1).stackSize);
            }
            assertEquals(0, dropped(ComponentListMF.hotItem));
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest
    public static void fullBackpackSpillsOnlyPaidPots(GameTestHelper helper) {
        Stations.begin(helper);
        try {
            FakePlayer smith = Modders.fresh(helper, Modders.SMITH);
            TileEntityAnvilMF anvil = coalFluxBatch(helper, smith);
            fillBackpack(smith);
            int output = anvil.getSizeInventory() - 1;
            anvil.setInventorySlotContents(output, new ItemStack(Items.stick));
            anvil.tryCraft(smith, true);
            assertEquals(3, anvil.getStackInSlot(0).stackSize);
            assertEquals(0, dropped(ComponentListMF.clay_pot));
            anvil.setInventorySlotContents(output, null);
            anvil.updateCraftingData();
            finishBatchHit(anvil, smith);
            assertEquals(2, anvil.getStackInSlot(0).stackSize);
            assertSame(ComponentListMF.coal_flux, anvil.getStackInSlot(output).getItem());
            assertEquals(1, dropped(ComponentListMF.clay_pot));
            assertEquals(0, dropped(ComponentListMF.coal_flux));
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    private static TileEntityAnvilMF anvilWithBarRecipe(GameTestHelper helper, ItemStack inOutput) {
        reload(tx -> {
            tx.add(
                    MFRecipes.ANVIL,
                    id("anvil", "bar"),
                    GridRecipe.shaped(
                            GridRecipe.Grid.ANVIL,
                            1,
                            1,
                            new Object[] { new ItemStack(junk) },
                            null,
                            new ItemStack(bar)).tool("hammer", 0).time(2).build(),
                    0);
            SpecialForging.stage(tx, new SpecialForging.SpecialCraft("ornate", bar, flour), 0);
            SpecialForging.stage(tx, new SpecialForging.SpecialCraft(SpecialForging.DRAGONFORGE, bar, seed), 0);
        });
        helper.setBlock(1, 1, 1, BlockListMF.anvilStone);
        TileEntityAnvilMF anvil = helper.assertTileEntityPresent(TileEntityAnvilMF.class, 1, 1, 1);
        anvil.setInventorySlotContents(0, new ItemStack(junk));
        anvil.setInventorySlotContents(anvil.getSizeInventory() - 1, inOutput);
        anvil.updateCraftingData();
        return anvil;
    }

    private static ItemStack forge(TileEntityAnvilMF anvil, FakePlayer smith) {
        int output = anvil.getSizeInventory() - 1;
        for (int hit = 0; hit < 40 && anvil.getStackInSlot(0) != null; hit++) {
            anvil.tryCraft(smith, hit % 2 == 0);
        }
        return anvil.getStackInSlot(output);
    }

    @GameTest
    public static void incompatibleDesignKeepsBothThePatternAndTheGrid(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        try {
            TileEntityAnvilMF anvil = anvilWithBarRecipe(helper, new ItemStack(ComponentListMF.dragon_heart));
            FakePlayer smith = holding(helper, new ItemStack(ToolListMF.hammerStone));
            int output = anvil.getSizeInventory() - 1;
            assertFalse(anvil.canCraft());
            anvil.tryCraft(smith, true);
            anvil.tryCraft(smith, false);
            assertSame(junk, anvil.getStackInSlot(0).getItem());
            assertSame(ComponentListMF.dragon_heart, anvil.getStackInSlot(output).getItem());
            anvil.setInventorySlotContents(output, new ItemStack(ComponentListMF.ornate_items));
            anvil.updateCraftingData();
            assertSame(flour, forge(anvil, smith).getItem());
            assertNull(anvil.getStackInSlot(0));
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest
    public static void ornateDesignTurnsTheResultIntoItsOrnateForm(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        try {
            TileEntityAnvilMF anvil = anvilWithBarRecipe(helper, new ItemStack(ComponentListMF.ornate_items));
            helper.setBlock(2, 1, 1, BlockListMF.forge);
            TileEntityForge nearby = helper.assertTileEntityPresent(TileEntityForge.class, 2, 1, 1);
            nearby.dragonHeartPower = 1F;
            FakePlayer smith = holding(helper, new ItemStack(ToolListMF.hammerStone));
            ResearchLogic.forceUnlock(smith, KnowledgeListMF.smeltDragonforge);
            assertSame(nearby, anvil.heartedForge(smith));
            ItemStack made = forge(anvil, smith);
            assertEquals(1F, nearby.dragonHeartPower, 0F);
            assertNotNull("the anvil made nothing", made);
            assertEquals("the design takes the ornate form and is used up", flour, made.getItem());
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest
    public static void withoutADesignTheResultIsPlain(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        try {
            TileEntityAnvilMF anvil = anvilWithBarRecipe(helper, null);
            ItemStack made = forge(anvil, holding(helper, new ItemStack(ToolListMF.hammerStone)));
            assertNotNull("the anvil made nothing", made);
            assertEquals(bar, made.getItem());
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    // endregion

    // region forge

    /** A lit forge at the given heat, with the piece in its slot. */
    private static TileEntityForge litForge(GameTestHelper helper, float heat, ItemStack piece) {
        helper.setBlock(1, 1, 1, BlockListMF.forge_active);
        TileEntityForge forge = helper.assertTileEntityPresent(TileEntityForge.class, 1, 1, 1);
        forge.fuel = 6000;
        forge.fuelTemperature = heat;
        forge.temperature = heat;
        forge.setInventorySlotContents(0, piece);
        return forge;
    }

    /** A heat profile for the item; tests over ticks each heat their own item, as the forge takes the first one. */
    private static void heatProfile(Item item, int work, int unstable, int max) {
        reload(
                tx -> tx.add(
                        MFRecipes.HEATING,
                        id("forge_heat", "piece"),
                        Heatable.of(Input.of(item), work, unstable, max),
                        0));
    }

    @GameTest
    public static void forgeRespectsTheColdLimitAndSavesTheLastPiece(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        try {
            heatProfile(bucket, 100, 500, 900);
            TileEntityForge forge = litForge(helper, 400F, ItemHeated.createHotItem(new ItemStack(bucket, 15), 800));
            FakePlayer smith = holding(helper, new ItemStack(bucket, 2));
            Chunk chunk = helper.getWorld().getChunkFromBlockCoords(forge.xCoord, forge.zCoord);
            chunk.isModified = false;
            BlockListMF.forge_active
                    .onBlockActivated(helper.getWorld(), forge.xCoord, forge.yCoord, forge.zCoord, smith, 1, 0, 0, 0);
            assertTrue("the added piece was not saved", chunk.isModified);
            assertEquals(16, forge.getStackInSlot(0).stackSize);
            assertEquals(1, smith.getHeldItem().stackSize);
            int temperature = ItemHeated.getTemp(forge.getStackInSlot(0));
            assertTrue(temperature < 800);
            assertFalse(forge.tryAddHeatable(smith.getHeldItem()));
            assertEquals(temperature, ItemHeated.getTemp(forge.getStackInSlot(0)));
            assertEquals(16, forge.getStackInSlot(0).stackSize);
            assertEquals(1, smith.getHeldItem().stackSize);
        } finally {
            Stations.end();
        }
        helper.succeed();
    }

    @GameTest(timeoutTicks = 400)
    public static void forgeHeatsAPieceUntilItCanBeWorked(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        heatProfile(ore, 100, 500, 900);
        TileEntityForge forge = litForge(helper, 400F, new ItemStack(ore));
        Stations.keepUntilFinished();
        helper.succeedWhen(() -> {
            ItemStack piece = forge.getStackInSlot(0);
            if (piece == null || piece.getItem() != ComponentListMF.hotItem) {
                return false;
            }
            assertEquals("the hot piece carries the ore", ore, Heatable.getItem(piece).getItem());
            return Heatable.getHeatableStage(piece) == 1;
        });
    }

    @GameTest(timeoutTicks = 400)
    public static void forgeRuinsAPieceHeatedPastItsLimit(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        heatProfile(pot, 50, 100, 150);
        TileEntityForge forge = litForge(helper, 800F, new ItemStack(pot));
        Stations.keepUntilFinished();
        helper.succeedWhen(() -> forge.getStackInSlot(0) == null);
    }

    @GameTest(timeoutTicks = 100)
    public static void forgeLeavesItemsWithoutAHeatProfileAlone(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        heatProfile(hammer, 100, 500, 900);
        TileEntityForge forge = litForge(helper, 400F, new ItemStack(seed));
        Stations.keepUntilFinished();
        helper.onEachTick("seed stays a seed", () -> assertEquals(seed, forge.getStackInSlot(0).getItem()));
        helper.succeedAtTimeout();
    }

    // endregion

    // region paint brush

    @GameTest
    public static void paintBrushTurnsTheBlockWithOil(GameTestHelper helper) throws Exception {
        helper.setBlock(1, 1, 1, BlockListMF.nailed_planks);
        FakePlayer painter = holding(helper, new ItemStack(ToolListMF.paint_brush));
        painter.inventory.setInventorySlotContents(1, new ItemStack(ComponentListMF.plant_oil));
        ResearchLogic.forceUnlock(painter, ResearchLogic.getResearch("paint_brush"));
        TestPos block = helper.absolute(1, 1, 1);

        painter.getHeldItem().getItem().onItemUse(
                painter.getHeldItem(),
                painter,
                helper.getWorld(),
                block.x(),
                block.y(),
                block.z(),
                1,
                0.5F,
                1F,
                0.5F);
        helper.assertBlockPresent(BlockListMF.refined_planks, 1, 1, 1);
        assertFalse("the oil is used", painter.inventory.hasItem(ComponentListMF.plant_oil));
        assertTrue("the empty jug comes back", painter.inventory.hasItem(FoodListMF.jug_empty));
        helper.succeed();
    }

    @GameTest
    public static void paintBrushLeavesOilInEquipmentSlots(GameTestHelper helper) {
        helper.setBlock(1, 1, 1, BlockListMF.nailed_planks);
        FakePlayer painter = Modders.fresh(helper, Modders.SMITH);
        painter.setCurrentItemOrArmor(0, new ItemStack(ToolListMF.paint_brush));
        ResearchLogic.forceUnlock(painter, ResearchLogic.getResearch("paint_brush"));
        painter.inventory.mainInventory = Arrays.copyOf(painter.inventory.mainInventory, 40);
        ItemStack oil = new ItemStack(ComponentListMF.plant_oil);
        painter.inventory.mainInventory[36] = oil;
        TestPos pos = helper.absolute(1, 1, 1);
        Runnable paint = () -> ToolListMF.paint_brush.onItemUse(
                painter.getHeldItem(),
                painter,
                helper.getWorld(),
                pos.x(),
                pos.y(),
                pos.z(),
                1,
                .5F,
                1F,
                .5F);
        paint.run();
        helper.assertBlockPresent(BlockListMF.nailed_planks, 1, 1, 1);
        assertSame(oil, painter.inventory.mainInventory[36]);
        assertEquals(1, oil.stackSize);
        assertFalse(painter.inventory.hasItem(FoodListMF.jug_empty));
        painter.inventory.setInventorySlotContents(35, new ItemStack(ComponentListMF.plant_oil));
        paint.run();
        helper.assertBlockPresent(BlockListMF.refined_planks, 1, 1, 1);
        assertSame(oil, painter.inventory.mainInventory[36]);
        assertEquals(1, oil.stackSize);
        assertTrue(painter.inventory.hasItem(FoodListMF.jug_empty));
        helper.succeed();
    }

    @GameTest
    public static void paintBrushWithoutOilDoesNothing(GameTestHelper helper) throws Exception {
        helper.setBlock(1, 1, 1, BlockListMF.nailed_planks);
        FakePlayer painter = holding(helper, new ItemStack(ToolListMF.paint_brush));
        ResearchLogic.forceUnlock(painter, ResearchLogic.getResearch("paint_brush"));
        TestPos block = helper.absolute(1, 1, 1);
        painter.getHeldItem().getItem().onItemUse(
                painter.getHeldItem(),
                painter,
                helper.getWorld(),
                block.x(),
                block.y(),
                block.z(),
                1,
                0.5F,
                1F,
                0.5F);
        helper.assertBlockPresent(BlockListMF.nailed_planks, 1, 1, 1);
        helper.succeed();
    }

    // endregion

    // region crucible

    @GameTest(timeoutTicks = 600)
    public static void crucibleOverLavaAlloysItsGrid(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        reload(
                tx -> tx.add(
                        MFRecipes.ALLOY,
                        id("alloy", "bar"),
                        new Alloy(new ItemStack(bar), 0, Arrays.asList(new ItemStack(ore), new ItemStack(seed))),
                        0));
        // Lava in a stone basin, the crucible on top taking its heat
        helper.setBlock(1, 0, 1, Blocks.stone);
        for (int[] side : new int[][] { { 0, 1 }, { 2, 1 }, { 1, 0 }, { 1, 2 } }) {
            helper.setBlock(side[0], 1, side[1], Blocks.stone);
        }
        helper.setBlock(1, 1, 1, Blocks.lava);
        helper.setBlock(1, 2, 1, BlockListMF.crucible);
        TileEntityCrucible crucible = helper.assertTileEntityPresent(TileEntityCrucible.class, 1, 2, 1);
        crucible.setInventorySlotContents(0, new ItemStack(ore));
        crucible.setInventorySlotContents(1, new ItemStack(seed));
        Stations.keepUntilFinished();
        int output = crucible.getSizeInventory() - 1;
        helper.succeedWhen(() -> {
            ItemStack made = crucible.getStackInSlot(output);
            if (made == null) {
                return false;
            }
            assertEquals(bar, made.getItem());
            assertNull("the grid paid its ore", crucible.getStackInSlot(0));
            assertNull("the grid paid its seed", crucible.getStackInSlot(1));
            return true;
        });
    }

    @GameTest(timeoutTicks = 60)
    public static void crucibleWithoutHeatDoesNotSmelt(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        reload(
                tx -> tx.add(
                        MFRecipes.ALLOY,
                        id("alloy", "cold"),
                        new Alloy(new ItemStack(flour), 0, Arrays.asList(new ItemStack(junk))),
                        0));
        helper.setBlock(1, 1, 1, BlockListMF.crucible);
        TileEntityCrucible crucible = helper.assertTileEntityPresent(TileEntityCrucible.class, 1, 1, 1);
        crucible.setInventorySlotContents(0, new ItemStack(junk));
        crucible.progress = crucible.progressMax - 2;
        Stations.keepUntilFinished();
        helper.onEachTick("nothing smelts", () -> assertNull(crucible.getStackInSlot(crucible.getSizeInventory() - 1)));
        helper.succeedAtTimeout();
    }

    // endregion

    /** A cold piece put on a hot stack in the forge cools the stack to their average, not warms itself for free. */
    @GameTest
    public static void aColdPieceCoolsTheHotStackItJoins(GameTestHelper helper) throws Exception {
        Stations.begin(helper);
        TileEntityForge forge = litForge(helper, 400F, ItemHeated.createHotItem(new ItemStack(ore), 800));
        assertTrue("the forge took no second piece", forge.tryAddHeatable(new ItemStack(ore)));
        ItemStack stack = forge.getStackInSlot(0);
        assertEquals("the stack did not grow", 2, stack.stackSize);
        int heat = ItemHeated.getTemp(stack);
        assertTrue("the cold piece came in at the stack's heat: " + heat, heat < 800);
        assertTrue("the stack cooled past the average: " + heat, heat > 300);
        helper.succeed();
    }
}
