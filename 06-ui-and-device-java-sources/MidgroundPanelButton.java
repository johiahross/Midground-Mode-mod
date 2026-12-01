package com.midground.midgroundmode.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.time.Duration;

/** A native, narratable button with the same hit area as its metal face. */
final class MidgroundPanelButton extends Button {
    ItemStack icon = ItemStack.EMPTY;
    boolean selected;
    int accent = WayfinderDisplay.INK;
    private String rowTitle;
    private String rowDetail;
    private String rowAction;

    MidgroundPanelButton(Component label, OnPress press) {
        super(0, 0, 1, 1, label, press, DEFAULT_NARRATION);
        setTooltipDelay(Duration.ofMillis(650));
    }

    void row(ItemStack icon, String title, String detail, String action, boolean tracked) {
        this.icon = icon;
        this.rowTitle = title;
        this.rowDetail = detail;
        this.rowAction = action;
        this.selected = tracked;
        setMessage(Component.literal(action + " " + title));
        setTooltip(Tooltip.create(Component.literal(title + "\n" + detail)));
    }

    @Override
    protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        Font font = Minecraft.getInstance().font;
        int x = getX();
        int y = getY();
        int w = getWidth();
        int h = getHeight();
        boolean over = active && isHoveredOrFocused();
        int edge = selected ? WayfinderDisplay.CYAN : over ? 0xFF9DBCC5 : 0xFF465862;
        if (rowTitle != null) {
            g.fill(x, y, x + w, y + h, selected ? 0xFF123A42 : over ? 0xFF22333B : 0xFF151E26);
            if (selected || over) g.outline(x, y, w, h, edge);
            else g.fill(x, y + h - 1, x + w, y + h, 0xFF293942);
            if (selected) g.fill(x + 1, y + 2, x + 3, y + h - 2, WayfinderDisplay.CYAN);
            g.item(icon, x + 5, y + (h - 16) / 2);
            int actionWidth = font.width(rowAction) + 10;
            int actionX = x + w - actionWidth - 4;
            int textX = x + 25;
            int textWidth = actionX - textX - 3;
            g.text(font, WayfinderDisplay.fit(font, rowTitle, textWidth), textX, y + 3,
                    selected ? WayfinderDisplay.CYAN : WayfinderDisplay.INK, false);
            g.text(font, WayfinderDisplay.fit(font, rowDetail, textWidth), textX, y + 13,
                    WayfinderDisplay.MUTED, false);
            int ay = y + (h - 14) / 2;
            g.fill(actionX, ay, actionX + actionWidth, ay + 14, selected ? 0xFF134952 : 0xFF23313A);
            g.outline(actionX, ay, actionWidth, 14, selected ? WayfinderDisplay.EDGE : 0xFF40525C);
            g.text(font, rowAction, actionX + 5, ay + 3, active ? WayfinderDisplay.CYAN : WayfinderDisplay.MUTED, false);
            return;
        }

        WayfinderDisplay.frame(g, x, y, w, h, selected ? 0xFF13434B : over ? 0xFF30424A : 0xFF1E2B34, edge);
        if (selected) g.fill(x + 4, y + h - 2, x + w - 4, y + h - 1, WayfinderDisplay.CYAN);
        String label = getMessage().getString();
        int iconSize = w < 80 ? 12 : 16;
        int iconWidth = !icon.isEmpty() ? iconSize + 1 : 0;
        String fitted = WayfinderDisplay.fit(font, label, w - iconWidth - 4);
        int labelWidth = font.width(fitted);
        int start = x + (w - (labelWidth + iconWidth)) / 2;
        if (!icon.isEmpty()) {
            g.pose().pushMatrix();
            g.pose().translate((float) start, (float) (y + (h - iconSize) / 2));
            g.pose().scale(iconSize / 16.0F);
            g.item(icon, 0, 0);
            g.pose().popMatrix();
        }
        g.text(font, fitted, start + iconWidth, y + (h - 8) / 2,
                !active ? WayfinderDisplay.MUTED : selected ? WayfinderDisplay.CYAN : accent, false);
    }
}
