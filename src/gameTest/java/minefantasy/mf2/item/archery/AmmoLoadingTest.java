package minefantasy.mf2.item.archery;

import static minefantasy.mf2.gametest.Assert.*;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;
import net.minecraftforge.event.entity.player.ArrowNockEvent;

import com.gtnewhorizons.horizonqa.api.GameTestHelper;
import com.gtnewhorizons.horizonqa.api.annotation.GameTest;
import com.gtnewhorizons.horizonqa.api.annotation.GameTestHolder;

import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import minefantasy.mf2.api.archery.AmmoMechanicsMF;
import minefantasy.mf2.api.crafting.engineer.ICrossbowPart;
import minefantasy.mf2.api.helpers.TacticalManager;
import minefantasy.mf2.entity.EntityArrowMF;
import minefantasy.mf2.gametest.Modders;
import minefantasy.mf2.gametest.Overrides;
import minefantasy.mf2.item.gadget.ItemCrossbow;
import minefantasy.mf2.item.list.ComponentListMF;
import minefantasy.mf2.item.list.CustomToolListMF;
import minefantasy.mf2.item.list.ToolListMF;
import minefantasy.mf2.mechanics.ArrowHandlerMF;
import xonin.backhand.api.core.BackhandUtils;

/**
 * Ammunition is neither made nor changed by loading and shooting: an arrow a bow of Infinity keeps on the bow is not
 * one to pick up as well, and a crossbow loads only bolts of the make already loaded.
 */
@GameTestHolder("minefantasy2")
public class AmmoLoadingTest {

    private AmmoLoadingTest() {}

    /** Shoots a loaded MineFantasy bow in survival; returns the arrow it fired. */
    private static EntityArrowMF shoot(GameTestHelper helper, ItemStack bow) {
        ItemStack arrows = CustomToolListMF.standard_arrow.construct("Iron");
        arrows.stackSize = 5;
        AmmoMechanicsMF.setAmmo(bow, arrows);
        FakePlayer archer = holding(helper, bow);
        archer.setItemInUse(bow, bow.getMaxItemUseDuration());
        // The arrow fired is the one that was not there before
        java.util.Set<Object> before = new java.util.HashSet<>(helper.getWorld().loadedEntityList);
        bow.getItem().onPlayerStoppedUsing(bow, archer.worldObj, archer, bow.getMaxItemUseDuration() - 30);
        for (Object entity : helper.getWorld().loadedEntityList) {
            if (entity instanceof EntityArrowMF && !before.contains(entity)) return (EntityArrowMF) entity;
        }
        return null;
    }

    @GameTest
    public static void aBowOfInfinityKeepsItsArrowAndLeavesNoneToPickUp(GameTestHelper helper) {
        ItemStack bow = new ItemStack(CustomToolListMF.standard_bow);
        bow.addEnchantment(Enchantment.infinity, 1);
        EntityArrowMF arrow = shoot(helper, bow);
        assertNotNull("the bow did not shoot", arrow);
        assertEquals("a bow of Infinity spent its arrow", 5, AmmoMechanicsMF.getAmmo(bow).stackSize);
        assertTrue("the kept arrow can be picked up as well", arrow.canBePickedUp != 1);
        arrow.setDead();
        helper.succeed();
    }

    @GameTest
    public static void aPlainBowSpendsItsArrowWhichCanBePickedUp(GameTestHelper helper) {
        ItemStack bow = new ItemStack(CustomToolListMF.standard_bow);
        EntityArrowMF arrow = shoot(helper, bow);
        assertNotNull("the bow did not shoot", arrow);
        assertEquals("the arrow was not spent", 4, AmmoMechanicsMF.getAmmo(bow).stackSize);
        assertEquals("the spent arrow cannot be picked up", 1, arrow.canBePickedUp);
        arrow.setDead();
        helper.succeed();
    }

    private static ItemStack bolts(String material, int count) {
        ItemStack bolts = CustomToolListMF.standard_bolt.construct(material);
        bolts.stackSize = count;
        return bolts;
    }

