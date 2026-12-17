package com.hardcoded.client;

import static com.hardcoded.nexus.NexusTerminalMenu.COLUMNS;
import static com.hardcoded.nexus.NexusTerminalMenu.ROWS;
import static com.hardcoded.nexus.NexusTerminalMenu.STORAGE_X;
import static com.hardcoded.nexus.NexusTerminalMenu.STORAGE_Y;

import com.hardcoded.nexus.NexusClickPayload;
import com.hardcoded.nexus.NexusEntry;
import com.hardcoded.nexus.NexusTerminalMenu;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.ImageButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.WidgetSprites;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * The Mote Nexus terminal's window: a single chest's 27 slots showing the Nexus's records, a search bar on the title
 * row, a scrollbar on a tab to the right, a crafting grid, and the inventory. Drawn from vanilla's own chest and
 * crafting table textures, so resource packs restyle it with the rest of the game.
 *
 * <p>Each record is one slot, its count in small print in the corner ("12k" when large) and "Cobblestone x320" in its
 * tooltip. The search matches item names; a word starting with @ matches the mod. Clicking a record with an empty
 * cursor takes a stack (right-click: half, shift-click: into the inventory); clicking anywhere in the storage area
 * with a carried stack puts it in as a new record (right-click: one item).
 */
public class NexusTerminalScreen extends AbstractContainerScreen<NexusTerminalMenu> {
    private static final ResourceLocation CHEST = ResourceLocation.withDefaultNamespace("textures/gui/container/generic_54.png");
    private static final ResourceLocation CRAFTING = ResourceLocation.withDefaultNamespace("textures/gui/container/crafting_table.png");
    private static final ResourceLocation SCROLLER = ResourceLocation.withDefaultNamespace("container/creative_inventory/scroller");
    private static final ResourceLocation SCROLLER_DISABLED = ResourceLocation.withDefaultNamespace("container/creative_inventory/scroller_disabled");
    private static final WidgetSprites CLEAR_SPRITES = new WidgetSprites(
            ResourceLocation.withDefaultNamespace("widget/cross_button"), ResourceLocation.withDefaultNamespace("widget/cross_button_highlighted"));

    // The window: the top of a chest (title and three rows), a band of the crafting table (grid and result), and the
    // bottom of a chest (inventory and hotbar).
    private static final int TOP_HEIGHT = 71;
    private static final int BAND_SRC_Y = 14;
    private static final int BAND_HEIGHT = 58;
    private static final int BOTTOM_Y = TOP_HEIGHT + BAND_HEIGHT;
    private static final int BOTTOM_SRC_Y = 126;
    private static final int BOTTOM_HEIGHT = 96;

    // The scrollbar tab, right of the storage rows.
    private static final int TAB_X = 172;
    private static final int TAB_Y = 13;
    private static final int TAB_WIDTH = 21;
    private static final int TAB_HEIGHT = 63;
    private static final int TRACK_X = 175;
    private static final int TRACK_Y = STORAGE_Y - 1;
    private static final int TRACK_HEIGHT = ROWS * 18;
    private static final int SCROLLER_WIDTH = 12;
    private static final int SCROLLER_HEIGHT = 15;

    // The record count, under the crafting result.
    private static final int COUNT_RIGHT = 168;
    private static final int COUNT_Y = 118;

    private static final int LABEL_COLOR = 0x404040;
    private static final int FULL_COLOR = 0xA02020;

    private enum Sort {
        NAME("name"), COUNT("count"), MOD("mod");

        final String key;

        Sort(String key) {
            this.key = key;
        }
    }

    // Kept while the game runs, so the window opens the way it was left.
    private static Sort sort = Sort.NAME;
    private static boolean descending = false;

    private EditBox search;
    private Button sortButton;
    private Button orderButton;
    private final List<View> view = new ArrayList<>();
    private final Map<String, String> modNames = new HashMap<>();
    private int viewRevision = -1;
    private int scrollRow;
    private boolean draggingScroller;
    private boolean swallowRelease;

    /** A record as listed: with its name and mod worked out once per update, for searching and sorting. */
    private record View(NexusEntry entry, String name, String mod) {}

