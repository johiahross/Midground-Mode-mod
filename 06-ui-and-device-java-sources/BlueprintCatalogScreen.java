package com.midground.midgroundmode.client;

import com.midground.midgroundmode.menu.BlueprintCatalogMenu;
import com.midground.midgroundmode.network.DispenseBlueprintPayload;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Creative-style Survival Blueprint Catalog screen with live search, discovery counter,
 * scrollable 9x5 grid, and a built-in trash slot.
 */
public class BlueprintCatalogScreen extends AbstractContainerScreen<BlueprintCatalogMenu> {
    private static final int GRID_COLS = 9;
    private static final int GRID_ROWS = 5;
    private static final int GRID_X = 8;
    private static final int GRID_Y = 38;
    private static final int SLOT_SIZE = 18;
    private static final int SCROLLBAR_X = 173;
    private static final int SCROLLBAR_Y = 38;
    private static final int SCROLLBAR_W = 6;
    private static final int SCROLLBAR_H = 90;
    private static final int SIDE_X = 184;
    private static final int SIDE_CENTER = 202;
    private static final int SLOT_FACE = 0xFF17232C;
    private static final int SLOT_EDGE = 0xFF344852;
    private static final int TRASH_FACE = 0xFF352427;
    private static final int TRASH_EDGE = 0xFFC77D70;

    private EditBox searchBox;
    private final List<CatalogEntry> filteredEntries = new ArrayList<>();
    private int scrollRow = 0;
    private boolean draggingScrollbar;

