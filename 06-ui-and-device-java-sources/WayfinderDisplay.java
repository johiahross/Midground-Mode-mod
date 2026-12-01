package com.midground.midgroundmode.client;

import com.midground.midgroundmode.MidgroundMode;
import com.midground.midgroundmode.network.OpenWayfinderPayload;
import com.midground.midgroundmode.wayfinder.ActiveNavigationTarget;
import com.midground.midgroundmode.wayfinder.NavigationMath;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Shared Wayfinder glass, casing and readouts. All distances use the server's latest target. */
final class WayfinderDisplay {
    static final int CYAN = 0xFF65F1EE;
    static final int EDGE = 0xFF267882;
    static final int IRON = 0xFF596B73;
    static final int AMBER = 0xFFF4BF62;
    static final int INK = 0xFFECF4F5;
    static final int MUTED = 0xFFA2B9C1;

    private static final Identifier DIAL = texture("wayfinder_dial");
    private static final Identifier SMALL_DIAL = texture("wayfinder_dial_small");
    private static final Identifier ARROW = texture("wayfinder_arrow");
    private static final Map<String, ItemStack> oreIcons = new HashMap<>();
    private static final Map<Item, ItemStack> icons = new HashMap<>();

    private WayfinderDisplay() {}

    private static Identifier texture(String name) {
        return Identifier.fromNamespaceAndPath(MidgroundMode.MODID, "textures/gui/" + name + ".png");
    }

    // The server chooses the representative for each group, including modded and deepslate-only ores.
    static void updateOreIcons(List<OpenWayfinderPayload.OreEntry> entries) {
        oreIcons.clear();
        for (var entry : entries) {
            Item item = BuiltInRegistries.ITEM.getValue(entry.iconId());
            oreIcons.put(entry.groupKey(), icon(item == Items.AIR ? Items.IRON_PICKAXE : item));
        }
    }

    static ItemStack icon(Item item) {
        return icons.computeIfAbsent(item, ItemStack::new);
    }

    static ItemStack oreIcon(String key) {
        return oreIcons.getOrDefault(key, icon(Items.IRON_PICKAXE));
    }

    static ItemStack targetIcon(ActiveNavigationTarget target) {
        return switch (target.type()) {
            case ORE -> oreIcon(target.targetKey());
            case BIOME -> icon(Items.SPRUCE_SAPLING);
            case ALEXS_CAVE -> icon(Items.AMETHYST_CLUSTER);
            case WAYPOINT -> icon(Items.CYAN_BANNER);
            case STARTING_REGION -> icon(Items.RED_BED);
        };
    }

    static ItemStack dimensionIcon(Identifier dim) {
        if (dim.equals(Level.OVERWORLD.identifier())) return icon(Items.GRASS_BLOCK);
        if (dim.equals(Level.NETHER.identifier())) return icon(Items.NETHERRACK);
        if (dim.equals(Level.END.identifier())) return icon(Items.END_STONE);
        return icon(Items.ENDER_PEARL);
    }

    record Reading(boolean sameDimension, boolean resolved, boolean centered, float bearing, int distance, int deltaY) {
        static final Reading IDLE = new Reading(false, false, false, 0, 0, 0);

        static Reading measure(LocalPlayer player, ActiveNavigationTarget target) {
            if (player == null || target == null || target.displayName().isEmpty()) return IDLE;
            boolean same = player.level().dimension().identifier().equals(target.dimensionId());
            if (!same || !target.found()) return new Reading(same, false, false, 0, 0, 0);
            double x = target.targetX() + 0.5;
            double y = target.targetY() + 0.5;
            double z = target.targetZ() + 0.5;
            boolean centered = player.getBlockX() == target.targetX() && player.getBlockZ() == target.targetZ();
            float bearing = NavigationMath.relativeBearingDegrees(player.getX(), player.getZ(), player.getYRot(), x, z);
            int distance = NavigationMath.distance3D(player.getX(), player.getY(), player.getZ(), x, y, z);
            return new Reading(true, true, centered, bearing, distance, target.targetY() - player.getBlockY());
        }

        String elevation() {
            return deltaY == 0 ? "Level" : (deltaY > 0 ? "+" : "") + deltaY + " m";
        }

