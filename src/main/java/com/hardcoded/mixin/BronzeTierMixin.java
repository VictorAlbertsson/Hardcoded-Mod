package com.hardcoded.mixin;

import net.minecraft.world.item.crafting.Ingredient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * No Man's Delight's bronze tier, which only its cleaver uses, returns {@code null} as its repair material where it
 * means "none". The anvil asks every damageable item whether the second item repairs it, so a cleaver and anything at
 * all threw a NullPointerException there. This makes it the empty ingredient: nothing repairs a cleaver, as No Man's
 * Delight intends, and two cleavers still combine.
 *
 * <p>The tier is the anonymous class in {@code BronzeMaterial} (No Man's Delight 2.2.0). If an update moves it, the fix
 * stops applying ({@code require = 0}: the game still starts) and the server test {@code nmd_cleaver_anvil} fails while
 * the null is still there. A fixed No Man's Delight makes this do nothing.
 */
@Pseudo
@Mixin(targets = "com.magafin.common.item.BronzeMaterial$1", remap = false)
public abstract class BronzeTierMixin {
    @Inject(method = "getRepairIngredient", at = @At("RETURN"), cancellable = true, remap = false, require = 0)
    private void hardcoded$noRepairMaterialIsEmpty(CallbackInfoReturnable<Ingredient> cir) {
        if (cir.getReturnValue() == null) {
            cir.setReturnValue(Ingredient.EMPTY);
        }
    }
}
