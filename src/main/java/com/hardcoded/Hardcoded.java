package com.hardcoded;

import com.hardcoded.nexus.NexusTerminal;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;

/** The Hardcoded modpack's own mod. */
@Mod(Hardcoded.MOD_ID)
public final class Hardcoded {
    public static final String MOD_ID = "hardcoded";

    public Hardcoded(IEventBus modBus) {
        NexusTerminal.register(modBus);
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }
}