        int bars() {
            if (!resolved) return 0;
            if (distance <= 8) return 5;
            if (distance <= 32) return 4;
            if (distance <= 96) return 3;
            return distance <= 256 ? 2 : 1;
        }
    }

    static String unavailable(ActiveNavigationTarget target, Reading reading) {
        if (target == null || target.displayName().isEmpty()) return "Awaiting location";
        if (!reading.sameDimension()) return "In " + target.dimensionId().getPath().replace('_', ' ');
        return switch (target.type()) {
            case ORE -> "No vein nearby";
            case BIOME, ALEXS_CAVE -> "No biome nearby";
            default -> "Awaiting location";
        };
    }

    static String fit(Font font, String text, int width) {
        if (font.width(text) <= width) return text;
        if (width < font.width("...")) return "";
        return font.plainSubstrByWidth(text, width - font.width("...")) + "...";
    }

    static void radar(GuiGraphicsExtractor g, int x, int y, int size, Reading reading) {
        boolean small = size <= 32;
        int source = small ? 30 : 80;
        g.blit(RenderPipelines.GUI_TEXTURED, small ? SMALL_DIAL : DIAL, x, y, 0, 0,
                size, size, source, source, source, source);
        int cx = x + size / 2;
        int cy = y + size / 2;
        if (!reading.resolved()) {
            int unit = Math.max(1, size / 30);
            for (int i = -1; i <= 1; i++) {
                int line = cy + i * 3 * unit;
                g.fill(cx - 3 * unit, line, cx + 3 * unit, line + unit, 0xFF64B6BC);
            }
        } else if (reading.centered()) {
            int radius = Math.max(2, size / 12);
            g.outline(cx - radius, cy - radius, radius * 2, radius * 2, CYAN);
            g.fill(cx - 1, cy - 1, cx + 1, cy + 1, AMBER);
        } else {
            int radius = size / 4;
            g.pose().pushMatrix();
            g.pose().translate((float) cx, (float) cy);
            g.pose().rotate((float) Math.toRadians(reading.bearing()));
            g.blit(RenderPipelines.GUI_TEXTURED, ARROW, -radius, -radius, 0, 0,
                    radius * 2, radius * 2, 16, 16, 16, 16);
            g.pose().popMatrix();
        }
    }

    static void bars(GuiGraphicsExtractor g, int x, int baseline, int count) {
        for (int i = 0; i < 5; i++) {
            int left = x + i * 3;
            g.fill(left, baseline - i * 2 - 2, left + 2, baseline, i < count ? CYAN : 0xFF2C424B);
        }
    }

    /** Stepped corners leave the surrounding game visible outside the metal body. */
    static void frame(GuiGraphicsExtractor g, int x, int y, int w, int h, int face, int edge) {
        g.fill(x + 3, y + 1, x + w - 3, y + h - 1, face);
        g.fill(x + 1, y + 3, x + 3, y + h - 3, face);
        g.fill(x + w - 3, y + 3, x + w - 1, y + h - 3, face);
        g.fill(x + 3, y, x + w - 3, y + 1, edge);
        g.fill(x + 3, y + h - 1, x + w - 3, y + h, edge);
        g.fill(x, y + 3, x + 1, y + h - 3, edge);
        g.fill(x + w - 1, y + 3, x + w, y + h - 3, edge);
        for (int i = 1; i <= 2; i++) {
            int yy = y + 3 - i;
            int by = y + h - 4 + i;
            g.fill(x + i, yy, x + i + 1, yy + 1, edge);
            g.fill(x + w - i - 1, yy, x + w - i, yy + 1, edge);
            g.fill(x + i, by, x + i + 1, by + 1, edge);
            g.fill(x + w - i - 1, by, x + w - i, by + 1, edge);
        }
    }

    static void hatches(GuiGraphicsExtractor g, int x, int y, int color) {
        for (int i = 0; i < 3; i++) {
            int left = x + i * 5;
            g.fill(left + 2, y, left + 5, y + 1, color);
            g.fill(left + 1, y + 1, left + 4, y + 2, color);
            g.fill(left, y + 2, left + 3, y + 3, color);
        }
    }
}
