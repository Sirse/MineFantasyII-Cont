package minefantasy.mf2.block.tileentity;

import net.minecraft.item.ItemStack;

import minefantasy.mf2.api.cooking.CookRecipe;
import minefantasy.mf2.api.crafting.MFRecipeKeys;
import minefantasy.mf2.api.crafting.MFRecipes;
import minefantasy.mf2.api.recipe.CraftPlan;

/** One recipe lookup supplies the normal result, its heat limits and the alternative burnt result. */
final class CookingBatch {

    final CookRecipe.Found found;
    final CraftPlan plan;
    private final ItemStack input;

    static CookingBatch find(ItemStack input, boolean oven) {
        CookRecipe.Found found = CookRecipe.find(input, oven);
        return found == null ? null : new CookingBatch(input, found);
    }

    private CookingBatch(ItemStack input, CookRecipe.Found found) {
        this.input = input;
        this.found = found;
        plan = build(false);
    }

    CraftPlan burntPlan() {
        return build(true);
    }

    private CraftPlan build(boolean burnt) {
        CookRecipe cooking = found.recipe;
        return CraftPlan
                .builder(
                        burnt ? CookRecipe.burntId(found.id) : found.id,
                        MFRecipes.COOKING.published().getGeneration(),
                        0)
                .use(0, cooking.getInput(), input).output(burnt ? cooking.getBurnt() : cooking.getOutput())
                .require(MFRecipeKeys.TIME, (float) cooking.getTime())
                .require(MFRecipeKeys.MIN_TEMPERATURE, cooking.getMinTemperature())
                .require(MFRecipeKeys.MAX_TEMPERATURE, cooking.getMaxTemperature())
                .require(MFRecipeKeys.CAN_BURN, cooking.canBurn()).build();
    }

}
