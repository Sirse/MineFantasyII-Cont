package minefantasy.mf2.mechanics;

import java.util.Arrays;
import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.EnumAction;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemSword;
import net.minecraft.item.ItemTool;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;

import minefantasy.mf2.MineFantasyII;
import minefantasy.mf2.api.helpers.ArmourCalculator;
import minefantasy.mf2.api.helpers.TacticalManager;
import minefantasy.mf2.api.stamina.IStaminaWeapon;
import minefantasy.mf2.api.stamina.StaminaBar;
import minefantasy.mf2.config.ConfigClient;
import minefantasy.mf2.config.ConfigStamina;
import minefantasy.mf2.integration.Offhand;
import minefantasy.mf2.network.packet.StaminaPacket;

public class StaminaMechanics {

    private static boolean hurtAdreneline = true;
    private static int bowSeconds = 30;

    public static void tickEntity(EntityLivingBase entity) {
        if (entity.ticksExisted % 20 == 0) {
            ArmourCalculator.setTotalWeightOfWorn(entity, true);
            ArmourCalculator.setTotalWeightOfWorn(entity, false);
        }

        float[] values = new float[] { StaminaBar.getStaminaValue(entity), StaminaBar.getTotalMaxStamina(entity) };
        if (entity.worldObj.isRemote) {
            if (ConfigClient.playBreath && !StaminaBar.isPercentStamAvailable(entity, 0.2F, false)
                    && !entity.isInsideOfMaterial(Material.water)) {
                if (entity.ticksExisted % 20 == 0) {
                    entity.playSound("mob.blaze.breathe", 0.1F, 1.8F);
                }
                if ((entity.ticksExisted + 5) % 20 == 0) {
                    entity.playSound("mob.blaze.breathe", 0.15F, 1.5F);
                }
            }
            return;
        }
        float decay = getConstantDecay(entity);
        // Decay
        if (decay > 0) {
            if (values[0] > 0) {
                StaminaBar.modifyStaminaValue(entity, -decay);
            }
            StaminaBar.setIdleTime(entity, 60F * getIdleRate(entity));
        }

        // Regen
        if (decay <= 0 && StaminaBar.getIdleTime(entity) <= 0) {
            float regen = getRegenRate(entity);
            if (values[0] < values[1]) {
                StaminaBar.modifyStaminaValue(entity, regen);
            }
        }
        // Bonus Regen
        if (decay <= 0) {
            float regen = StaminaBar.getRegenBonus(entity);
            if (values[0] < values[1]) {
                StaminaBar.modifyStaminaValue(entity, regen);
            }
        }

        // out of stamina
        if (values[0] <= 0) {
            if (ConfigStamina.affectSpeed) {
                PotionEffect slow = entity.getActivePotionEffect(Potion.moveSlowdown);
                if (slow == null || slow.getDuration() <= 10) {
                    entity.addPotionEffect(new PotionEffect(Potion.moveSlowdown.id, 40));
                }
            }
            PotionEffect hunger = entity.getActivePotionEffect(Potion.hunger);
            if (hunger == null || hunger.getDuration() <= 10) {
                entity.addPotionEffect(new PotionEffect(Potion.hunger.id, 40));
            }
            // Drain air when exhausted, you will drown faster
            if (isInWater(entity) && entity.getAir() > -20 && entity.ticksExisted % 20 == 0) {
                entity.setAir(entity.getAir() - 1);
            }
            if (entity instanceof EntityPlayer && TacticalManager.shouldStaminaBlock) {
                EntityPlayer player = (EntityPlayer) entity;
                ItemStack guard = TacticalManager.raisedGuard(player);
                if (Offhand.isShield(guard)) Offhand.lowerShield(player);
                else if (guard != null) player.clearItemInUse();
            }
        }
        // This phase decreases the cooldown
        if (StaminaBar.getIdleTime(entity) > 0) {
            StaminaBar.ModifyIdleTime(entity, -1);
        }
        if (StaminaBar.getFlashTime(entity) > 0) {
            StaminaBar.ModifyFlashTime(entity, -1);
        }

        // REFRESH
        StaminaBar.refreshSystem(entity);

        StaminaBar.tickBonus(entity);
        StaminaBar.tickBonusRegen(entity);

        if (entity instanceof EntityPlayer) {
            syncStamina((EntityPlayer) entity);
        }
    }

    /** What each player's client last got, to send only what changed. */
    private static final Map<EntityPlayer, float[]> sent = new WeakHashMap<EntityPlayer, float[]>();

    private static void syncStamina(EntityPlayer player) {
        if (player.worldObj.isRemote || !(player instanceof EntityPlayerMP)) {
            return;
        }
        float[] current = new float[] { StaminaBar.getStaminaValue(player), StaminaBar.getBaseMaxStamina(player),
                StaminaBar.getFlashTime(player), StaminaBar.getBonusStamina(player) };
        if (!shouldSync(sent.get(player), current, player.ticksExisted)) {
            return;
        }
        sent.put(player, current);
        StaminaPacket packet = new StaminaPacket(current, player);
        MineFantasyII.packetHandler.sendPacketToPlayer(packet.generatePacket(), (EntityPlayerMP) player);
    }

