package minefantasy.mf2.mechanics;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.player.ArrowLooseEvent;
import net.minecraftforge.event.entity.player.ArrowNockEvent;

import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import minefantasy.mf2.api.archery.AmmoMechanicsMF;
import minefantasy.mf2.api.stamina.StaminaBar;
import minefantasy.mf2.config.ConfigStamina;
import minefantasy.mf2.item.archery.ArrowShot;
import minefantasy.mf2.item.archery.ItemBowMF;

public class ArrowHandlerMF {

    @SubscribeEvent
    public void readyBow(ArrowNockEvent event) {
        EntityPlayer user = event.entityPlayer;
        ItemStack bow = event.result;
        if (user == null || bow == null || !(bow.getItem() instanceof ItemBowMF) || !ArrowShot.held(user, bow)) return;
        if (AmmoMechanicsMF.getAmmo(bow) == null && !ArrowShot.infinite(user, bow)) return;
        // Writing to the bow here would replace the stack on sync and interrupt the draw.
        user.setItemInUse(bow, bow.getMaxItemUseDuration());
        event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void applyExhaustArrow(ArrowLooseEvent event) {
        if (StaminaBar.isSystemActive && !StaminaBar.isAnyStamina(event.entityPlayer, false)) {
            if (ConfigStamina.weaponDrain < 1.0F) event.charge *= ConfigStamina.weaponDrain;
        }
    }

    /**
     * A MineFantasy bow fires what is loaded into it, ahead of Battlegear, which would otherwise shoot any ItemBow from
     * a carried quiver and leave the loaded arrow in place.
     */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public void fireLoadedBow(ArrowLooseEvent event) {
        if (event.bow != null && event.bow.getItem() instanceof ItemBowMF) {
            fireArrow(event);
        }
    }

    private void fireArrow(ArrowLooseEvent event) {
        float power = event.charge;
        EntityPlayer user = event.entityPlayer;

        ItemStack bow = event.bow;
        if (user == null || bow == null) {
            return;
        }
        // Always claim MineFantasy bows, including short draws and refused spawns, ahead of the quiver.
        event.setCanceled(true);
        if (user.worldObj.isRemote || power <= 0) return;
        float charge = power / 20F;
        charge = Math.min(1F, (charge * charge + charge * 2F) / 3F);
        if (charge < .1F || !ArrowShot.bow(user, bow, charge)) return;
        World world = user.worldObj;
        world.playSoundAtEntity(
                user,
                "minefantasy2:weapon.bowFire",
                .5F,
                1F / (world.rand.nextFloat() * .4F + 1.2F) + charge * .5F);
    }
}
