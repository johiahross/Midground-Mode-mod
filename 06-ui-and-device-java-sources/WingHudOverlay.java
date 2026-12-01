package com.midground.midgroundmode.client;

import com.midground.midgroundmode.MidgroundMode;
import com.midground.midgroundmode.config.MidgroundClientConfig;
import com.midground.midgroundmode.wings.WingHelper;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.gui.GuiLayer;

/**
 * Renders a compact single-row Flap Wing stamina HUD above the food bar, cleanly scaling
 * for both starter (12) and Wing Upgrade Crystal (24) capacities without adding screen clutter.
 */
public final class WingHudOverlay implements GuiLayer {
    private static final Identifier FEATHER_FULL =
            Identifier.fromNamespaceAndPath(MidgroundMode.MODID, "textures/gui/wing_feather_full.png");
    private static final Identifier FEATHER_EMPTY =
            Identifier.fromNamespaceAndPath(MidgroundMode.MODID, "textures/gui/wing_feather_empty.png");

    @Override
    public void render(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.options.hideGui || !ClientMidgroundState.isMidgroundEnabled()
                || !MidgroundClientConfig.isFlapWingsEnabled() || WingHelper.shouldYieldFlight(player)) {
            return;
        }
        if (!WingHelper.isWearingWings(player)) {
            return;
        }

        int stamina = Math.max(0, ClientWingState.getStamina());
        int maxStamina = Math.max(1, ClientWingState.getMaxStamina());
        int cooldown = ClientWingState.getCooldownTicks();
        boolean airborne = !player.onGround() && !player.isInWater();
        boolean recharging = stamina < maxStamina;

        if (!airborne && !recharging && cooldown <= 0) {
            return;
        }

        int screenW = graphics.guiWidth();
        int screenH = graphics.guiHeight();
        int rightX = screenW / 2 + 91;
        int y = screenH - 49;
        if (player.getAirSupply() < player.getMaxAirSupply()) {
            y -= 10;
        }

        // Fit cleanly in one compact row (<= 12 feather icons matching the food bar footprint)
        int displaySlots = Math.min(12, maxStamina);
        int iconStep = 7;
        int totalWidth = Math.max(0, (displaySlots - 1) * iconStep + 9);
        int startX = rightX - totalWidth;

        boolean upgradedTier = maxStamina > 12;
        int baseFilled = cooldown > 0 ? 0 : Math.min(displaySlots, stamina);
        int overchargeFilled = cooldown > 0 ? 0 : Math.max(0, Math.min(displaySlots, stamina - displaySlots));

        for (int i = 0; i < displaySlots; i++) {
            int ix = startX + i * iconStep;
            boolean filled = i < baseFilled;
            boolean overcharged = upgradedTier && i < overchargeFilled;
            Identifier tex = filled ? FEATHER_FULL : FEATHER_EMPTY;
            int tint = cooldown > 0
                    ? 0xFFFF8888
                    : (overcharged ? 0xFFFFE566 : 0xFFFFFFFF);
            graphics.blit(RenderPipelines.GUI_TEXTURED, tex, ix, y, 0.0F, 0.0F, 9, 9, 9, 9, tint);
        }

        String countLabel = stamina + "/" + maxStamina;
        int labelColor = cooldown > 0
                ? 0xFFFF7777
                : (upgradedTier && stamina > 12 ? 0xFFFFE566 : 0xFF9DF8EE);
        int labelW = mc.font.width(countLabel);
        graphics.text(mc.font, countLabel, startX - labelW - 4, y + 1, labelColor, true);
    }
}