    /**
     * Whether a client that last got {@code last} (null for nothing yet) should get {@code current}: stamina, base max,
     * flash time and bonus. A change of max or bonus, running out or filling up, and a flash starting or ending go at
     * once; stamina flowing and the flash counting down go every fourth tick, and all of it every three seconds.
     */
    static boolean shouldSync(float[] last, float[] current, int tick) {
        if (last == null || tick % 60 == 0) return true;
        if (Arrays.equals(last, current)) return false;
        if (last[1] != current[1] || last[3] != current[3]) return true;
        if (last[0] <= 0 != current[0] <= 0 || last[2] <= 0 != current[2] <= 0) return true;
        if (current[0] >= current[1] + current[3] && last[0] < last[1] + last[3]) return true;
        return tick % 4 == 0;
    }

    public static float getConstantDecay(EntityLivingBase user) {
        if (user instanceof EntityPlayer && ((EntityPlayer) user).capabilities.isCreativeMode) {
            return 0F;
        }
        float value = 0.0F;
        boolean countArmour = false;

        if (user.isSprinting() && ConfigStamina.sprintModifier > 0 && user.ridingEntity == null) {
            float sprintingSeconds = 60F;
            countArmour = true;// Armour gets factored in with sprinting
            value += (5F / sprintingSeconds) * ConfigStamina.sprintModifier;
        }
        if (user instanceof EntityPlayer) {
            // The item in use, not the held one: a bow drawn in the offhand (Backhand) is not the held item
            ItemStack using = TacticalManager.itemInUse((EntityPlayer) user);
            if (using != null && ConfigStamina.bowModifier > 0) {
                if (using.getItemUseAction() == EnumAction.bow) {
                    // Item gets factored in with bow
                    value += StaminaBar.getDefaultMax(user) / 20F / bowSeconds * ConfigStamina.bowModifier;
                }
            }
        }
        return value * StaminaBar.getBaseDecayModifier(user, countArmour, true);
    }

    public static float getRegenRate(EntityLivingBase user) {
        if (user instanceof EntityPlayer && ((EntityPlayer) user).capabilities.isCreativeMode) {
            return 100F;
        }
        if (StaminaBar.getIdleTime(user) > 0) {
            return 0;
        }
        if (isInWater(user) && user.getActivePotionEffect(Potion.waterBreathing) == null) {
            return 0;// can't catch your breath when underwater
        }
        // The base time it takes to regen
        float value = StaminaBar.getTotalMaxStamina(user) / 20 / ConfigStamina.fullRegenSeconds;
        if (hurtAdreneline && user.getHealth() <= 2F) {
            value *= 1.5F;
        }
        return value * StaminaBar.getBaseRegenModifier(user, true, true);
    }

    private static boolean isInWater(EntityLivingBase user) {
        return user.isInsideOfMaterial(Material.water);
    }

    public static float getIdleRate(EntityLivingBase user) {
        float value = 1.0F;

        if (hurtAdreneline && user.getHealth() <= 4F) {
            value *= 0.2F;
        }

        return value * StaminaBar.getBaseIdleModifier(user, true, true);
    }

    public static void onJump(EntityLivingBase user) {
        if (user.worldObj.isRemote) {
            return;
        }
        float stam = StaminaBar.getStaminaValue(user);
        if (stam > 0) {
            StaminaBar.modifyStaminaValue(user, -getJumpDecay(user));
        }
        StaminaBar.setIdleTime(user, 40F * getIdleRate(user));
    }

    public static float getJumpDecay(EntityLivingBase user) {
        float value = 2.0F;

        if (user.isSprinting()) {
            value = 3.0F;
        }
        return value * StaminaBar.getBaseDecayModifier(user, true, false);
    }

    public static void onAttack(EntityLivingBase user, Entity target) {
        applyHitFatigue(user, 1.0F * TacticalManager.getHighgroundModifier(target, user, 1.5F));
    }

    public static void applyHitFatigue(EntityLivingBase user, float modifier) {
        float stam = StaminaBar.getStaminaValue(user);

        if (stam > 0) {
            StaminaBar.modifyStaminaValue(user, -getWeaponModifier(user) * modifier);
        }
        StaminaBar.setIdleTime(user, 50F * getIdleRate(user));
    }

    public static float getWeaponModifier(EntityLivingBase user) {
        ItemStack weapon = user.getHeldItem();
        float value = 0.0F;

        if (weapon != null) {
            value = 2F;

            if (weapon.getItem() instanceof IStaminaWeapon) {
                value = ((IStaminaWeapon) weapon.getItem()).getStaminaDrainOnHit(user, weapon);
            } else {
                if (weapon.getItem() instanceof ItemSword) {
                    value = 5;
                }
                if (weapon.getItem() instanceof ItemTool) {
                    value = 10;
                }
            }
        }

        return value * ConfigStamina.weaponModifier * StaminaBar.getBaseDecayModifier(user, true, true);
    }
}
