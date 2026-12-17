package com.hardcoded.nexus;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

/**
 * One record of a Mote Nexus as the terminal shows it: Hexal's record index, the item (a stack of one, with its
 * components) and how many the record holds, which can be far more than a stack.
 */
public record NexusEntry(int index, ItemStack template, long count) {
    public static final StreamCodec<RegistryFriendlyByteBuf, NexusEntry> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, NexusEntry::index,
            ItemStack.OPTIONAL_STREAM_CODEC, NexusEntry::template,
            ByteBufCodecs.VAR_LONG, NexusEntry::count,
            NexusEntry::new);
}
