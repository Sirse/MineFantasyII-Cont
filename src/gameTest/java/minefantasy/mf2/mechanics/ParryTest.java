package minefantasy.mf2.mechanics;

import static minefantasy.mf2.gametest.Assert.*;

import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.item.ItemStack;
import net.minecraft.util.DamageSource;
import net.minecraftforge.common.util.FakePlayer;

import com.gtnewhorizons.horizonqa.api.GameTestHelper;
import com.gtnewhorizons.horizonqa.api.TestPos;
import com.gtnewhorizons.horizonqa.api.annotation.GameTest;
import com.gtnewhorizons.horizonqa.api.annotation.GameTestHolder;

import minefantasy.mf2.api.helpers.CustomToolHelper;
import minefantasy.mf2.api.helpers.TacticalManager;
import minefantasy.mf2.api.knowledge.ResearchLogic;
import minefantasy.mf2.api.stamina.StaminaBar;
import minefantasy.mf2.gametest.Modders;
import minefantasy.mf2.gametest.Overrides;
import minefantasy.mf2.item.gadget.ItemCrossbow;
import minefantasy.mf2.item.list.CustomToolListMF;
import minefantasy.mf2.item.list.ToolListMF;

/**
 * Parrying, as the book tells it: a blocking player turns aside a blow from in front, not from behind; a player who has
 * learned autoparry does it without blocking; and after a parry the next waits for its cooldown.
 */
@GameTestHolder("minefantasy2")
public class ParryTest {

    private ParryTest() {}

    /** A player with a sword, facing along +z. */
    private static FakePlayer fencer(GameTestHelper helper, boolean blocking) {
        FakePlayer player = Modders.fresh(helper, Modders.SMITH);
        TestPos at = helper.absolute(3, 1, 3);
        player.setPositionAndRotation(at.x() + 0.5, at.y(), at.z() + 0.5, 0F, 0F);
        player.rotationYawHead = 0F;
        ItemStack sword = CustomToolHelper.construct(CustomToolListMF.standard_sword, "iron", "oakwood");
        player.inventory.currentItem = 0;
        player.inventory.setInventorySlotContents(0, sword);
        if (blocking) {
            player.setItemInUse(sword, 72000);
        }
        return player;
    }

    /** A zombie two blocks along z from the player: in front for +2, behind for -2. */
    private static EntityZombie zombie(GameTestHelper helper, int dz) {
        EntityZombie zombie = new EntityZombie(helper.getWorld());
        TestPos at = helper.absolute(3, 1, 3 + dz);
        zombie.setPosition(at.x() + 0.5, at.y(), at.z() + 0.5);
        return zombie;
    }

    private static boolean parries(FakePlayer player, EntityZombie zombie) {
        return TacticalManager.canParry(DamageSource.causeMobDamage(zombie), player, zombie, player.getHeldItem());
    }

    private interface Check {

        void run();
    }

    /** With the stamina system off, so a fresh player's empty stamina does not decide it. */
    private static void withoutStamina(Check check) {
        try (Overrides overrides = new Overrides()
                .set(() -> StaminaBar.isSystemActive, v -> StaminaBar.isSystemActive = v, false)) {
            check.run();
        }
    }

    @GameTest
    public static void aBlockTurnsAsideABlowFromInFrontOnly(GameTestHelper helper) {
        withoutStamina(() -> {
            FakePlayer player = fencer(helper, true);
            assertTrue("the fake player does not block", player.isBlocking());
            assertTrue("a blow from in front was not parried", parries(player, zombie(helper, 2)));
            assertFalse("a blow from behind was parried", parries(player, zombie(helper, -2)));
        });
        helper.succeed();
    }

    @GameTest
    public static void withoutABlockOnlyAutoparryParries(GameTestHelper helper) {
        withoutStamina(() -> {
            FakePlayer player = fencer(helper, false);
            assertFalse("a player not blocking parried", parries(player, zombie(helper, 2)));
            ResearchLogic.forceUnlock(player, ResearchLogic.getResearch("autoparry"));
            assertTrue("autoparry did not parry", parries(player, zombie(helper, 2)));
        });
        helper.succeed();
    }

    @GameTest
    public static void aParryWaitsForItsCooldown(GameTestHelper helper) {
        withoutStamina(() -> {
            FakePlayer player = fencer(helper, true);
            Parrying.setParryCooldown(player, 20);
            assertFalse("a parry came during the cooldown", parries(player, zombie(helper, 2)));
            Parrying.setParryCooldown(player, 0);
            assertTrue(parries(player, zombie(helper, 2)));
        });
        helper.succeed();
    }

    @GameTest
    public static void replacedSwordCannotGuardOrDodge(GameTestHelper helper) {
        withoutStamina(() -> {
            FakePlayer player = fencer(helper, true);
            ItemStack old = player.getHeldItem();
            assertTrue(Dodging.canDodge(player));
            player.setCurrentItemOrArmor(0, old.copy());
            EntityZombie enemy = zombie(helper, 2);
            assertFalse(Dodging.canDodge(player));
            assertEquals(4F, Parrying.parry(player, enemy, DamageSource.causeMobDamage(enemy), 4F, true), 0F);
            assertEquals(0, old.getItemDamage());
            assertEquals(0, player.getHeldItem().getItemDamage());
        });
        helper.succeed();
    }

    @GameTest
    public static void crossbowReloadDoesNotCountAsAGuard(GameTestHelper helper) {
        FakePlayer player = fencer(helper, false);
        ItemStack crossbow = new ItemStack(ToolListMF.crossbow_custom);
        player.setCurrentItemOrArmor(0, crossbow);
        ItemCrossbow.setUseAction(crossbow, "reload");
        player.setItemInUse(crossbow, 100);
        assertTrue(player.isBlocking());
        assertFalse(Dodging.canDodge(player));
        assertNull(TacticalManager.raisedGuard(player));
        helper.succeed();
    }
}