    /** Reloads a crossbow with a magazine once, from a stock of bolts; returns what is loaded after. */
    private static ItemStack reload(GameTestHelper helper, ItemStack loaded, ItemStack stock) {
        ItemStack bow = crossbow();
        AmmoMechanicsMF.putAmmoOnFirearm(bow, loaded);
        AmmoMechanicsMF.setAmmo(bow, stock);
        ItemCrossbow.setUseAction(bow, "reload");
        FakePlayer archer = holding(helper, bow);
        ToolListMF.crossbow_custom.onEaten(bow, archer.worldObj, archer);
        return AmmoMechanicsMF.getArrowOnBow(bow);
    }

    @GameTest
    public static void aCrossbowLoadsOnlyBoltsOfTheMakeLoaded(GameTestHelper helper) {
        ItemStack loaded = reload(helper, CustomToolListMF.standard_bolt.construct("Steel"), bolts("Iron", 4));
        assertEquals("an iron bolt joined the steel one", 1, loaded.stackSize);
        assertEquals(
                "the loaded bolt changed its make",
                CustomToolListMF.standard_bolt.construct("Steel").getTagCompound(),
                loaded.getTagCompound());
        helper.succeed();
    }

    @GameTest
    public static void aCrossbowLoadsMoreBoltsOfTheSameMake(GameTestHelper helper) {
        ItemStack loaded = reload(helper, CustomToolListMF.standard_bolt.construct("Iron"), bolts("Iron", 4));
        assertEquals("a second iron bolt was not loaded", 2, loaded.stackSize);
        helper.succeed();
    }

    private static FakePlayer holding(GameTestHelper helper, ItemStack bow) {
        FakePlayer archer = Modders.fresh(helper, Modders.SMITH);
        archer.inventory.clearInventory(null, -1);
        archer.inventory.currentItem = 0;
        archer.inventory.setInventorySlotContents(0, bow);
        archer.setPosition(
                helper.absolute(1, 1, 1).x() + .5,
                helper.absolute(1, 1, 1).y(),
                helper.absolute(1, 1, 1).z() + .5);
        return archer;
    }

    private static ItemStack crossbow() {
        return ToolListMF.crossbow_custom.constructCrossbow(
                (ICrossbowPart) ComponentListMF.crossbow_stock_wood,
                (ICrossbowPart) ComponentListMF.cross_arms_basic,
                (ICrossbowPart) ComponentListMF.cross_ammo);
    }

    public static final class Watch {

        boolean cancel = true;
        int attempts, drops;
        EntityArrowMF arrow;
        ItemStack replace;

        @SubscribeEvent
        public void join(EntityJoinWorldEvent event) {
            if (event.entity instanceof EntityItem) {
                drops++;
                event.setCanceled(true);
            }
            if (!(event.entity instanceof EntityArrowMF)) return;
            attempts++;
            arrow = (EntityArrowMF) event.entity;
            if (replace != null) AmmoMechanicsMF.putAmmoOnFirearm(replace, bolts("Steel", 1));
            if (cancel) event.setCanceled(true);
        }
    }

    private static void fire(FakePlayer user, ItemStack bow) {
        if (bow.getItem() instanceof ItemCrossbow) ItemCrossbow.setUseAction(bow, "fire");
        user.setItemInUse(bow, bow.getMaxItemUseDuration());
        bow.getItem().onPlayerStoppedUsing(bow, user.worldObj, user, bow.getMaxItemUseDuration() - 30);
    }

