package com.midground.midgroundmode.client;

import com.midground.midgroundmode.config.MidgroundClientConfig;
import com.midground.midgroundmode.wayfinder.ActiveNavigationTarget;
import com.midground.midgroundmode.wayfinder.NavigationMath;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.neoforged.fml.InterModComms;
import net.neoforged.neoforge.client.gui.GuiLayer;

import java.util.Map;
import java.util.function.Supplier;

/**
 * Compact, non-blocking live navigation HUD rendered while a Wayfinder target is active.
 * Positioned clear of the minimap, hotbar, breadcrumbs badge, and wing stamina bar.
 */
public final class WayfinderHudOverlay implements GuiLayer {
    private static final int MIN_BOX_W = 164;
    private static final int BOX_H = 30;
    private static final int COMPANION_ONLY_H = 22;
    private static final int EXTRA_ROW_H = 17;
    private static volatile Supplier<Map.Entry<Component, Float>> companionStatus = () -> null;

    static void receiveCompanionStatus() {
        InterModComms.getMessages("midgroundmode", "iron_giant_hud_v1"::equals)
                .filter(message -> message.senderModId().equals("irongiantcompanion"))
                .findFirst().ifPresent(message -> acceptCompanionStatus(message.messageSupplier().get()));
    }

    // The versioned message provides a live (text, fill) supplier and an acknowledgement callback.
    @SuppressWarnings("unchecked")
    private static void acceptCompanionStatus(Object registration) {
        if (registration instanceof Map.Entry<?, ?> entry && entry.getKey() instanceof Supplier<?> status
                && entry.getValue() instanceof Runnable accepted) {
            companionStatus = (Supplier<Map.Entry<Component, Float>>) status;
            accepted.run();
        }
    }

    @Override
    public void render(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.options.hideGui) {
            return;
        }
        Map.Entry<Component, Float> companion = companionStatus.get();
        ActiveNavigationTarget target = visibleTarget();
        if (target == null && companion == null) {
            return;
        }

        WayfinderDisplay.Reading reading = target == null ? WayfinderDisplay.Reading.IDLE
                : WayfinderDisplay.Reading.measure(player, target);
        // Size from the same strings and metrics used in 1.3.17 so every configured anchor stays put.
        String title = target == null ? "" : target.displayName();
        if (mc.font.width(title) > 160) {
            title = mc.font.plainSubstrByWidth(title, 154) + "...";
        }

        String subtitle;
        if (target == null) {
            subtitle = "";
        } else if (!reading.sameDimension()) {
            subtitle = WayfinderDisplay.unavailable(target, reading);
        } else if (!target.found()) {
            subtitle = "No vein nearby (keep moving)";
        } else {
            subtitle = reading.distance() + "m   " + NavigationMath.verticalDeltaText(player.getBlockY(), target.targetY());
        }

        int boxW = target == null ? 116 : Math.max(MIN_BOX_W, 38 + Math.max(mc.font.width(title), mc.font.width(subtitle)));
        int frameX = target == null ? 0 : 13;
        int rowX = target == null ? 8 : 33;
        if (companion != null) {
            boxW = Math.max(boxW, rowX + mc.font.width(companion.getKey()) + 8);
        }
        int boxH = target == null ? COMPANION_ONLY_H : BOX_H + (companion == null ? 0 : EXTRA_ROW_H);
        float scale = (float) MidgroundClientConfig.getWayfinderHudScale();
        int screenW = graphics.guiWidth();
        int screenH = graphics.guiHeight();
        int scaledW = Math.round(boxW * scale);
        int scaledH = Math.round(boxH * scale);

        MidgroundClientConfig.WayfinderHudPosition anchor = MidgroundClientConfig.getWayfinderHudPosition();
        int baseX;
        int baseY;
        switch (anchor) {
            case BOTTOM_LEFT -> {
                baseX = 8;
                baseY = screenH - scaledH - 8;
            }
            case TOP_CENTER -> {
                baseX = (screenW - scaledW) / 2;
                baseY = 6;
            }
            case MID_LEFT -> {
                baseX = 8;
                baseY = (screenH - scaledH) / 2;
            }
            case MID_RIGHT -> {
                baseX = screenW - scaledW - 8;
                baseY = (screenH - scaledH) / 2;
            }
            default -> {
                // TOP_LEFT (flush at top-left corner, clear of Jade and minimap)
                baseX = 6;
                baseY = 6;
            }
        }

