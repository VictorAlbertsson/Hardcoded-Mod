package com.hardcoded.client;

import com.hardcoded.Hardcoded;
import com.hardcoded.nexus.NexusTerminal;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

/** Client-only setup. Never loaded on a dedicated server. */
@EventBusSubscriber(modid = Hardcoded.MOD_ID, value = Dist.CLIENT)
public final class HardcodedClient {
    private HardcodedClient() {}

    @SubscribeEvent
    static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(NexusTerminal.MENU.get(), NexusTerminalScreen::new);
    }
}
