package com.hardcoded.nexus;

import com.hardcoded.Hardcoded;
import io.netty.buffer.Unpooled;
import java.util.List;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to client: changes to the open terminal's records. The first message after opening has {@code reset} set and
 * the client starts from nothing; later ones carry only records that were added or changed, and the indices of
 * records that are gone. Large updates come in several messages.
 */
public record NexusSyncPayload(int containerId, boolean reset, int capacity, List<NexusEntry> upserts, List<Integer> removals)
        implements CustomPacketPayload {
    public static final Type<NexusSyncPayload> TYPE = new Type<>(Hardcoded.id("nexus_sync"));
    public static final StreamCodec<RegistryFriendlyByteBuf, NexusSyncPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, NexusSyncPayload::containerId,
            ByteBufCodecs.BOOL, NexusSyncPayload::reset,
            ByteBufCodecs.VAR_INT, NexusSyncPayload::capacity,
            NexusEntry.STREAM_CODEC.apply(ByteBufCodecs.list()), NexusSyncPayload::upserts,
            ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list()), NexusSyncPayload::removals,
            NexusSyncPayload::new);

    /** Encodes and decodes a message as the network does. For the test suite, whose scripts can't make a buffer. */
    public static NexusSyncPayload throughCodec(NexusSyncPayload payload, RegistryAccess registryAccess) {
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), registryAccess);
        try {
            STREAM_CODEC.encode(buf, payload);
            return STREAM_CODEC.decode(buf);
        } finally {
            buf.release();
        }
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
