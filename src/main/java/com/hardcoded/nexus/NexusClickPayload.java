package com.hardcoded.nexus;

import com.hardcoded.Hardcoded;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client to server: a click on the terminal's storage area. {@code action} is one of NexusTerminalMenu's actions. */
public record NexusClickPayload(int containerId, int action, int record) implements CustomPacketPayload {
    public static final Type<NexusClickPayload> TYPE = new Type<>(Hardcoded.id("nexus_click"));
    public static final StreamCodec<RegistryFriendlyByteBuf, NexusClickPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, NexusClickPayload::containerId,
            ByteBufCodecs.VAR_INT, NexusClickPayload::action,
            ByteBufCodecs.VAR_INT, NexusClickPayload::record,
            NexusClickPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
