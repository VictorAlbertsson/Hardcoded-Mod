package com.hardcoded.nexus;

import it.unimi.dsi.fastutil.ints.Int2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntIterator;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;
import ram.talia.hexal.api.config.HexalConfig;
import ram.talia.hexal.api.mediafieditems.ItemRecord;
import ram.talia.hexal.common.blocks.entity.BlockEntityMediafiedStorage;

/**
 * The Mote Nexus terminal's menu: the Nexus's records, a crafting grid with its result, and the player's inventory.
 *
 * <p>The records aren't slots. The server sends them to the client as {@link NexusSyncPayload}s, and the client's
 * clicks on them come back as {@link NexusClickPayload}s. Everything that changes a record happens here, on the server,
 * the way Hexal's own mote spells do it: a record's count goes down as items are taken out and the record is removed
 * at zero. Items put in always start a new record, as Mediafy Item does. The terminal never merges records: several
 * records of one item are listed side by side, and merging them stays the job of Stacking Distillation. Hexal saves
 * the Nexus every tick it is loaded, so changes made here are saved like a spell's.
 *
 * <p>The slots are numbered as at a crafting table: the result, the 3x3 grid, the inventory, the hotbar. Taking a
 * result refills the grid from the Nexus, smallest matching record first, so shift-clicking it crafts until the
 * Nexus runs out of an ingredient or the inventory is full. What is left in the grid when the window closes goes back
 * to the player, as at a crafting table; the screen's clear button puts it into the Nexus instead.
 */
public class NexusTerminalMenu extends AbstractContainerMenu {
    // What a NexusClickPayload asks for. Taking needs an empty cursor; putting in needs a carried stack.
    public static final int TAKE_STACK = 0;
    public static final int TAKE_HALF = 1;
    public static final int TAKE_TO_INVENTORY = 2;
    public static final int INSERT_ALL = 3;
    public static final int INSERT_ONE = 4;
    public static final int CLEAR_GRID = 5;

    public static final int RESULT_SLOT = 0;
    public static final int GRID_START = 1;
    public static final int INVENTORY_START = 10;
    public static final int HOTBAR_START = 37;
    public static final int SLOT_COUNT = 46;

    // Where things are in the window (NexusTerminalScreen draws around these).
    public static final int COLUMNS = 9;
    public static final int ROWS = 3;
    public static final int STORAGE_X = 8;
    public static final int STORAGE_Y = 18;
    public static final int GRID_X = 30;
    public static final int GRID_Y = 74;
    public static final int RESULT_X = 124;
    public static final int RESULT_Y = 92;
    public static final int INVENTORY_X = 8;
    public static final int INVENTORY_Y = 143;
    public static final int HOTBAR_Y = 201;

    /** Records per sync message, so a Nexus full of heavy items (written books, filled backpacks) can't overflow one. */
    private static final int SYNC_BATCH = 32;

    private final Player player;
    private final BlockPos pos;
    /** The Nexus, on the server; null on the client, which only knows what the server sent. */
    @Nullable
    private final BlockEntityMediafiedStorage nexus;
    private final CraftingContainer craftSlots = new TransientCraftingContainer(this, 3, 3);
    private final ResultContainer resultSlots = new ResultContainer();

    // Server: the records as last sent to the client.
    private final Int2ObjectMap<Sent> sent = new Int2ObjectOpenHashMap<>();
    private boolean sentAll;
    private int sentCapacity;

    // Client: the records as the server last sent them, and a counter the screen watches to know when to redraw.
    private final Int2ObjectMap<NexusEntry> entries = new Int2ObjectLinkedOpenHashMap<>();
    private int capacity;
    private int revision;

    private record Sent(ItemRecord record, long count) {}

    /** Client side, from the open-screen message. */
    public NexusTerminalMenu(int containerId, Inventory inventory, RegistryFriendlyByteBuf extra) {
        this(containerId, inventory, extra.readBlockPos(), null);
    }

    /** Server side. */
    public NexusTerminalMenu(int containerId, Inventory inventory, BlockEntityMediafiedStorage nexus) {
        this(containerId, inventory, nexus.getBlockPos(), nexus);
    }

