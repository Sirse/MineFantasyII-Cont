package minefantasy.mf2.balance;

import static minefantasy.mf2.gametest.Assert.*;
import static minefantasy.mf2.item.list.CustomArmourListMF.*;
import static minefantasy.mf2.item.list.CustomToolListMF.*;

import java.io.IOException;

import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.DamageSource;
import net.minecraftforge.common.util.FakePlayer;

import com.gtnewhorizons.horizonqa.api.GameTestHelper;
import com.gtnewhorizons.horizonqa.api.annotation.GameTest;
import com.gtnewhorizons.horizonqa.api.annotation.GameTestHolder;

import minefantasy.mf2.api.helpers.ArmourCalculator;
import minefantasy.mf2.api.helpers.ItemQuality;
import minefantasy.mf2.api.helpers.TacticalManager;
import minefantasy.mf2.api.material.CustomMaterial;
import minefantasy.mf2.api.stamina.StaminaBar;
import minefantasy.mf2.config.ConfigStamina;
import minefantasy.mf2.gametest.Modders;
import minefantasy.mf2.gametest.Overrides;
import minefantasy.mf2.item.list.styles.DragonforgedStyle;
import minefantasy.mf2.item.list.styles.OrnateStyle;
import minefantasy.mf2.mechanics.StaminaMechanics;

@GameTestHolder("minefantasy2")
public final class BalanceTest {

    private static final double EPS = 1e-6;

    @GameTest
    public static void standardEquipment(GameTestHelper helper) throws IOException {
        ItemStack sword = standard_sword.construct("Steel", "OakWood");
        assertEquals(350, sword.getMaxDamage());
        ItemQuality.setGrade(sword, ItemQuality.Grade.SUPERIOR);
        for (int q : new int[] { 0, 100, 200 }) {
            ItemQuality.set(sword, q);
            ItemStack restored = ItemStack.loadItemStackFromNBT(sword.writeToNBT(new NBTTagCompound()));
            assertEquals(q == 0 ? 175 : q == 100 ? 700 : 1400, restored.getMaxDamage());
            assertEquals(6.5, BalanceExport.attack(restored), EPS);
        }
        String path = System.getProperty("minefantasy2tests.exportBalance");
        if (path != null)
            BalanceExport.write(Modders.fresh(helper, Modders.NOVICE), Modders.fresh(helper, Modders.SCHOLAR), path);
        helper.succeed();
    }

    @GameTest
    public static void partialPlate(GameTestHelper helper) {
        FakePlayer user = Modders.fresh(helper, Modders.NOVICE);
        user.setCurrentItemOrArmor(0, standard_waraxe.construct("BlackSteel", "GreatwoodWood"));
        ItemStack helm = standard_plate_helmet.construct("Void");
        user.setCurrentItemOrArmor(4, helm);
        assertEquals(1250, helm.getMaxDamage());
        assertEquals(3.2, ArmourCalculator.setTotalWeightOfWorn(user, false), EPS);
        assertEquals(.85, TacticalManager.resistMagic(user, DamageSource.magic), EPS);
        try (Overrides ignored = new Overrides().set(
                () -> ArmourCalculator.advancedDamageTypes,
                value -> ArmourCalculator.advancedDamageTypes = value,
                true)) {
            DamageSource axe = DamageSource.causePlayerDamage(user);
            // Void plate vs a 4:1 axe: 4.2 AC, weighted trait 1.5, -10% AP, 20% helmet coverage.
            assertEquals(.170015, standard_plate_helmet.getProperties(user, helm, axe, 20, 0).AbsorbRatio, EPS);
            assertEquals(.42, standard_plate_helmet.getDRValue(user, helm, DamageSource.cactus), EPS);
            helm.setItemDamage(250);
            assertEquals(4.2, ArmourCalculator.getArmourValueMod(helm, 4.2F), EPS);
            helm.setItemDamage(750);
            assertEquals(2.1, ArmourCalculator.getArmourValueMod(helm, 4.2F), EPS);
            helm.setItemDamage(1237);
            assertEquals(.42, ArmourCalculator.getArmourValueMod(helm, 4.2F), EPS);
        }
        helper.succeed();
    }