    @GameTest
    public static void canceledShotsRestoreBothArrowKindsAndBolts(GameTestHelper helper) {
        for (ItemStack ammo : new ItemStack[] { new ItemStack(Items.arrow),
                CustomToolListMF.standard_arrow.construct("Iron"), bolts("Iron", 1) }) {
            boolean magazine = ammo.getItem() == CustomToolListMF.standard_bolt;
            ItemStack bow = magazine ? crossbow() : new ItemStack(CustomToolListMF.standard_bow);
            FakePlayer user = holding(helper, bow);
            ammo.stackSize = 2;
            if (magazine) AmmoMechanicsMF.putAmmoOnFirearm(bow, ammo);
            else AmmoMechanicsMF.setAmmo(bow, ammo);
            Watch watch = new Watch();
            try (Overrides ignored = new Overrides().listen(watch)) {
                fire(user, bow);
                assertEquals("canceled projectile retried or skipped", 1, watch.attempts);
                assertEquals("wear on cancellation", 0, bow.getItemDamage());
                assertTrue(
                        "lost ammo",
                        ItemStack.areItemStacksEqual(
                                ammo,
                                magazine ? AmmoMechanicsMF.getArrowOnBow(bow) : AmmoMechanicsMF.getAmmo(bow)));
                watch.cancel = false;
                fire(user, bow);
                if (magazine) bow.getItem().onPlayerStoppedUsing(bow, user.worldObj, user, 71970);
                assertEquals("expected one retry", 2, watch.attempts);
                assertEquals("paid projectile", 1, watch.arrow.canBePickedUp);
                watch.arrow.setDead();
                assertEquals(
                        "wrong payment",
                        1,
                        (magazine ? AmmoMechanicsMF.getArrowOnBow(bow) : AmmoMechanicsMF.getAmmo(bow)).stackSize);
            }
        }
        helper.succeed();
    }

    @GameTest
    public static void infinityBoltSurvivesCancellationButCannotBeRecovered(GameTestHelper helper) {
        ItemStack bow = crossbow();
        bow.addEnchantment(Enchantment.infinity, 1);
        FakePlayer user = holding(helper, bow);
        ItemCrossbow.setUseAction(bow, "reload");
        bow.getItem().onEaten(bow, user.worldObj, user);
        bow = ItemStack.loadItemStackFromNBT(bow.writeToNBT(new NBTTagCompound()));
        user.inventory.setInventorySlotContents(0, bow);
        Watch watch = new Watch();
        try (Overrides ignored = new Overrides().listen(watch)) {
            fire(user, bow);
            assertTrue("free bolt lost on cancellation", AmmoMechanicsMF.isVirtualLoad(bow));
            ItemStack copy = bow.copy();
            AmmoMechanicsMF.dropAmmo(user.worldObj, copy, user.posX, user.posY, user.posZ);
            copy = bow.copy();
            copy.getTagCompound().getCompoundTag(AmmoMechanicsMF.arrowOnBowNBT).removeTag("MF_virtual");
            AmmoMechanicsMF.dropAmmo(user.worldObj, copy, user.posX, user.posY, user.posZ);
            assertEquals("salvaged free bolt", 0, watch.drops);
            watch.cancel = false;
            fire(user, bow);
            assertEquals("missing shot", 2, watch.attempts);
            assertTrue("recoverable free bolt", watch.arrow.canBePickedUp != 1);
            watch.arrow.setDead();
            assertNull("charge retained", AmmoMechanicsMF.getArrowOnBow(bow));
        }
        helper.succeed();
    }

    @GameTest
    public static void infinityLoadsRealStockOnceOnServer(GameTestHelper helper) {
        ItemStack bow = crossbow();
        bow.addEnchantment(Enchantment.infinity, 1);
        FakePlayer user = holding(helper, bow);
        AmmoMechanicsMF.setAmmo(bow, bolts("Magic", 2));
        ItemCrossbow.setUseAction(bow, "reload");
        try (Overrides ignored = new Overrides()
                .set(() -> user.worldObj.isRemote, v -> user.worldObj.isRemote = v, true)) {
            bow.getItem().onEaten(bow, user.worldObj, user);
            assertNull("client loaded", AmmoMechanicsMF.getArrowOnBow(bow));
        }
        bow.getItem().onEaten(bow, user.worldObj, user);
        bow.getItem().onEaten(bow, user.worldObj, user);
        assertEquals("stock", 1, AmmoMechanicsMF.getAmmo(bow).stackSize);
        assertEquals("magazine", 1, AmmoMechanicsMF.getArrowOnBow(bow).stackSize);
        assertFalse("paid magic bolt marked free", AmmoMechanicsMF.isVirtualLoad(bow));
        Watch watch = new Watch();
        watch.replace = bow;
        try (Overrides ignored = new Overrides().listen(watch)) {
            fire(user, bow);
            assertTrue(
                    "replacement overwritten",
                    ItemStack.areItemStacksEqual(bolts("Steel", 1), AmmoMechanicsMF.getArrowOnBow(bow)));
            assertTrue(
                    "missing refund",
                    ItemStack.areItemStacksEqual(bolts("Magic", 1), user.inventory.getStackInSlot(1)));
        }
        helper.succeed();
    }

