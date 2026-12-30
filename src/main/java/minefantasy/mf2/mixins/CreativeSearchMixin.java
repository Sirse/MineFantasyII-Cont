package minefantasy.mf2.mixins;

import net.minecraft.client.gui.inventory.GuiContainerCreative;

import org.spongepowered.asm.mixin.Mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import minefantasy.mf2.client.ResearchHint;

/** Vanilla and Forge's searchable tabs both build their item lists here. */
@Mixin(GuiContainerCreative.class)
public abstract class CreativeSearchMixin {

    @WrapMethod(method = "updateCreativeSearch")
    private void mf2$searchWithoutResearchHint(Operation<Void> original) {
        ResearchHint.duringSearch(() -> original.call());
    }
}