    @GameTest
    public static void forgedSets(GameTestHelper helper) {
        FakePlayer user = Modders.fresh(helper, Modders.NOVICE);
        plate.equip(user, "Steel");
        assertSame(standard_plate_boots, user.getEquipmentInSlot(1).getItem());
        assertSame(standard_plate_legs, user.getEquipmentInSlot(2).getItem());
        assertSame(standard_plate_chest, user.getEquipmentInSlot(3).getItem());
        assertSame(standard_plate_helmet, user.getEquipmentInSlot(4).getItem());
        ArmourCalculator.updateWeights(user);
        assertEquals(40, ArmourCalculator.getTotalWeightOfWorn(user, true), EPS);
        assertEquals(40, ArmourCalculator.getTotalWeightOfWorn(user, false), EPS);
        try (Overrides ignored = new Overrides().set(
                () -> ArmourCalculator.advancedDamageTypes,
                value -> ArmourCalculator.advancedDamageTypes = value,
                false)) {
            assertEquals(
                    .528,
                    OrnateStyle.ornate_plate_helmet
                            .getDRValue(user, OrnateStyle.ornate_plate_helmet.construct("Steel"), DamageSource.cactus),
                    EPS);
            assertEquals(
                    .792,
                    DragonforgedStyle.dragonforged_plate_helmet.getDRValue(
                            user,
                            DragonforgedStyle.dragonforged_plate_helmet.construct("Steel"),
                            DamageSource.cactus),
                    EPS);
        }
        helper.succeed();
    }

    @GameTest
    public static void staminaModifiers(GameTestHelper helper) throws IOException {
        BalanceExport.controls(null, Modders.fresh(helper, Modders.SCHOLAR));
        BalanceExport.difficulty(null, Modders.fresh(helper, Modders.NOVICE));
        helper.succeed();
    }

    @GameTest
    public static void weaponWeightAndArmour(GameTestHelper helper) {
        FakePlayer user = Modders.fresh(helper, Modders.NOVICE);
        ItemStack steel = standard_sword.construct("Steel", "OakWood");
        ItemStack light = standard_sword.construct("Void", "OakWood");
        ItemStack heavy = standard_sword.construct("BlackSteel", "OakWood");
        try (Overrides ignored = new Overrides()
                .set(() -> StaminaBar.scaleDifficulty, v -> StaminaBar.scaleDifficulty = v, false)
                .set(() -> StaminaBar.configArmourWeightModifier, v -> StaminaBar.configArmourWeightModifier = v, 1F)
                .set(() -> StaminaBar.decayModifierCfg, v -> StaminaBar.decayModifierCfg = v, 1F)
                .set(() -> ConfigStamina.weaponModifier, v -> ConfigStamina.weaponModifier = v, 1F)) {
            for (int armour = 1; armour <= 2; armour++) {
                if (armour == 2) plate.equip(user, "Steel");
                ArmourCalculator.updateWeights(user);
                user.setCurrentItemOrArmor(0, steel);
                float base = StaminaMechanics.getHitCost(user, user);
                assertEquals(.8712 * armour, base, EPS);
                user.setCurrentItemOrArmor(0, light);
                assertEquals(.4752 * armour, StaminaMechanics.getHitCost(user, user), EPS);
                assertEquals(.4752 * armour, base * BalanceExport.weightRatio(user, standard_sword, light, steel), EPS);
                user.setCurrentItemOrArmor(0, heavy);
                assertEquals(1.0032 * armour, StaminaMechanics.getHitCost(user, user), EPS);
                assertEquals(
                        1.0032 * armour,
                        base * BalanceExport.weightRatio(user, standard_sword, heavy, steel),
                        EPS);
            }
        }
        helper.succeed();
    }