    public NexusTerminalScreen(NexusTerminalMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 176;
        imageHeight = BOTTOM_Y + BOTTOM_HEIGHT;
        inventoryLabelY = BOTTOM_Y + 3;
    }

    @Override
    protected void init() {
        super.init();
        String text = search != null ? search.getValue() : "";
        search = new EditBox(font, leftPos + 81, topPos + 4, 88, 12, Component.translatable("hardcoded.nexus.search"));
        search.setMaxLength(64);
        search.setHint(Component.translatable("gui.recipebook.search_hint").withStyle(ChatFormatting.ITALIC, ChatFormatting.GRAY));
        search.setValue(text);
        search.setResponder(s -> {
            scrollRow = 0;
            viewRevision = -1;
        });
        addRenderableWidget(search);

        sortButton = addRenderableWidget(Button.builder(Component.empty(), b -> {
            sort = Sort.values()[(sort.ordinal() + 1) % Sort.values().length];
            updateSortButtons();
            viewRevision = -1;
        }).bounds(leftPos - 22, topPos + 4, 20, 20).build());
        orderButton = addRenderableWidget(Button.builder(Component.empty(), b -> {
            descending = !descending;
            updateSortButtons();
            viewRevision = -1;
        }).bounds(leftPos - 22, topPos + 26, 20, 20).build());
        updateSortButtons();

        ImageButton clear = addRenderableWidget(new ImageButton(leftPos + 13, topPos + 74, 14, 14, CLEAR_SPRITES,
                b -> send(NexusTerminalMenu.CLEAR_GRID, -1), Component.translatable("hardcoded.nexus.clear")));
        clear.setTooltip(Tooltip.create(Component.translatable("hardcoded.nexus.clear")));
    }

    private void updateSortButtons() {
        sortButton.setMessage(Component.translatable("hardcoded.nexus.sort." + sort.key + ".icon"));
        sortButton.setTooltip(Tooltip.create(Component.translatable("hardcoded.nexus.sort." + sort.key)));
        orderButton.setMessage(Component.literal(descending ? "▼" : "▲"));
        orderButton.setTooltip(Tooltip.create(Component.translatable(descending ? "hardcoded.nexus.sort.descending" : "hardcoded.nexus.sort.ascending")));
    }

    // ---- The list of records --------------------------------------------------------------------------------------

    private void refreshView() {
        if (viewRevision == menu.getRevision()) return;
        viewRevision = menu.getRevision();
        String[] words = search.getValue().toLowerCase(Locale.ROOT).trim().split("\\s+");
        view.clear();
        for (NexusEntry entry : menu.getEntries()) {
            ItemStack stack = entry.template();
            String name = stack.getHoverName().getString();
            String mod = BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace();
            if (matches(words, name.toLowerCase(Locale.ROOT), mod)) view.add(new View(entry, name, mod));
        }
        Comparator<View> byName = Comparator.comparing(View::name, String.CASE_INSENSITIVE_ORDER);
        Comparator<View> byCount = Comparator.comparingLong(v -> v.entry().count());
        Comparator<View> order = switch (sort) {
            case NAME -> byName.thenComparing(byCount.reversed());
            case COUNT -> byCount.thenComparing(byName.reversed());
            case MOD -> Comparator.comparing(View::mod).thenComparing(byName);
        };
        if (descending) order = order.reversed();
        view.sort(order.thenComparingInt(v -> v.entry().index()));
        scrollRow = Mth.clamp(scrollRow, 0, maxScroll());
    }

    private boolean matches(String[] words, String name, String mod) {
        for (String word : words) {
            if (word.isEmpty()) continue;
            if (word.startsWith("@")) {
                String wanted = word.substring(1);
                if (!mod.contains(wanted) && !modName(mod).contains(wanted)) return false;
            } else if (!name.contains(word)) {
                return false;
            }
        }
        return true;
    }

    private String modName(String namespace) {
        return modNames.computeIfAbsent(namespace, ns -> ModList.get().getModContainerById(ns)
                .map(c -> c.getModInfo().getDisplayName()).orElse(ns).toLowerCase(Locale.ROOT));
    }