        int drawX = Math.max(2, Math.min(screenW - scaledW - 2, baseX + MidgroundClientConfig.getWayfinderHudOffsetX()));
        int drawY = Math.max(2, Math.min(screenH - scaledH - 2, baseY + MidgroundClientConfig.getWayfinderHudOffsetY()));

        graphics.pose().pushMatrix();
        graphics.pose().translate((float) drawX, (float) drawY);
        if (scale != 1.0F) {
            graphics.pose().scale(scale);
        }

        int frameY = target == null ? 0 : 1;
        int frameBottom = boxH - frameY;
        WayfinderDisplay.frame(graphics, frameX, frameY, boxW - frameX, frameBottom - frameY, 0xDB09171E, WayfinderDisplay.EDGE);
        graphics.fill(frameX + (target == null ? 7 : 15), frameY,
                Math.min(frameX + 68, boxW - (target == null ? 8 : 21)), frameY + 1, WayfinderDisplay.CYAN);
        graphics.fill(boxW - 26, frameBottom - 1, boxW - 6, frameBottom, WayfinderDisplay.CYAN);

        if (target != null) {
            drawNavigation(graphics, mc, target, reading, title, subtitle, boxW);
        }
        if (companion != null) {
            int textY = target == null ? 4 : 30;
            int barY = textY + 11;
            int barW = boxW - rowX - 8;
            int filled = Math.round(barW * companion.getValue());
            graphics.text(mc.font, companion.getKey(), rowX, textY, WayfinderDisplay.INK, false);
            graphics.fill(rowX, barY, rowX + barW, barY + 3, 0xFF2C424B);
            if (filled > 0) {
                graphics.fill(rowX, barY, rowX + filled, barY + 3, WayfinderDisplay.CYAN);
            }
        }
        graphics.pose().popMatrix();
    }

    private static ActiveNavigationTarget visibleTarget() {
        if (!ClientMidgroundState.isMidgroundEnabled() || !ClientNavigationState.isActive()
                || !MidgroundClientConfig.isWayfinderHudVisible()) {
            return null;
        }
        ActiveNavigationTarget target = ClientNavigationState.getTarget();
        return target != null && !target.displayName().isEmpty() ? target : null;
    }

    private static void drawNavigation(GuiGraphicsExtractor graphics, Minecraft mc, ActiveNavigationTarget target,
                                       WayfinderDisplay.Reading reading, String title, String subtitle, int boxW) {
        WayfinderDisplay.radar(graphics, 0, 0, BOX_H, reading);
        graphics.text(mc.font, "Wayfinder", 33, 2, WayfinderDisplay.CYAN, false);
        WayfinderDisplay.hatches(graphics, boxW - 20, 4, WayfinderDisplay.AMBER);
        graphics.item(WayfinderDisplay.targetIcon(target), 32, 11);
        graphics.text(mc.font, WayfinderDisplay.fit(mc.font, title, boxW - 55),
                50, 11, WayfinderDisplay.INK, false);

        String detail = reading.resolved() ? subtitle : WayfinderDisplay.unavailable(target, reading);
        int detailWidth = boxW - 73;
        // Very distant coordinates can produce two long numbers. Keep both readable in the existing box.
        float textScale = reading.resolved() ? Math.min(1F, (float) detailWidth / Math.max(1, mc.font.width(detail))) : 1F;
        graphics.pose().pushMatrix();
        graphics.pose().translate(50F, 20F);
        graphics.pose().scale(textScale);
        graphics.text(mc.font, reading.resolved() ? detail : WayfinderDisplay.fit(mc.font, detail, detailWidth),
                0, 0, reading.resolved() ? WayfinderDisplay.INK : WayfinderDisplay.AMBER, false);
        graphics.pose().popMatrix();
        WayfinderDisplay.bars(graphics, boxW - 19, 26, reading.bars());
    }
}
