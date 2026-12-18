package com.hardcoded.mixin.client;

import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Mod Recipe Book shows a JEI recipe that isn't a data recipe (an anvil recipe, say) only after unlocking the data
 * recipe that has the same ID, if there is one. Mods choose those IDs freely, so they can clash: Apothic Enchanting's
 * anvil recipe for the Scrap Tome is called {@code apothic_enchanting:scrap_tome}, like the tome's crafting recipe,
 * and stayed hidden in the book until the player had held the tome's crafting ingredients.
 *
 * <p>Anvil recipes are never data recipes, so they get no ID here: like JEI's enchanted-book recipes, which have
 * none, they show once the player has held an anvil. Other categories are left alone, since their JEI recipes can
 * be data recipes in another form (Cataclysm's fusions), which the ID ties to their unlock.
 *
 * <p>Mod Recipe Book 2.4.0's private {@code recipeId}. If an update renames or changes it, the fix stops applying
 * ({@code require = 0}: a small display fix must never stop the game from starting) and the client harness's
 * {@code anvil_uses_shown} check fails while the clash is still there.
 */
@Pseudo
@Mixin(targets = "com.minemod.modrecipebook.client.jei.JeiRecipeLookup", remap = false)
public abstract class JeiRecipeLookupMixin {
    @Inject(method = "recipeId", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private static void hardcoded$noIdForAnvilRecipes(IRecipeCategory<?> category, Object recipe,
                                                      CallbackInfoReturnable<ResourceLocation> cir) {
        if (!(recipe instanceof RecipeHolder<?>) && RecipeTypes.ANVIL.getUid().equals(category.getRecipeType().getUid())) {
            cir.setReturnValue(null);
        }
    }
}
