package com.hardcoded.mixin;

import java.util.Collections;
import java.util.List;
import java.util.Random;

import com.hardcoded.worldgen.StableBiomeOrder;
import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Makes Biolith's placement of No Man's Land's biomes the same for every new world with the same seed: each vanilla
 * biome's list of replacements is ordered by {@link StableBiomeOrder} instead of Biolith's shared random, whose results
 * depend on a hash map's order that changes from launch to launch. Worlds that already exist keep their stored order.
 *
 * <p>Biolith 3.0.14's {@code ReplacementRequestSet.complete}. Its target biome and each request's biome are read by
 * reflection: the classes are Biolith's own, and this code runs inside them. If an update changes them, this falls back
 * to Biolith's own shuffle with a warning in the log, and if it renames the method or the call, the redirect stops
 * applying ({@code require = 0}); either way the game still starts, and the server test {@code biolith_stable_order}
 * fails.
 */
@Pseudo
@Mixin(targets = "com.terraformersmc.biolith.impl.biome.DimensionBiomePlacement$ReplacementRequestSet", remap = false)
public abstract class BiolithReplacementOrderMixin {
    @Redirect(method = "complete", remap = false, require = 0,
              at = @At(value = "INVOKE", remap = false,
                       target = "Ljava/util/Collections;shuffle(Ljava/util/List;Ljava/util/Random;)V"))
    private void hardcoded$stableShuffle(List<Object> requests, Random shared) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        try {
            if (server == null) {
                throw new IllegalStateException("no server yet");
            }
            String target = ((ResourceKey<?>) getClass().getDeclaredField("target").get(this)).location().toString();
            StableBiomeOrder.shuffle(requests, request -> hardcoded$biomeName(request), server, target);
        } catch (ReflectiveOperationException | RuntimeException e) {
            LogUtils.getLogger().warn("Biolith's replacement order is left to its own shuffle (not the same for every "
                + "new world with one seed): {}", e.toString());
            Collections.shuffle(requests, shared);
        }
    }

    // A ReplacementRequest record's biome.
    private static String hardcoded$biomeName(Object request) {
        try {
            return ((ResourceKey<?>) request.getClass().getMethod("biome").invoke(request)).location().toString();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("no biome() on " + request.getClass().getName(), e);
        }
    }
}