    private int maxScroll() {
        int rows = (view.size() + COLUMNS - 1) / COLUMNS;
        return Math.max(0, rows - ROWS);
    }

    /** The storage cell (0 to 26) under the mouse, or -1. Cells include their slot frame, as vanilla slots do. */
    private int cellAt(double mouseX, double mouseY) {
        double x = mouseX - leftPos - (STORAGE_X - 1);
        double y = mouseY - topPos - (STORAGE_Y - 1);
        if (x < 0 || y < 0 || x >= COLUMNS * 18 || y >= ROWS * 18) return -1;
        return (int) (y / 18) * COLUMNS + (int) (x / 18);
    }

    @Nullable
    private NexusEntry entryAt(int cell) {
        if (cell < 0) return null;
        int i = scrollRow * COLUMNS + cell;
        return i < view.size() ? view.get(i).entry() : null;
    }

    private void send(int action, int record) {
        PacketDistributor.sendToServer(new NexusClickPayload(menu.containerId, action, record));
    }

    // ---- Drawing --------------------------------------------------------------------------------------------------

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        refreshView();
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int x = leftPos;
        int y = topPos;
        graphics.blit(CHEST, x, y, 0, 0, imageWidth, TOP_HEIGHT);
        graphics.blit(CRAFTING, x, y + TOP_HEIGHT, 0, BAND_SRC_Y, imageWidth, BAND_HEIGHT);
        graphics.blit(CHEST, x, y + BOTTOM_Y, 0, BOTTOM_SRC_Y, imageWidth, BOTTOM_HEIGHT);
        renderTab(graphics, x + TAB_X, y + TAB_Y);

        int max = maxScroll();
        int travel = TRACK_HEIGHT - 2 - SCROLLER_HEIGHT;
        int offset = max == 0 ? 0 : Math.round(travel * (float) scrollRow / max);
        graphics.blitSprite(max == 0 ? SCROLLER_DISABLED : SCROLLER, x + TRACK_X + 1, y + TRACK_Y + 1 + offset, SCROLLER_WIDTH, SCROLLER_HEIGHT);