    @GameTest
    public static void densityThresholds(GameTestHelper helper) {
        FakePlayer user = Modders.fresh(helper, Modders.NOVICE);
        CustomMaterial metal = CustomMaterial.getMaterial("Mithium");
        try (Overrides ignored = new Overrides().keep(() -> metal.density, v -> metal.density = v)
                .set(() -> ArmourCalculator.slowRate, v -> ArmourCalculator.slowRate = v, 1F)
                .set(() -> StaminaBar.configArmourWeightModifier, v -> StaminaBar.configArmourWeightModifier = v, 1F)) {
            float bare = StaminaMechanics.getJumpDecay(user);
            for (float delta : new float[] { -.01F, 0, .01F }) {
                metal.density = 1.25F + delta;
                scale.equip(user, metal.name);
                ArmourCalculator.updateWeights(user);
                assertEquals(
                        bare * (delta > 0 ? 1 + metal.density * 8 / 40 : 1),
                        StaminaMechanics.getJumpDecay(user),
                        EPS);
                metal.density = 1.875F + delta;
                plate.equip(user, metal.name);
                ArmourCalculator.updateWeights(user);
                assertEquals(delta > 0 ? -16 * delta : 0, ArmourCalculator.getSpeedModForWeight(user), 1e-5);
                assertEquals(2, ArmourCalculator.getEquipmentBulk(user), EPS);
            }
        } finally {
            ArmourCalculator.updateWeights(user);
        }
        helper.succeed();
    }

    @GameTest
    public static void actionCosts(GameTestHelper helper) {
        FakePlayer user = Modders.fresh(helper, Modders.NOVICE);
        user.setCurrentItemOrArmor(0, standard_sword.construct("Steel", null));
        try (Overrides ignored = new Overrides()
                .set(() -> StaminaBar.scaleDifficulty, v -> StaminaBar.scaleDifficulty = v, false)
                .set(() -> StaminaBar.configArmourWeightModifier, v -> StaminaBar.configArmourWeightModifier = v, 1F)
                .set(() -> StaminaBar.decayModifierCfg, v -> StaminaBar.decayModifierCfg = v, 1F)
                .set(() -> StaminaBar.pauseModifier, v -> StaminaBar.pauseModifier = v, 1F)
                .set(() -> StaminaBar.defaultMax, v -> StaminaBar.defaultMax = v, 100F)
                .set(() -> ConfigStamina.bowModifier, v -> ConfigStamina.bowModifier = v, 1F)
                .set(() -> ConfigStamina.weaponModifier, v -> ConfigStamina.weaponModifier = v, 1F)
                .set(() -> ConfigStamina.sprintModifier, v -> ConfigStamina.sprintModifier = v, 1F)) {
            user.setCurrentItemOrArmor(4, standard_scale_helmet.construct("Steel"));
            user.setCurrentItemOrArmor(3, standard_scale_chest.construct("Steel"));
            ArmourCalculator.updateWeights(user);
            assertEquals(10, ArmourCalculator.getTotalWeightOfWorn(user, false), EPS);
            assertEquals(.5, StaminaMechanics.getJumpDecay(user), EPS);
            user.setSprinting(true);
            assertEquals(1.0 / 48, StaminaMechanics.getConstantDecay(user), EPS);
            user.setSprinting(false);
            EntityZombie target = new EntityZombie(user.worldObj);
            target.posY = user.posY + .5;
            assertEquals(.66, StaminaMechanics.getHitCost(user, target), EPS);
            target.posY = user.posY - 1;
            assertEquals(.44, StaminaMechanics.getHitCost(user, target), EPS);
            target.posY = user.posY + 1;
            StaminaBar.setStaminaValue(user, 10F);
            StaminaMechanics.onAttack(user, target);
            assertEquals(9.01, StaminaBar.getStaminaValue(user), EPS);
            assertEquals(50, StaminaBar.getIdleTime(user), EPS);
            assertEquals(0, StaminaMechanics.getRegenRate(user), EPS);
            user.setCurrentItemOrArmor(1, standard_scale_boots.construct("Steel"));
            ArmourCalculator.updateWeights(user);
            assertEquals(.675, StaminaMechanics.getJumpDecay(user), EPS);
            ItemStack bow = new ItemStack(Items.bow);
            assertEquals(1.0 / 24, StaminaMechanics.getActionDecay(user, false, bow), EPS);
            assertEquals(.084375, StaminaMechanics.getActionDecay(user, true, bow), EPS);
            user.ridingEntity = target;
            assertEquals(1.0 / 24, StaminaMechanics.getActionDecay(user, true, bow), EPS);
            user.ridingEntity = null;
            user.capabilities.isCreativeMode = true;
            assertEquals(0, StaminaMechanics.getActionDecay(user, true, bow), EPS);
        }
        helper.succeed();
    }
}
