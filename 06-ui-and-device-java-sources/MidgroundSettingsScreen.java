package com.midground.midgroundmode.client;

import com.midground.midgroundmode.config.MidgroundClientConfig;
import com.midground.midgroundmode.config.MidgroundConfig;
import com.midground.midgroundmode.player.FallProtectionMode;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.Locale;

/**
 * Clean personal-settings screen opened directly from Minecraft's Options... screen,
 * letting each player toggle Flap Wings, Fall Protection, and Wayfinder HUD preferences
 * without digging into the Mods list.
 */
public class MidgroundSettingsScreen extends Screen {
    private static final double[] SCALE_STEPS = {0.75, 0.85, 1.0, 1.15, 1.3};
    private static final int[] ORE_HORIZ_STEPS = {32, 48, 64, 96, 128};
    private static final int[] ORE_VERT_STEPS = {32, 48, 64, 96, 128, 256};

    private final Screen parent;

    private Button wingsBtn;
    private Button fallBtn;
    private Button hudVisibleBtn;
    private Button hudPosBtn;
    private Button hudScaleBtn;
    private Button oreHorizBtn;
    private Button oreVertBtn;

    public MidgroundSettingsScreen(Screen parent) {
        super(Component.translatable("screen.midgroundmode.settings"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int btnW = 240;
        int btnH = 20;
        int x = (this.width - btnW) / 2;
        int y = Math.max(40, (this.height - 172) / 2);

        this.wingsBtn = this.addRenderableWidget(Button.builder(wingsLabel(), btn -> {
            boolean next = !MidgroundClientConfig.isFlapWingsEnabled();
            MidgroundClientConfig.ENABLE_FLAP_WINGS.set(next);
            MidgroundClientConfig.ENABLE_FLAP_WINGS.save();
            btn.setMessage(wingsLabel());
        }).bounds(x, y, btnW, btnH).tooltip(Tooltip.create(Component.literal(
                "Turn the animated wings, midair flapping, gliding, and stamina bar on or off for your character."
        ))).build());

        y += 23;
        this.fallBtn = this.addRenderableWidget(Button.builder(fallLabel(), btn -> {
            FallProtectionMode[] modes = FallProtectionMode.values();
            FallProtectionMode cur = MidgroundClientConfig.getFallProtectionMode();
            FallProtectionMode next = modes[(cur.ordinal() + 1) % modes.length];
            MidgroundClientConfig.FALL_PROTECTION.set(next);
            MidgroundClientConfig.FALL_PROTECTION.save();
            btn.setMessage(fallLabel());
        }).bounds(x, y, btnW, btnH).tooltip(Tooltip.create(Component.literal(
                "OFF = normal fall damage | No Fall Damage = normal falling, 0 damage | Slow Falling = gentle Sky Pyramid float, 0 damage."
        ))).build());

        y += 25;
        this.hudVisibleBtn = this.addRenderableWidget(Button.builder(hudVisibleLabel(), btn -> {
            boolean next = !MidgroundClientConfig.isWayfinderHudVisible();
            MidgroundClientConfig.WAYFINDER_HUD_VISIBLE.set(next);
            MidgroundClientConfig.WAYFINDER_HUD_VISIBLE.save();
            btn.setMessage(hudVisibleLabel());
        }).bounds(x, y, btnW, btnH).tooltip(Tooltip.create(Component.literal(
                "Show or hide the live Wayfinder navigation arrow HUD while tracking targets."
        ))).build());

        y += 23;
        this.hudPosBtn = this.addRenderableWidget(Button.builder(hudPosLabel(), btn -> {
            MidgroundClientConfig.WayfinderHudPosition[] vals = MidgroundClientConfig.WayfinderHudPosition.values();
            MidgroundClientConfig.WayfinderHudPosition cur = MidgroundClientConfig.getWayfinderHudPosition();
            MidgroundClientConfig.WayfinderHudPosition next = vals[(cur.ordinal() + 1) % vals.length];
            MidgroundClientConfig.WAYFINDER_HUD_POSITION.set(next);
            MidgroundClientConfig.WAYFINDER_HUD_POSITION.save();
            btn.setMessage(hudPosLabel());
        }).bounds(x, y, btnW, btnH).tooltip(Tooltip.create(Component.literal(
                "Choose where the Wayfinder Navigation HUD anchors on screen."
        ))).build());

        y += 23;
        this.hudScaleBtn = this.addRenderableWidget(Button.builder(hudScaleLabel(), btn -> {
            double cur = MidgroundClientConfig.getWayfinderHudScale();
            double next = SCALE_STEPS[0];
            for (int i = 0; i < SCALE_STEPS.length; i++) {
                if (Math.abs(SCALE_STEPS[i] - cur) < 0.06) {
                    next = SCALE_STEPS[(i + 1) % SCALE_STEPS.length];
                    break;
                }
            }
            MidgroundClientConfig.WAYFINDER_HUD_SCALE.set(next);
            MidgroundClientConfig.WAYFINDER_HUD_SCALE.save();
            btn.setMessage(hudScaleLabel());
        }).bounds(x, y, btnW, btnH).tooltip(Tooltip.create(Component.literal(
                "Adjust the size of the Wayfinder Live Navigation HUD."
        ))).build());

        y += 25;
        boolean canEditServerRange = Minecraft.getInstance().hasSingleplayerServer() && MidgroundConfig.SPEC.isLoaded();
        Tooltip inactiveRangeTooltip = Tooltip.create(Component.literal(
                "Join a singleplayer world (or edit saves/<world>/serverconfig/midgroundmode-server.toml) to change world ore scan range."
        ));

        this.oreHorizBtn = this.addRenderableWidget(Button.builder(oreHorizLabel(), btn -> {
            if (!MidgroundConfig.SPEC.isLoaded()) {
                return;
            }
            int cur = MidgroundConfig.getOreScanHorizontalRadius();
            int next = nextIntStep(cur, ORE_HORIZ_STEPS);
            MidgroundConfig.ORE_SCAN_HORIZONTAL_RADIUS.set(next);
            MidgroundConfig.ORE_SCAN_HORIZONTAL_RADIUS.save();
            btn.setMessage(oreHorizLabel());
        }).bounds(x, y, 118, btnH).tooltip(canEditServerRange
                ? Tooltip.create(Component.literal("Horizontal search radius in blocks around you for the Ore Finder (default 64m)."))
                : inactiveRangeTooltip).build());
        this.oreHorizBtn.active = canEditServerRange;

        this.oreVertBtn = this.addRenderableWidget(Button.builder(oreVertLabel(), btn -> {
            if (!MidgroundConfig.SPEC.isLoaded()) {
                return;
            }
            int cur = MidgroundConfig.getOreScanVerticalRadius();
            int next = nextIntStep(cur, ORE_VERT_STEPS);
            MidgroundConfig.ORE_SCAN_VERTICAL_RADIUS.set(next);
            MidgroundConfig.ORE_SCAN_VERTICAL_RADIUS.save();
            btn.setMessage(oreVertLabel());
        }).bounds(x + 122, y, 118, btnH).tooltip(canEditServerRange
                ? Tooltip.create(Component.literal("Vertical search radius (+/- blocks above & below you) for the Ore Finder (default +/-64m)."))
                : inactiveRangeTooltip).build());
        this.oreVertBtn.active = canEditServerRange;

        this.addRenderableWidget(Button.builder(Component.literal("Done"), btn -> onClose())
                .bounds((this.width - 200) / 2, this.height - 28, 200, 20).build());
    }

    private Component wingsLabel() {
        boolean on = MidgroundClientConfig.isFlapWingsEnabled();
        return Component.literal("Flap Wings: ")
                .append(Component.literal(on ? "ON" : "OFF")
                        .withStyle(on ? ChatFormatting.GREEN : ChatFormatting.RED));
    }

    private Component fallLabel() {
        FallProtectionMode mode = MidgroundClientConfig.getFallProtectionMode();
        Component value = switch (mode) {
            case OFF -> Component.literal("OFF (Normal Damage)").withStyle(ChatFormatting.GRAY);
            case NO_FALL_DAMAGE -> Component.literal("No Fall Damage").withStyle(ChatFormatting.AQUA);
            case SLOW_FALLING -> Component.literal("Slow Falling Float").withStyle(ChatFormatting.GREEN);
        };
        return Component.literal("Fall Protection: ").append(value);
    }

    private Component hudVisibleLabel() {
        boolean on = MidgroundClientConfig.isWayfinderHudVisible();
        return Component.literal("Wayfinder HUD: ")
                .append(Component.literal(on ? "ON" : "OFF")
                        .withStyle(on ? ChatFormatting.GREEN : ChatFormatting.RED));
    }

    private Component hudPosLabel() {
        String label = switch (MidgroundClientConfig.getWayfinderHudPosition()) {
            case TOP_CENTER -> "Top Center";
            case BOTTOM_LEFT -> "Bottom Left";
            case TOP_LEFT -> "Top Left";
            case MID_LEFT -> "Mid Left";
            case MID_RIGHT -> "Mid Right";
        };
        return Component.literal("HUD Position: ")
                .append(Component.literal(label).withStyle(ChatFormatting.AQUA));
    }

    private Component hudScaleLabel() {
        String txt = String.format(Locale.ROOT, "%.2fx", MidgroundClientConfig.getWayfinderHudScale());
        return Component.literal("HUD Size: ")
                .append(Component.literal(txt).withStyle(ChatFormatting.AQUA));
    }

    private Component oreHorizLabel() {
        return Component.literal("Ore Horiz: ")
                .append(Component.literal(MidgroundConfig.getOreScanHorizontalRadius() + "m").withStyle(ChatFormatting.GREEN));
    }

    private Component oreVertLabel() {
        return Component.literal("Ore Vert: ")
                .append(Component.literal("\u00B1" + MidgroundConfig.getOreScanVerticalRadius() + "m").withStyle(ChatFormatting.GREEN));
    }

    private static int nextIntStep(int current, int[] steps) {
        for (int i = 0; i < steps.length; i++) {
            if (steps[i] == current) {
                return steps[(i + 1) % steps.length];
            }
        }
        for (int step : steps) {
            if (step > current) {
                return step;
            }
        }
        return steps[0];
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        graphics.centeredText(this.font,
                Component.literal("Midground Settings").withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD),
                this.width / 2, 14, 0xFFFFFFFF);
        graphics.centeredText(this.font,
                Component.literal("Personal toggles for your character (independent per player in co-op)")
                        .withStyle(ChatFormatting.GRAY),
                this.width / 2, 26, 0xFFAAAAAA);
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().setScreen(parent);
    }
}