        int hovered = cellAt(mouseX, mouseY);
        for (int cell = 0; cell < COLUMNS * ROWS; cell++) {
            int cx = x + STORAGE_X + (cell % COLUMNS) * 18;
            int cy = y + STORAGE_Y + (cell / COLUMNS) * 18;
            NexusEntry entry = entryAt(cell);
            if (entry != null) renderRecord(graphics, entry, cx, cy);
            if (cell == hovered) renderSlotHighlight(graphics, cx, cy, 0);
        }
    }

    /**
     * A tab sticking out of the window's right side, in vanilla's window colours, with a sunken track for the
     * creative inventory's scroller.
     */
    private void renderTab(GuiGraphics graphics, int x, int y) {
        int right = x + TAB_WIDTH;
        int bottom = y + TAB_HEIGHT;
        graphics.fill(x, y, right - 1, bottom - 1, 0xFFC6C6C6);
        // Outline: black, with the outer corners cut, open towards the window.
        graphics.fill(x, y - 1, right - 2, y, 0xFF000000);
        graphics.fill(right - 2, y, right - 1, y + 1, 0xFF000000);
        graphics.fill(right - 1, y + 1, right, bottom - 2, 0xFF000000);
        graphics.fill(right - 2, bottom - 2, right - 1, bottom - 1, 0xFF000000);
        graphics.fill(x, bottom - 1, right - 2, bottom, 0xFF000000);
        // Light top edge, dark right and bottom edges.
        graphics.fill(x, y, right - 3, y + 2, 0xFFFFFFFF);
        graphics.fill(right - 3, y + 1, right - 1, bottom - 2, 0xFF555555);
        graphics.fill(right - 3, y + 1, right - 2, y + 2, 0xFFC6C6C6);
        graphics.fill(x, bottom - 3, right - 2, bottom - 1, 0xFF555555);
        // The track, sunk like a slot.
        int tx = leftPos + TRACK_X;
        int ty = topPos + TRACK_Y;
        graphics.fill(tx, ty, tx + SCROLLER_WIDTH + 2, ty + TRACK_HEIGHT, 0xFF8B8B8B);
        graphics.fill(tx, ty, tx + SCROLLER_WIDTH + 1, ty + 1, 0xFF373737);
        graphics.fill(tx, ty, tx + 1, ty + TRACK_HEIGHT - 1, 0xFF373737);
        graphics.fill(tx + 1, ty + TRACK_HEIGHT - 1, tx + SCROLLER_WIDTH + 2, ty + TRACK_HEIGHT, 0xFFFFFFFF);
        graphics.fill(tx + SCROLLER_WIDTH + 1, ty + 1, tx + SCROLLER_WIDTH + 2, ty + TRACK_HEIGHT, 0xFFFFFFFF);
    }

    private void renderRecord(GuiGraphics graphics, NexusEntry entry, int x, int y) {
        ItemStack stack = entry.template();
        graphics.renderItem(stack, x, y);
        graphics.renderItemDecorations(font, stack, x, y, null);
        if (entry.count() == 1) return;
        // Half size, in the slot's lower right corner, as in Refined Storage: full-size counts of three digits run into
        // the next slot's. Crisp at even GUI scales.
        String text = compactCount(entry.count());
        graphics.pose().pushPose();
        graphics.pose().translate(x + 17, y + 17, 200);
        graphics.pose().scale(0.5F, 0.5F, 1);
        graphics.drawString(font, text, -font.width(text), -8, 0xFFFFFF, true);
        graphics.pose().popPose();
    }

    /**
     * Exact up to 9999, then 12k, 123k, 1.2M, 12M and so on: at most four characters. Rounded down, so it never shows
     * more than there is. Whole-number arithmetic: with doubles, 1,200,000 came out as 1.1M.
     */
    public static String compactCount(long count) {
        if (count < 10_000) return Long.toString(count);
        String[] units = {"k", "M", "B", "T", "P", "E"};
        long divisor = 1000;
        int unit = 0;
        while (count / divisor >= 1000 && unit < units.length - 1) {
            divisor *= 1000;
            unit++;
        }
        long whole = count / divisor;
        if (whole < 10) {
            long tenths = (count / (divisor / 10)) % 10;
            return whole + (tenths == 0 ? "" : "." + tenths) + units[unit];
        }
        return whole + units[unit];
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, title, titleLabelX, titleLabelY, LABEL_COLOR, false);
        graphics.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, LABEL_COLOR, false);
        String count = recordCountText();
        boolean full = menu.getCapacity() > 0 && menu.getRecordCount() >= menu.getCapacity();
        graphics.drawString(font, count, COUNT_RIGHT - font.width(count), COUNT_Y, full ? FULL_COLOR : LABEL_COLOR, false);
    }

    private String recordCountText() {
        return menu.getRecordCount() + "/" + menu.getCapacity();
    }

    /** A record's tooltip: the item's own, its first line reading "Cobblestone x320", as Hexal shows motes. */
    public List<Component> recordTooltip(NexusEntry entry) {
        List<Component> lines = new ArrayList<>(getTooltipFromContainerItem(entry.template()));
        if (!lines.isEmpty()) lines.set(0, lines.get(0).copy().append(" x" + entry.count()));
        return lines;
    }

    /** The records the search lets through, in the order shown. For the client test harness, as is the next one. */
    public List<NexusEntry> getShownRecords() {
        refreshView();
        return view.stream().map(View::entry).toList();
    }

    /** The first row shown, counted from 0. */
    public int getScrollRow() {
        return scrollRow;
    }

    @Override
    protected void renderTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderTooltip(graphics, mouseX, mouseY);
        if (!menu.getCarried().isEmpty()) return;
        NexusEntry entry = entryAt(cellAt(mouseX, mouseY));
        if (entry != null) {
            ItemStack stack = entry.template();
            graphics.renderTooltip(font, recordTooltip(entry), stack.getTooltipImage(), stack, mouseX, mouseY);
            return;
        }
        String count = recordCountText();
        int cx = leftPos + COUNT_RIGHT - font.width(count);
        int cy = topPos + COUNT_Y;
        if (mouseX >= cx && mouseX < leftPos + COUNT_RIGHT && mouseY >= cy - 1 && mouseY < cy + 9) {
            graphics.renderTooltip(font, Component.translatable("hardcoded.nexus.records", menu.getRecordCount(), menu.getCapacity()), mouseX, mouseY);
        }
    }

    // ---- Input ----------------------------------------------------------------------------------------------------

    private boolean overTrack(double mouseX, double mouseY) {
        double x = mouseX - leftPos - TRACK_X;
        double y = mouseY - topPos - TRACK_Y;
        return x >= 0 && x < SCROLLER_WIDTH + 2 && y >= 0 && y < TRACK_HEIGHT;
    }

    private boolean overTab(double mouseX, double mouseY) {
        double x = mouseX - leftPos - TAB_X;
        double y = mouseY - topPos - TAB_Y;
        return x >= 0 && x < TAB_WIDTH && y >= -1 && y < TAB_HEIGHT;
    }

    private void scrollTo(double mouseY) {
        int max = maxScroll();
        if (max == 0) return;
        double top = topPos + TRACK_Y + 1 + SCROLLER_HEIGHT / 2.0;
        double travel = TRACK_HEIGHT - 2 - SCROLLER_HEIGHT;
        scrollRow = Mth.clamp((int) Math.round((mouseY - top) / travel * max), 0, max);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        refreshView();
        if (search.isMouseOver(mouseX, mouseY)) {
            // Right-click empties the search bar, as in the creative inventory; left-click places the cursor.
            if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) search.setValue("");
            else search.mouseClicked(mouseX, mouseY, button);
            setFocused(search);
            search.setFocused(true);
            return true;
        }
        if (search.isFocused()) {
            search.setFocused(false);
            setFocused(null);
        }
        int cell = cellAt(mouseX, mouseY);
        if (cell >= 0 && (button == GLFW.GLFW_MOUSE_BUTTON_LEFT || button == GLFW.GLFW_MOUSE_BUTTON_RIGHT)) {
            boolean left = button == GLFW.GLFW_MOUSE_BUTTON_LEFT;
            if (!menu.getCarried().isEmpty()) {
                send(left ? NexusTerminalMenu.INSERT_ALL : NexusTerminalMenu.INSERT_ONE, -1);
            } else {
                NexusEntry entry = entryAt(cell);
                if (entry != null) {
                    int action = hasShiftDown() ? NexusTerminalMenu.TAKE_TO_INVENTORY : left ? NexusTerminalMenu.TAKE_STACK : NexusTerminalMenu.TAKE_HALF;
                    send(action, entry.index());
                }
            }
            swallowRelease = true;
            return true;
        }
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && overTrack(mouseX, mouseY)) {
            draggingScroller = true;
            scrollTo(mouseY);
            swallowRelease = true;
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        refreshView();
        if (draggingScroller) {
            scrollTo(mouseY);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        draggingScroller = false;
        if (swallowRelease) {
            // The press was the storage area's or the scrollbar's: no slot click for vanilla to finish.
            swallowRelease = false;
            setDragging(false);
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        refreshView();
        boolean overStorage = cellAt(mouseX, mouseY) >= 0 || overTab(mouseX, mouseY);
        if (overStorage && scrollY != 0) {
            scrollRow = Mth.clamp(scrollRow - (int) Math.signum(scrollY), 0, maxScroll());
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int left, int top, int button) {
        // The tab and the sort buttons stick out of the window; a click there doesn't throw the carried stack.
        if (overTab(mouseX, mouseY)) return false;
        if (mouseX >= left - 22 && mouseX < left && mouseY >= top + 4 && mouseY < top + 46) return false;
        return super.hasClickedOutside(mouseX, mouseY, left, top, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode != GLFW.GLFW_KEY_ESCAPE && search.isFocused()) {
            // Typing in the search bar: keys like E or 1-9 type, not close the window or swap slots.
            search.keyPressed(keyCode, scanCode, modifiers);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        if (search.isFocused()) return search.charTyped(codePoint, modifiers);
        return super.charTyped(codePoint, modifiers);
    }
}
