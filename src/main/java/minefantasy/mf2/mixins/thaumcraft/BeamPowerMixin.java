package minefantasy.mf2.mixins.thaumcraft;

import net.minecraft.client.Minecraft;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import minefantasy.mf2.item.armour.ItemCustomArmour;
import thaumcraft.client.fx.beams.FXBeamPower;

/** Both beam passes use only instanceof IRevealer, skipping the stack's showNodes check. */
@Mixin(value = FXBeamPower.class, remap = false)
public abstract class BeamPowerMixin {

    @Redirect(
            method = { "renderParticle", "func_70539_a", "renderFlare" },
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/item/ItemStack;getItem()Lnet/minecraft/item/Item;",
                    remap = true),
            require = 2,
            allow = 2)
    private Item mf2$revealingHelmet(ItemStack helmet) {
        Item item = helmet.getItem();
        if (item instanceof ItemCustomArmour
                && !((ItemCustomArmour) item).showNodes(helmet, Minecraft.getMinecraft().renderViewEntity)) {
            return null;
        }
        return item;
    }
}