    @GameTest
    public static void groundedBoltCanOnlyBeCollectedOnce(GameTestHelper helper) {
        ItemStack weapon = crossbow();
        FakePlayer user = holding(helper, weapon);
        AmmoMechanicsMF.putAmmoOnFirearm(weapon, bolts("Iron", 1));
        Watch watch = new Watch();
        watch.cancel = false;
        try (Overrides ignored = new Overrides().listen(watch)) {
            fire(user, weapon);
        }
        EntityArrowMF arrow = watch.arrow;
        NBTTagCompound state = new NBTTagCompound();
        arrow.writeEntityToNBT(state);
        state.setBoolean("inGround", true);
        state.setByte("shake", (byte) 0);
        arrow.readEntityFromNBT(state);
        arrow.onCollideWithPlayer(user);
        assertTrue("bolt not collected", arrow.isDead);
        arrow.onCollideWithPlayer(user);
        assertTrue(
                "duplicate or changed bolt",
                ItemStack.areItemStacksEqual(bolts("Iron", 1), user.inventory.getStackInSlot(1)));
        assertNull("second bolt", user.inventory.getStackInSlot(2));
        helper.succeed();
    }

    @GameTest
    public static void creativeCanDrawAndFireEmptyWeapons(GameTestHelper helper) {
        for (ItemStack weapon : new ItemStack[] { new ItemStack(CustomToolListMF.standard_bow), crossbow() }) {
            FakePlayer user = holding(helper, weapon);
            user.capabilities.isCreativeMode = true;
            Watch watch = new Watch();
            watch.cancel = false;
            try (Overrides ignored = new Overrides().listen(watch)) {
                weapon.getItem().onItemRightClick(weapon, user.worldObj, user);
                assertTrue("empty weapon did not start use", user.isUsingItem());
                if (weapon.getItem() instanceof ItemCrossbow) {
                    assertEquals("reload", ItemCrossbow.getUseAction(weapon));
                    weapon.getItem().onEaten(weapon, user.worldObj, user);
                    assertTrue(AmmoMechanicsMF.isVirtualLoad(weapon));
                    user.clearItemInUse();
                    user.isSwingInProgress = false;
                    weapon.getItem().onItemRightClick(weapon, user.worldObj, user);
                    assertEquals("fire", ItemCrossbow.getUseAction(weapon));
                }
                weapon.getItem().onPlayerStoppedUsing(weapon, user.worldObj, user, weapon.getMaxItemUseDuration() - 30);
                assertEquals("creative shot", 1, watch.attempts);
                assertTrue("free projectile recoverable", watch.arrow.canBePickedUp != 1);
                watch.arrow.setDead();
                assertNull(AmmoMechanicsMF.getAmmo(weapon));
                assertNull(AmmoMechanicsMF.getArrowOnBow(weapon));
                assertEquals(0, weapon.getItemDamage());
                user.capabilities.isCreativeMode = false;
                assertTrue(ArrowShot.shouldReload(user, weapon));
            }
        }
        helper.succeed();
    }

    @GameTest
    public static void magazineTracksRealBoltsAcrossReloadAndFire(GameTestHelper helper) {
        ItemStack weapon = crossbow();
        FakePlayer user = holding(helper, weapon);
        AmmoMechanicsMF.setAmmo(weapon, bolts("Iron", 2));
        for (int count = 1; count <= 2; count++) {
            ItemCrossbow.setUseAction(weapon, "reload");
            weapon.getItem().onEaten(weapon, user.worldObj, user);
            assertEquals(count, AmmoMechanicsMF.getGunAmmoCount(weapon));
        }
        weapon.getTagCompound().setInteger("MFammo", 0);
        assertFalse(AmmoMechanicsMF.isDepleted(weapon));
        assertEquals(2, AmmoMechanicsMF.getGunAmmoCount(weapon));
        Watch watch = new Watch();
        try (Overrides ignored = new Overrides().listen(watch)) {
            fire(user, weapon);
            assertEquals(2, AmmoMechanicsMF.getGunAmmoCount(weapon));
            watch.cancel = false;
            fire(user, weapon);
            watch.arrow.setDead();
            assertEquals(1, AmmoMechanicsMF.getGunAmmoCount(weapon));
            AmmoMechanicsMF.modifyAmmo(weapon, Integer.MAX_VALUE);
            assertEquals(1, AmmoMechanicsMF.getGunAmmoCount(weapon));
            AmmoMechanicsMF.modifyAmmo(weapon, -1);
            assertNull(AmmoMechanicsMF.getArrowOnBow(weapon));
            assertTrue(AmmoMechanicsMF.isDepleted(weapon));
            assertFalse(AmmoMechanicsMF.isFirearmLoaded(weapon));
            assertEquals(0, AmmoMechanicsMF.getGunAmmoCount(weapon));
        }
        helper.succeed();
    }