    public BlueprintCatalogScreen(BlueprintCatalogMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title, 228, 224);
        this.inventoryLabelX = 8;
        this.inventoryLabelY = 130;
    }

    @Override
    protected void init() {
        super.init();
        int searchX = this.leftPos + 8;
        int searchY = this.topPos + 21;
        Component searchLabel = Component.translatable("screen.midgroundmode.search_hint");
        this.searchBox = new EditBox(this.font, searchX, searchY, this.imageWidth - 16, 14, searchLabel);
        this.searchBox.setMaxLength(64);
        this.searchBox.setSuggestion(searchLabel.getString());
        this.searchBox.setTextColor(WayfinderDisplay.INK);
        this.searchBox.setResponder(text -> {
            this.scrollRow = 0;
            this.searchBox.setSuggestion(text.isEmpty() ? searchLabel.getString() : null);
            rebuildFilteredList();
        });
        this.addRenderableWidget(this.searchBox);
        var close = new MidgroundPanelButton(Component.translatable("screen.midgroundmode.close"), button -> onClose());
        close.setRectangle(37, 16, this.leftPos + SIDE_X, this.topPos + 197);
        this.addRenderableWidget(close);
        this.setInitialFocus(this.searchBox);
        rebuildFilteredList();
    }

    private void rebuildFilteredList() {
        filteredEntries.clear();
        String query = searchBox != null ? searchBox.getValue().trim().toLowerCase(Locale.ROOT) : "";

        for (Identifier id : ClientBlueprintCache.getUnlockedList()) {
            Item item = BuiltInRegistries.ITEM.getValue(id);
            if (item == Items.AIR) {
                continue;
            }
            ItemStack stack = new ItemStack(item);
            String displayName = stack.getHoverName().getString();
            String modName = resolveModName(id.getNamespace());
            if (query.isEmpty()
                    || displayName.toLowerCase(Locale.ROOT).contains(query)
                    || modName.toLowerCase(Locale.ROOT).contains(query)
                    || id.getNamespace().toLowerCase(Locale.ROOT).contains(query)) {
                filteredEntries.add(new CatalogEntry(id, stack, displayName));
            }
        }
        filteredEntries.sort(Comparator.comparing(CatalogEntry::displayName, String.CASE_INSENSITIVE_ORDER));
        clampScroll();
    }

    private String resolveModName(String namespace) {
        if ("minecraft".equals(namespace)) {
            return "Minecraft";
        }
        return ModList.get().getModContainerById(namespace)
                .map(ModContainer::getModInfo)
                .map(info -> info.getDisplayName())
                .orElse(namespace);
    }

    private int maxScrollRows() {
        int totalRows = (int) Math.ceil(filteredEntries.size() / (double) GRID_COLS);
        return Math.max(0, totalRows - GRID_ROWS);
    }

    private void clampScroll() {
        scrollRow = Math.max(0, Math.min(scrollRow, maxScrollRows()));
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        this.extractTransparentBackground(graphics);

        int x = this.leftPos;
        int y = this.topPos;
        int w = this.imageWidth;
        int h = this.imageHeight;

        WayfinderDisplay.frame(graphics, x, y, w, h, 0xFF131D25, WayfinderDisplay.CYAN);
        WayfinderDisplay.hatches(graphics, x + 9, y + 7, WayfinderDisplay.CYAN);
        WayfinderDisplay.hatches(graphics, x + w - 24, y + 7, WayfinderDisplay.AMBER);
        graphics.fill(x + 7, y + 18, x + w - 7, y + 19, SLOT_EDGE);
        graphics.fill(x + 6, y + 36, x + w - 6, y + 129, 0xFF0D171F);
        graphics.fill(x + 6, y + 139, x + w - 6, y + 216, 0xFF0D171F);
        WayfinderDisplay.frame(graphics, x + SIDE_X, y + GRID_Y, 37, SCROLLBAR_H,
                0xFF10242C, WayfinderDisplay.EDGE);
        graphics.fill(x + SIDE_X + 5, y + 76, x + SIDE_X + 32, y + 77, SLOT_EDGE);
        graphics.fill(x + 7, y + 194, x + 170, y + 195, SLOT_EDGE);

        // Blueprint Grid Slots (9x5)
        for (int row = 0; row < GRID_ROWS; row++) {
            for (int col = 0; col < GRID_COLS; col++) {
                int sx = x + GRID_X + col * SLOT_SIZE;
                int sy = y + GRID_Y + row * SLOT_SIZE;
                int idx = (scrollRow + row) * GRID_COLS + col;
                boolean hovered = idx < filteredEntries.size() && mouseX >= sx && mouseX < sx + SLOT_SIZE
                        && mouseY >= sy && mouseY < sy + SLOT_SIZE;
                drawSlotBox(graphics, sx, sy, hovered ? 0xFF18444C : SLOT_FACE,
                        hovered ? WayfinderDisplay.CYAN : SLOT_EDGE);
                if (idx < filteredEntries.size()) {
                    graphics.item(filteredEntries.get(idx).stack(), sx + 1, sy + 1);
                }
            }
        }

        // Scrollbar track & thumb
        int sbX = x + SCROLLBAR_X;
        int sbY = y + SCROLLBAR_Y;
        graphics.fill(sbX, sbY, sbX + SCROLLBAR_W, sbY + SCROLLBAR_H, 0xFF243640);
        int maxRows = maxScrollRows();
        int thumbH = scrollbarThumbHeight(maxRows);
        int thumbTravel = (SCROLLBAR_H - 2) - thumbH;
        int thumbY = sbY + 1 + (maxRows == 0 ? 0 : (int) Math.round(thumbTravel * (scrollRow / (double) maxRows)));
        graphics.fill(sbX + 1, thumbY, sbX + SCROLLBAR_W - 1, thumbY + thumbH,
                maxRows == 0 ? SLOT_EDGE : WayfinderDisplay.CYAN);

        // Player inventory + hotbar slot boxes
        for (int i = 0; i < 36; i++) {
            Slot s = this.menu.slots.get(i);
            drawSlotBox(graphics, x + s.x - 1, y + s.y - 1, SLOT_FACE, SLOT_EDGE);
        }

        Slot trash = this.menu.slots.get(36);
        int trashX = x + trash.x;
        int trashY = y + trash.y;
        drawSlotBox(graphics, trashX - 1, trashY - 1, TRASH_FACE, TRASH_EDGE);
        graphics.fill(trashX + 6, trashY + 3, trashX + 10, trashY + 4, TRASH_EDGE);
        graphics.fill(trashX + 3, trashY + 4, trashX + 13, trashY + 5, TRASH_EDGE);
        graphics.outline(trashX + 4, trashY + 6, 8, 7, TRASH_EDGE);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        graphics.centeredText(this.font, this.title, this.imageWidth / 2, 6, WayfinderDisplay.CYAN);
        graphics.centeredText(this.font, Component.translatable("screen.midgroundmode.catalog_found"),
                SIDE_CENTER, 47, WayfinderDisplay.MUTED);
        graphics.centeredText(this.font, Integer.toString(ClientBlueprintCache.getUnlockedCount()),
                SIDE_CENTER, 62, WayfinderDisplay.CYAN);
        String total = Component.translatable("screen.midgroundmode.catalog_total",
                ClientBlueprintCache.getTotalEligibleCount()).getString();
        graphics.pose().pushMatrix();
        graphics.pose().translate(SIDE_CENTER, 82);
        graphics.pose().scale(Math.min(1.0F, 31.0F / Math.max(1, this.font.width(total))));
        graphics.centeredText(this.font, total, 0, 0, WayfinderDisplay.MUTED);
        graphics.pose().popMatrix();

        graphics.text(this.font, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY, WayfinderDisplay.INK, false);
        graphics.centeredText(this.font, Component.translatable("screen.midgroundmode.trash"),
                SIDE_CENTER, BlueprintCatalogMenu.TRASH_SLOT_Y - 12, TRASH_EDGE);
    }

    @Override
    protected void extractTooltip(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        super.extractTooltip(graphics, mouseX, mouseY);
        CatalogEntry hovered = getHoveredCatalogEntry(mouseX, mouseY);
        if (hovered != null && this.menu.getCarried().isEmpty()) {
            graphics.setTooltipForNextFrame(this.font, hovered.stack(), mouseX, mouseY);
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == 0 && maxScrollRows() > 0
                && event.x() >= this.leftPos + SCROLLBAR_X && event.x() < this.leftPos + SCROLLBAR_X + SCROLLBAR_W
                && event.y() >= this.topPos + SCROLLBAR_Y && event.y() < this.topPos + SCROLLBAR_Y + SCROLLBAR_H) {
            draggingScrollbar = true;
            scrollTo(event.y());
            return true;
        }
        if (this.searchBox != null && this.searchBox.mouseClicked(event, doubleClick)) {
            this.searchBox.setFocused(true);
            return true;
        }
        if (event.button() == 0 || event.button() == 1) {
            CatalogEntry hovered = getHoveredCatalogEntry(event.x(), event.y());
            if (hovered != null) {
                boolean shift = (event.modifiers() & GLFW.GLFW_MOD_SHIFT) != 0;
                int count = (event.button() == 1 || shift) ? 1 : hovered.stack().getMaxStackSize();
                ClientPacketDistributor.sendToServer(new DispenseBlueprintPayload(hovered.id(), count, shift));
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (draggingScrollbar && event.button() == 0) {
            scrollTo(event.y());
            return true;
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (draggingScrollbar && event.button() == 0) {
            draggingScrollbar = false;
            return true;
        }
        return super.mouseReleased(event);
    }

    private static int scrollbarThumbHeight(int maxRows) {
        return Math.max(14, (SCROLLBAR_H - 2) * GRID_ROWS / (GRID_ROWS + maxRows));
    }

    private void scrollTo(double mouseY) {
        int maxRows = maxScrollRows();
        int thumbHeight = scrollbarThumbHeight(maxRows);
        double trackY = this.topPos + SCROLLBAR_Y + 1 + thumbHeight / 2.0;
        double travel = (SCROLLBAR_H - 2) - thumbHeight;
        if (travel > 0) {
            scrollRow = (int) Math.round(maxRows * Math.clamp((mouseY - trackY) / travel, 0.0, 1.0));
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int maxRows = maxScrollRows();
        if (maxRows > 0) {
            int delta = scrollY > 0 ? -1 : 1;
            this.scrollRow += delta;
            clampScroll();
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (this.searchBox != null && this.searchBox.isFocused()) {
            if (event.key() == GLFW.GLFW_KEY_ESCAPE) {
                this.onClose();
                return true;
            }
            if (this.searchBox.keyPressed(event)) {
                return true;
            }
        }
        var key = InputConstants.getKey(event);
        if (MidgroundModeClient.OPEN_CATALOG_KEY.isActiveAndMatches(key)) {
            this.onClose();
            return true;
        }
        return super.keyPressed(event);
    }

    private CatalogEntry getHoveredCatalogEntry(double mouseX, double mouseY) {
        int relX = (int) mouseX - (this.leftPos + GRID_X);
        int relY = (int) mouseY - (this.topPos + GRID_Y);
        if (relX < 0 || relY < 0 || relX >= GRID_COLS * SLOT_SIZE || relY >= GRID_ROWS * SLOT_SIZE) {
            return null;
        }
        int col = relX / SLOT_SIZE;
        int row = relY / SLOT_SIZE;
        int idx = (scrollRow + row) * GRID_COLS + col;
        if (idx >= 0 && idx < filteredEntries.size()) {
            return filteredEntries.get(idx);
        }
        return null;
    }

    private static void drawSlotBox(GuiGraphicsExtractor graphics, int x, int y, int fill, int edge) {
        graphics.fill(x, y, x + SLOT_SIZE - 1, y + SLOT_SIZE - 1, fill);
        graphics.outline(x, y, SLOT_SIZE - 1, SLOT_SIZE - 1, edge);
    }

    private record CatalogEntry(Identifier id, ItemStack stack, String displayName) {
    }
}
