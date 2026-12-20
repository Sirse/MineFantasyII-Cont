package minefantasy.mf2.item.weapon;

import static minefantasy.mf2.gametest.Assert.*;

import java.util.UUID;

import net.minecraft.entity.Entity;
import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.item.ItemStack;
import net.minecraftforge.common.util.FakePlayer;

import com.gtnewhorizons.horizonqa.api.GameTestHelper;
import com.gtnewhorizons.horizonqa.api.annotation.GameTest;
import com.gtnewhorizons.horizonqa.api.annotation.GameTestHolder;
import com.mojang.authlib.GameProfile;

import minefantasy.mf2.api.helpers.CustomToolHelper;
import minefantasy.mf2.api.stamina.StaminaBar;
import minefantasy.mf2.gametest.Modders;
import minefantasy.mf2.gametest.Overrides;
import minefantasy.mf2.item.list.CustomToolListMF;

@GameTestHolder("minefantasy2")
public class LanceCombatTest {

    @GameTest
    public static void mountedStrikeUsesTheLanceAndDismountsOnlyOnHit(GameTestHelper helper) {
        EntityZombie rider = new EntityZombie(helper.getWorld());
        EntityZombie target = new EntityZombie(helper.getWorld());
        EntityZombie mount = new EntityZombie(helper.getWorld());
        EntityZombie otherMount = new EntityZombie(helper.getWorld());
        rider.mountEntity(mount);
        target.mountEntity(otherMount);
        ItemStack lance = CustomToolHelper.construct(CustomToolListMF.standard_lance, "Steel", "OakWood");
        rider.setCurrentItemOrArmor(0, lance);
        ItemLance weapon = (ItemLance) lance.getItem();
        float base = weapon.modifyDamage(lance, rider, target, 10F, false);
        mount.motionX = .5;
        float expected = base + weapon.getJoustDamage(lance);
        assertEquals(expected, weapon.modifyDamage(lance, rider, target, 10F, false), .001F);
        assertSame(otherMount, target.ridingEntity);
        target.setCurrentItemOrArmor(
                0,
                CustomToolHelper.construct(CustomToolListMF.standard_sword, "Copper", "OakWood"));
        assertEquals(expected, weapon.modifyDamage(lance, rider, target, 10F, true), .001F);
        assertNull(target.ridingEntity);
        assertSame(mount, rider.ridingEntity);
        helper.succeed();
    }

    @GameTest
    public static void mountedWeaponsSignalOneCriticalHit(GameTestHelper helper) {
        try (Overrides ignored = new Overrides()
                .set(() -> StaminaBar.isSystemActive, v -> StaminaBar.isSystemActive = v, false)) {
            for (ItemWeaponMF weapon : new ItemWeaponMF[] { CustomToolListMF.standard_spear,
                    CustomToolListMF.standard_lance }) {
                int[] hits = { 0 };
                FakePlayer rider = new FakePlayer(
                        helper.getWorld(),
                        new GameProfile(UUID.randomUUID(), Modders.SMITH)) {

                    @Override
                    public void onCriticalHit(Entity target) {
                        hits[0]++;
                    }
                };
                EntityZombie target = new EntityZombie(helper.getWorld());
                rider.ridingEntity = new EntityZombie(helper.getWorld());
                rider.ridingEntity.motionX = .5;
                ItemStack stack = CustomToolHelper.construct(weapon, "Steel", "OakWood");
                rider.setCurrentItemOrArmor(0, stack);
                weapon.modifyDamage(stack, rider, target, 10F, false);
                assertEquals(0, hits[0]);
                weapon.modifyDamage(stack, rider, target, 10F, true);
                assertEquals(1, hits[0]);
            }
        }
        helper.succeed();
    }
}