    /**
     * A menu as the client builds it: no Nexus, only what sync messages bring. For the test suite, which checks on
     * the server what a client would end up with.
     */
    public static NexusTerminalMenu clientSide(int containerId, Inventory inventory, BlockPos pos) {
        return new NexusTerminalMenu(containerId, inventory, pos, null);
    }

    private NexusTerminalMenu(int containerId, Inventory inventory, BlockPos pos, @Nullable BlockEntityMediafiedStorage nexus) {
        super(NexusTerminal.MENU.get(), containerId);
        this.player = inventory.player;
        this.pos = pos;
        this.nexus = nexus;

        addSlot(new TerminalResultSlot(player, craftSlots, resultSlots, 0, RESULT_X, RESULT_Y));
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 3; col++) {
                addSlot(new Slot(craftSlots, col + row * 3, GRID_X + col * 18, GRID_Y + row * 18));
            }
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inventory, col + row * 9 + 9, INVENTORY_X + col * 18, INVENTORY_Y + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(inventory, col, INVENTORY_X + col * 18, HOTBAR_Y));
        }
    }

    public BlockPos getPos() {
        return pos;
    }

    @Override
    public boolean stillValid(Player player) {
        if (nexus == null) return true;
        return !nexus.isRemoved() && player.level().getBlockEntity(pos) == nexus && player.canInteractWithBlock(pos, 4.0);
    }

    // ---- Crafting -------------------------------------------------------------------------------------------------

    @Override
    public void slotsChanged(Container container) {
        if (container == craftSlots) updateResult();
    }

    /** As at a crafting table (CraftingMenu.slotChangedCraftingGrid): the server works out the result and sends it. */
    private void updateResult() {
        Level level = player.level();
        if (level.isClientSide || !(player instanceof ServerPlayer serverPlayer)) return;
        CraftingInput input = craftSlots.asCraftInput();
        ItemStack result = ItemStack.EMPTY;
        Optional<RecipeHolder<CraftingRecipe>> recipe = level.getServer().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level);
        if (recipe.isPresent() && resultSlots.setRecipeUsed(level, serverPlayer, recipe.get())) {
            ItemStack assembled = recipe.get().value().assemble(input, level.registryAccess());
            if (assembled.isItemEnabled(level.enabledFeatures())) result = assembled;
        }
        resultSlots.setItem(0, result);
        setRemoteSlot(RESULT_SLOT, result);
        serverPlayer.connection.send(new ClientboundContainerSetSlotPacket(containerId, incrementStateId(), RESULT_SLOT, result));
    }

    /** A crafting result slot that refills the grid from the Nexus after each craft. */
    private final class TerminalResultSlot extends ResultSlot {
        TerminalResultSlot(Player player, CraftingContainer craftSlots, Container resultSlots, int index, int x, int y) {
            super(player, craftSlots, resultSlots, index, x, y);
        }

        @Override
        public void onTake(Player taker, ItemStack stack) {
            ItemStack[] before = new ItemStack[craftSlots.getContainerSize()];
            for (int i = 0; i < before.length; i++) before[i] = craftSlots.getItem(i).copy();
            super.onTake(taker, stack);
            refillGrid(before);
        }
    }

    /**
     * Tops each grid slot back up to what it held before the craft, from the Nexus. A slot whose item the recipe
     * replaced (a bucket left by a milk bucket) is left alone.
     */
    private void refillGrid(ItemStack[] before) {
        if (nexus == null) return;
        for (int i = 0; i < before.length; i++) {
            ItemStack was = before[i];
            if (was.isEmpty()) continue;
            ItemStack now = craftSlots.getItem(i);
            int have;
            if (now.isEmpty()) have = 0;
            else if (ItemStack.isSameItemSameComponents(now, was)) have = now.getCount();
            else continue;
            int wanted = was.getCount() - have;
            if (wanted <= 0) continue;
            long got = takeMatching(was, wanted);
            if (got > 0) craftSlots.setItem(i, was.copyWithCount(have + (int) got));
        }
    }

    // ---- The Nexus's records ----------------------------------------------------------------------------------------

    /** Takes up to {@code wanted} items like {@code type} out of the Nexus, smallest record first; returns how many. */
    private long takeMatching(ItemStack type, long wanted) {
        if (nexus == null) return 0;
        List<Map.Entry<Integer, ItemRecord>> matches = new ArrayList<>();
        for (Map.Entry<Integer, ItemRecord> entry : nexus.getStoredItems().entrySet()) {
            if (entry.getValue().typeMatches(type)) matches.add(entry);
        }
        matches.sort(Comparator.<Map.Entry<Integer, ItemRecord>>comparingLong(e -> e.getValue().getCount()).thenComparing(Map.Entry::getKey));
        long got = 0;
        for (Map.Entry<Integer, ItemRecord> entry : matches) {
            if (got >= wanted) break;
            long n = Math.min(wanted - got, entry.getValue().getCount());
            if (n <= 0) continue;
            take(entry.getKey(), entry.getValue(), n);
            got += n;
        }
        return got;
    }

    /** Takes {@code n} items out of a record, removing it at zero (as Hexal's MediafiedItemManager.removeItems does). */
    private void take(int index, ItemRecord record, long n) {
        if (nexus == null) return;
        record.setCount(record.getCount() - n);
        if (record.getCount() <= 0) nexus.removeStoredItem(index);
        nexus.setChanged();
    }

    /** Puts a stack into the Nexus as a new record, as Mediafy Item does. False if the Nexus is full. */
    private boolean insert(ItemStack stack) {
        if (nexus == null || stack.isEmpty() || nexus.isFull()) return false;
        nexus.assignItem(new ItemRecord(stack.copy()));
        nexus.setChanged();
        return true;
    }

    /** A click on the storage area, from the client. Runs on the server thread. */
    public void handleClick(int action, int recordIndex) {
        if (nexus == null || !stillValid(player)) return;
        switch (action) {
            case TAKE_STACK, TAKE_HALF -> {
                if (!getCarried().isEmpty()) return;
                ItemRecord record = nexus.getStoredItems().get(recordIndex);
                if (record == null) return;
                int n = (int) Math.min(record.getCount(), record.getMaxStackSize());
                if (action == TAKE_HALF) n = (n + 1) / 2;
                if (n <= 0) return;
                ItemStack out = record.toStack(n);
                take(recordIndex, record, n);
                setCarried(out);
            }
            case TAKE_TO_INVENTORY -> {
                ItemRecord record = nexus.getStoredItems().get(recordIndex);
                if (record == null) return;
                int n = (int) Math.min(record.getCount(), record.getMaxStackSize());
                if (n <= 0) return;
                ItemStack out = record.toStack(n);
                moveItemStackTo(out, INVENTORY_START, SLOT_COUNT, true);
                int moved = n - out.getCount();
                if (moved > 0) take(recordIndex, record, moved);
            }
            case INSERT_ALL, INSERT_ONE -> {
                ItemStack carried = getCarried();
                if (carried.isEmpty()) return;
                int n = action == INSERT_ONE ? 1 : carried.getCount();
                if (insert(carried.copyWithCount(n))) {
                    carried.shrink(n);
                    setCarried(carried.isEmpty() ? ItemStack.EMPTY : carried);
                }
            }
            case CLEAR_GRID -> clearGrid();
            default -> {
                return;
            }
        }
        broadcastChanges();
    }

    /** Puts the grid into the Nexus, one new record per kind of item; what doesn't fit goes to the player. */
    private void clearGrid() {
        List<ItemStack> kinds = new ArrayList<>();
        for (int i = 0; i < craftSlots.getContainerSize(); i++) {
            ItemStack stack = craftSlots.removeItemNoUpdate(i);
            if (stack.isEmpty()) continue;
            ItemStack same = null;
            for (ItemStack kind : kinds) {
                if (ItemStack.isSameItemSameComponents(kind, stack)) {
                    same = kind;
                    break;
                }
            }
            if (same != null) same.grow(stack.getCount());
            else kinds.add(stack.copy());
        }
        for (ItemStack kind : kinds) {
            if (!insert(kind)) player.getInventory().placeItemBackInInventory(kind);
        }
        slotsChanged(craftSlots);
    }

    // ---- Slots ------------------------------------------------------------------------------------------------------

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        if (index == RESULT_SLOT) {
            if (!player.level().isClientSide) stack.getItem().onCraftedBy(stack, player.level(), player);
            if (!moveItemStackTo(stack, INVENTORY_START, SLOT_COUNT, true)) return ItemStack.EMPTY;
            slot.onQuickCraft(stack, original);
        } else if (index >= INVENTORY_START) {
            // Into the Nexus, as a new record. Only the server can; the client waits for the result.
            if (!insert(stack)) return ItemStack.EMPTY;
            slot.setByPlayer(ItemStack.EMPTY);
            return ItemStack.EMPTY;
        } else if (!moveItemStackTo(stack, INVENTORY_START, SLOT_COUNT, false)) {
            return ItemStack.EMPTY;
        }

        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        if (stack.getCount() == original.getCount()) return ItemStack.EMPTY;
        slot.onTake(player, stack);
        if (index == RESULT_SLOT) player.drop(stack, false);
        return original;
    }

    @Override
    public boolean canTakeItemForPickAll(ItemStack stack, Slot slot) {
        return slot.container != resultSlots && super.canTakeItemForPickAll(stack, slot);
    }

    @Override
    public boolean canDragTo(Slot slot) {
        return slot.container != resultSlots;
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        if (!player.level().isClientSide) clearContainer(player, craftSlots);
    }

    // ---- Syncing the records ----------------------------------------------------------------------------------------

    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        if (player instanceof ServerPlayer serverPlayer) {
            for (NexusSyncPayload payload : collectSync()) PacketDistributor.sendToPlayer(serverPlayer, payload);
        }
    }

    /**
     * Server: the messages that bring the client up to date: every record that is new or changed since the last call,
     * and the ones that are gone; everything on the first call. Empty if nothing changed. Public for the test suite,
     * which feeds them to a client-side menu.
     */
    public List<NexusSyncPayload> collectSync() {
        if (nexus == null) return List.of();
        Map<Integer, ItemRecord> records = nexus.getStoredItems();
        boolean reset = !sentAll;
        if (reset) sent.clear();
        List<NexusEntry> upserts = new ArrayList<>();
        for (Map.Entry<Integer, ItemRecord> entry : records.entrySet()) {
            ItemRecord record = entry.getValue();
            Sent last = sent.get((int) entry.getKey());
            if (last == null || last.record() != record || last.count() != record.getCount()) {
                upserts.add(new NexusEntry(entry.getKey(), record.getTemplate().copyWithCount(1), record.getCount()));
                sent.put((int) entry.getKey(), new Sent(record, record.getCount()));
            }
        }
        List<Integer> removals = new ArrayList<>();
        for (IntIterator it = sent.keySet().iterator(); it.hasNext(); ) {
            int index = it.nextInt();
            if (!records.containsKey(index)) {
                removals.add(index);
                it.remove();
            }
        }
        int cap = HexalConfig.getServer().getMaxRecordsInMediafiedStorage();
        if (!reset && upserts.isEmpty() && removals.isEmpty() && cap == sentCapacity) return List.of();
        sentAll = true;
        sentCapacity = cap;
        List<NexusSyncPayload> payloads = new ArrayList<>();
        int first = Math.min(SYNC_BATCH, upserts.size());
        payloads.add(new NexusSyncPayload(containerId, reset, cap, List.copyOf(upserts.subList(0, first)), removals));
        for (int from = first; from < upserts.size(); from += SYNC_BATCH) {
            List<NexusEntry> batch = List.copyOf(upserts.subList(from, Math.min(from + SYNC_BATCH, upserts.size())));
            payloads.add(new NexusSyncPayload(containerId, false, cap, batch, List.of()));
        }
        return payloads;
    }

    /** Client: applies a sync message from the server. */
    public void applySync(NexusSyncPayload payload) {
        if (payload.reset()) entries.clear();
        for (NexusEntry entry : payload.upserts()) {
            if (!entry.template().isEmpty()) entries.put(entry.index(), entry);
        }
        for (int index : payload.removals()) entries.remove(index);
        capacity = payload.capacity();
        revision++;
    }

    /** Client: the records, in no particular order. */
    public Collection<NexusEntry> getEntries() {
        return entries.values();
    }

    public int getRecordCount() {
        return entries.size();
    }

    public int getCapacity() {
        return capacity;
    }

    /** Client: goes up by one with every sync message. */
    public int getRevision() {
        return revision;
    }
}
