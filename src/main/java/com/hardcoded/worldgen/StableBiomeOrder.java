package com.hardcoded.worldgen;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import java.util.function.Function;

import net.minecraft.server.MinecraftServer;

/**
 * The order Biolith gives the biomes that replace parts of one vanilla biome (No Man's Land's Boreal, Maple and
 * Autumnal Forests and the forest itself, say) when a world is new. That order decides which of them sits where.
 *
 * <p>Biolith 3.0.14 shuffles every vanilla biome's list with one shared random, going through the vanilla biomes in
 * the order of a hash map that changes from one launch to the next, so two new worlds with the same seed got different
 * orders. Here each list is sorted by name and shuffled with a random of its own, seeded from the world seed and the
 * vanilla biome's name: the same seed always gives the same world. Biolith stores the order in the world's
 * {@code data/} folder and reuses it, so worlds made before this keep theirs.
 *
 * <p>Used by {@code mixin.BiolithReplacementOrderMixin}, and by the server test {@code biolith_stable_order}.
 */
public final class StableBiomeOrder {
    private StableBiomeOrder() {
    }

    /** Puts {@code entries} in the order for the vanilla biome {@code target} in this server's world. */
    public static <T> void shuffle(List<T> entries, Function<T, String> name, MinecraftServer server, String target) {
        entries.sort(Comparator.comparing(name));
        Collections.shuffle(entries, new Random(seedFor(server.getWorldData().worldGenOptions().seed(), target)));
    }

    /** The order for these biome names (the test's expectation). */
    public static List<String> order(Collection<String> names, MinecraftServer server, String target) {
        List<String> list = new ArrayList<>(names);
        shuffle(list, s -> s, server, target);
        return list;
    }

    static long seedFor(long worldSeed, String target) {
        return worldSeed ^ 0x9E3779B97F4A7C15L * target.hashCode();
    }
}
