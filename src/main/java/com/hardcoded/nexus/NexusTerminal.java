package com.hardcoded.nexus;

import com.hardcoded.Hardcoded;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import ram.talia.hexal.common.blocks.entity.BlockEntityMediafiedStorage;

/**
 * The Mote Nexus terminal: right-clicking Hexal's Mote Nexus (without sneaking) opens a storage window on its records,
 * with a search bar and a crafting grid, like Refined Storage's crafting grid. Hexal gives the Nexus no screen of its
 * own. The window works on the Nexus's records directly, the way Hexal's mote spells do; see {@link NexusTerminalMenu}.
 */
public final class NexusTerminal {
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, Hardcoded.MOD_ID);
    public static final DeferredHolder<MenuType<?>, MenuType<NexusTerminalMenu>> MENU =
            MENUS.register("mote_nexus", () -> IMenuTypeExtension.create(NexusTerminalMenu::new));

    private NexusTerminal() {}

    public static void register(IEventBus modBus) {
        MENUS.register(modBus);
        modBus.addListener(NexusTerminal::registerPayloads);
        NeoForge.EVENT_BUS.addListener(NexusTerminal::onRightClickBlock);
    }

    private static void registerPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        // Both run on the game thread. context.player() is the receiving side's player, so neither needs client code.
        registrar.playToClient(NexusSyncPayload.TYPE, NexusSyncPayload.STREAM_CODEC, (payload, context) -> {
            if (context.player().containerMenu instanceof NexusTerminalMenu menu && menu.containerId == payload.containerId()) {
                menu.applySync(payload);
            }
        });
        registrar.playToServer(NexusClickPayload.TYPE, NexusClickPayload.STREAM_CODEC, (payload, context) -> {
            if (context.player().containerMenu instanceof NexusTerminalMenu menu && menu.containerId == payload.containerId()) {
                menu.handleClick(payload.action(), payload.record());
            }
        });
    }

    /** Opens the terminal, the way a chest opens: on both sides, so the held item isn't used and no block is placed. */
    private static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        Player player = event.getEntity();
        if (player.isSpectator() || player.isSecondaryUseActive()) return;
        Level level = event.getLevel();
        BlockPos pos = event.getPos();
        if (!(level.getBlockEntity(pos) instanceof BlockEntityMediafiedStorage nexus)) return;
        if (player instanceof ServerPlayer serverPlayer) open(serverPlayer, nexus);
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
    }

    public static void open(ServerPlayer player, BlockEntityMediafiedStorage nexus) {
        Component title = nexus.getBlockState().getBlock().getName();
        player.openMenu(new SimpleMenuProvider((id, inventory, p) -> new NexusTerminalMenu(id, inventory, nexus), title),
                buf -> buf.writeBlockPos(nexus.getBlockPos()));
    }
}