    @GameTest
    public static void vanillaInfinityAndDetachedBowsDoNotStartAModDraw(GameTestHelper helper) {
        ItemStack vanilla = new ItemStack(Items.bow);
        vanilla.addEnchantment(Enchantment.infinity, 1);
        FakePlayer player = holding(helper, vanilla);
        ArrowNockEvent event = new ArrowNockEvent(player, vanilla);
        new ArrowHandlerMF().readyBow(event);
        assertFalse(event.isCanceled());
        assertFalse(player.isUsingItem());
        ItemStack detached = new ItemStack(CustomToolListMF.standard_bow);
        AmmoMechanicsMF.setAmmo(detached, new ItemStack(Items.arrow));
        detached.getItem().onItemRightClick(detached, player.worldObj, player);
        assertFalse(player.isUsingItem());
        assertSame(vanilla, player.getHeldItem());
        helper.succeed();
    }

    @GameTest
    public static void offhandWeaponsPayOnlyForAcceptedShots(GameTestHelper helper) {
        if (Loader.isModLoaded("backhand")) {
            for (ItemStack weapon : new ItemStack[] { new ItemStack(CustomToolListMF.standard_bow), crossbow() }) {
                boolean magazine = weapon.getItem() instanceof ItemCrossbow;
                ItemStack main = new ItemStack(CustomToolListMF.standard_bow);
                AmmoMechanicsMF.setAmmo(main, new ItemStack(Items.arrow, 7));
                FakePlayer player = holding(helper, main);
                BackhandUtils.setPlayerOffhandItem(player, weapon);
                AmmoMechanicsMF.setAmmo(weapon, magazine ? bolts("Iron", 2) : new ItemStack(Items.arrow, 2));
                Runnable draw = () -> BackhandUtils.useOffhandItem(player, false, () -> {
                    weapon.getItem().onItemRightClick(weapon, player.worldObj, player);
                });
                if (magazine) {
                    draw.run();
                    assertEquals("reload", ItemCrossbow.getUseAction(weapon));
                    weapon.getItem().onEaten(weapon, player.worldObj, player);
                    player.clearItemInUse();
                    player.isSwingInProgress = false;
                    assertEquals(1, AmmoMechanicsMF.getGunAmmoCount(weapon));
                }
                Watch watch = new Watch();
                try (Overrides ignored = new Overrides().listen(watch)) {
                    for (int attempt = 1; attempt <= 2; attempt++) {
                        watch.cancel = attempt == 1;
                        draw.run();
                        assertSame(weapon, TacticalManager.itemInUse(player));
                        weapon.getItem().onPlayerStoppedUsing(
                                weapon,
                                player.worldObj,
                                player,
                                weapon.getMaxItemUseDuration() - 30);
                        player.clearItemInUse();
                        assertEquals(attempt, watch.attempts);
                        assertEquals(attempt - 1, weapon.getItemDamage());
                        assertEquals(magazine ? 1 : 3 - attempt, AmmoMechanicsMF.getAmmo(weapon).stackSize);
                        if (magazine) assertEquals(2 - attempt, AmmoMechanicsMF.getGunAmmoCount(weapon));
                        assertSame(main, player.getHeldItem());
                        assertEquals(7, AmmoMechanicsMF.getAmmo(main).stackSize);
                        assertEquals(0, main.getItemDamage());
                    }
                    watch.arrow.setDead();
                }
            }
        }
        helper.succeed();
    }
}
