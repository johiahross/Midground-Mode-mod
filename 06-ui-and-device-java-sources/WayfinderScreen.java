package com.midground.midgroundmode.client;

import com.midground.midgroundmode.network.OpenWayfinderPayload;
import com.midground.midgroundmode.network.SetStartingRegionPayload;
import com.midground.midgroundmode.network.TravelStartingRegionPayload;
import com.midground.midgroundmode.network.WayfinderCaveTeleportPayload;
import com.midground.midgroundmode.network.WayfinderStopTrackPayload;
import com.midground.midgroundmode.network.WayfinderTeleportPayload;
import com.midground.midgroundmode.network.WayfinderTrackPayload;
import com.midground.midgroundmode.network.WayfinderWaypointPayload;
import com.midground.midgroundmode.wayfinder.ActiveNavigationTarget;
import com.midground.midgroundmode.wayfinder.BiomeLocatorService;
import com.midground.midgroundmode.wayfinder.NavigationTargetType;
import com.midground.midgroundmode.wayfinder.WayfinderWaypoint;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Full-screen Wayfinder selector for Ores, Alex's Caves & Biomes, Saved Waypoints, Starting Region,
 * and Dimension travel. Uses a fixed, pre-registered widget pool updated in place so typing/scrolling
 * never mutates the screen widget list or drops controls, and auto-closes cleanly when Track is clicked.
 */
public class WayfinderScreen extends Screen {
    private enum Tab {
        ORES("Ores", Items.DIAMOND_PICKAXE),
        BIOMES("Biomes", Items.SPRUCE_SAPLING),
        WAYPOINTS("Waypoints", Items.CYAN_BANNER),
        DIMENSIONS("Dimensions", Items.ENDER_PEARL);

        final String label;
        final Item icon;

        Tab(String label, Item icon) {
            this.label = label;
            this.icon = icon;
        }
    }

    private static final int MAX_ROW_POOL = 6;
    private static final int ROW_H = 24;
    private static final int BODY_TOP = 81;
    private static final int INPUT_H = 21;
    private static final int FOOTER_H = 28;

    private final List<OpenWayfinderPayload.OreEntry> allOres;
    private final List<OpenWayfinderPayload.BiomeEntry> allBiomes;
    private final List<OpenWayfinderPayload.CaveEntry> caves;
    private final List<WayfinderWaypoint> waypoints;
    private final List<OpenWayfinderPayload.WayfinderEntry> dimensions;
    private final boolean allowCaveTeleport;
    private final boolean requiresKeys;
    private final OpenWayfinderPayload.StartingRegionLaunchInfo startingRegion;
    private boolean awaitingTarget;
    private ActiveNavigationTarget lastTarget;
    private final String trackingLabel;

    private final List<OpenWayfinderPayload.OreEntry> filteredOres = new ArrayList<>();
    private final List<BiomeRow> filteredBiomeRows = new ArrayList<>();

    private Tab activeTab = Tab.ORES;
    private int scrollOffset = 0;
    private boolean suppressResponder = false;
    private String lastQuery = "";

    private MidgroundPanelButton stopTrackBtn;
    private MidgroundPanelButton startRegionTravelBtn;
    private final MidgroundPanelButton[] tabs = new MidgroundPanelButton[Tab.values().length];
    private EditBox inputBox;
    private MidgroundPanelButton saveWaypointBtn;
    private final MidgroundPanelButton[] primaryRowBtns = new MidgroundPanelButton[MAX_ROW_POOL];
    private final MidgroundPanelButton[] secondaryRowBtns = new MidgroundPanelButton[MAX_ROW_POOL];
    private MidgroundPanelButton setStartBtn;
    private MidgroundPanelButton closeBtn;
    private boolean draggingScroll;
    private double thumbGrab;

    public WayfinderScreen(OpenWayfinderPayload payload) {
        super(Component.translatable("screen.midgroundmode.wayfinder"));
        this.allOres = payload.ores();
        this.allBiomes = payload.biomes();
        this.caves = payload.caves();
        this.waypoints = payload.waypoints();
        this.dimensions = payload.dimensions();
        this.allowCaveTeleport = payload.allowCaveTeleport();
        this.requiresKeys = payload.requiresKeys();
        this.startingRegion = payload.startingRegion();
        this.awaitingTarget = payload.trackingActive() && !ClientNavigationState.isActive();
        this.trackingLabel = payload.trackingLabel();
        WayfinderDisplay.updateOreIcons(this.allOres);
        // Saving a waypoint or resetting the start refreshes this payload while the screen is open.
        if (Minecraft.getInstance().screen instanceof WayfinderScreen previous) {
            activeTab = previous.activeTab;
            scrollOffset = previous.scrollOffset;
            lastQuery = activeTab == Tab.WAYPOINTS ? "" : previous.lastQuery;
        }
    }

    private boolean showsInputBar() {
        return activeTab != Tab.DIMENSIONS;
    }

    private int panelWidth() {
        return Math.min(490, width - 8);
    }

    private int panelHeight() {
        return Math.min(BODY_TOP + INPUT_H + ROW_H * MAX_ROW_POOL + FOOTER_H, height - 8);
    }

    private int left() { return (width - panelWidth()) / 2; }
    private int top() { return (height - panelHeight()) / 2; }
    private int innerLeft() { return left() + 8; }
    private int innerRight() { return left() + panelWidth() - 8; }
    private int footerY() { return top() + panelHeight() - FOOTER_H; }
    private int listTop() { return top() + BODY_TOP + (showsInputBar() ? INPUT_H : 0); }

    private boolean hasSideRadar() {
        return panelWidth() >= 416 && panelHeight() >= 202;
    }

    private int listRight() {
        return innerRight() - (hasSideRadar() ? 106 : 0);
    }

    private int visibleRows() {
        return Math.clamp((footerY() - listTop()) / ROW_H, 1, MAX_ROW_POOL);
    }

    private boolean tracking() {
        return awaitingTarget || ClientNavigationState.isActive();
    }

    private MidgroundPanelButton button(Component label, Button.OnPress onPress) {
        return addRenderableWidget(new MidgroundPanelButton(label, onPress));
    }

    @Override
    protected void init() {
        this.clearWidgets();
        stopTrackBtn = button(Component.literal("Stop Tracking"), btn -> {
            ClientPacketDistributor.sendToServer(WayfinderStopTrackPayload.INSTANCE);
            ClientNavigationState.clear();
            onClose();
        });
        stopTrackBtn.accent = 0xFFFFA88E;
        startRegionTravelBtn = button(Component.translatable("button.midgroundmode.travel_starting_region"), btn -> {
            ClientPacketDistributor.sendToServer(new TravelStartingRegionPayload());
            onClose();
        });
        startRegionTravelBtn.setTooltip(Tooltip.create(Component.literal(buildStartingBiomeTooltip())));
        for (Tab tab : Tab.values()) {
            MidgroundPanelButton widget = button(Component.literal(tab.label), btn -> switchTab(tab));
            widget.icon = WayfinderDisplay.icon(tab.icon);
            widget.setTooltip(Tooltip.create(Component.literal(tab.label)));
            tabs[tab.ordinal()] = widget;
        }

        int inputWidth = listRight() - innerLeft() - (activeTab == Tab.WAYPOINTS ? 68 : 0);
        inputBox = new EditBox(font, innerLeft(), top() + BODY_TOP, inputWidth, 17, Component.literal("Search"));
        inputBox.setMaxLength(48);
        inputBox.setValue(lastQuery);
        inputBox.setTextColor(WayfinderDisplay.INK);
        inputBox.setResponder(text -> {
            if (suppressResponder) return;
            lastQuery = text;
            if (activeTab != Tab.WAYPOINTS) {
                scrollOffset = 0;
                rebuildFilteredLists();
                refreshControlStates();
            }
        });
        addRenderableWidget(inputBox);

        saveWaypointBtn = button(Component.literal("Save Here"), btn ->
                ClientPacketDistributor.sendToServer(new WayfinderWaypointPayload(false, inputBox.getValue().trim())));
        for (int i = 0; i < MAX_ROW_POOL; i++) {
            final int slot = i;
            primaryRowBtns[i] = button(Component.empty(), btn -> onPrimaryRowClick(slot));
            secondaryRowBtns[i] = button(Component.empty(), btn -> onSecondaryRowClick(slot));
        }
        setStartBtn = button(Component.literal("Set Start Here"), btn ->
                ClientPacketDistributor.sendToServer(SetStartingRegionPayload.INSTANCE));
        setStartBtn.accent = WayfinderDisplay.AMBER;
        closeBtn = button(Component.translatable("screen.midgroundmode.close"), btn -> onClose());

        lastTarget = ClientNavigationState.getTarget();
        rebuildFilteredLists();
        refreshControlStates();
    }

    private void switchTab(Tab tab) {
        if (this.activeTab == tab) {
            return;
        }
        this.activeTab = tab;
        this.scrollOffset = 0;
        this.lastQuery = "";
        if (this.inputBox != null) {
            this.suppressResponder = true;
            this.inputBox.setValue("");
            this.suppressResponder = false;
        }
        rebuildFilteredLists();
        refreshControlStates();
    }

    private void rebuildFilteredLists() {
        String q = lastQuery != null ? lastQuery.trim().toLowerCase(Locale.ROOT) : "";

        filteredOres.clear();
        for (OpenWayfinderPayload.OreEntry ore : allOres) {
            if (q.isEmpty()
                    || ore.displayName().toLowerCase(Locale.ROOT).contains(q)
                    || ore.groupKey().toLowerCase(Locale.ROOT).contains(q)) {
                filteredOres.add(ore);
            }
        }

        filteredBiomeRows.clear();
        for (OpenWayfinderPayload.CaveEntry cave : caves) {
            if (q.isEmpty()
                    || cave.displayName().toLowerCase(Locale.ROOT).contains(q)
                    || cave.biomeId().toString().toLowerCase(Locale.ROOT).contains(q)) {
                filteredBiomeRows.add(new BiomeRow(
                        true, cave.biomeId(), cave.displayName(),
                        cave.x(), cave.y(), cave.z(), cave.distance()
                ));
            }
        }
        for (OpenWayfinderPayload.BiomeEntry b : allBiomes) {
            if (b.biomeId().getNamespace().equals("alexscaves")) {
                continue;
            }
            if (q.isEmpty()
                    || b.displayName().toLowerCase(Locale.ROOT).contains(q)
                    || b.biomeId().toString().toLowerCase(Locale.ROOT).contains(q)) {
                filteredBiomeRows.add(new BiomeRow(
                        false, b.biomeId(), b.displayName(), 0, 64, 0, -1
                ));
            }
        }
    }

    private void refreshControlStates() {
        int left = innerLeft();
        int right = innerRight();
        int top = top();
        boolean activeTracking = tracking();
        stopTrackBtn.visible = activeTracking;
        stopTrackBtn.setRectangle(83, 20, right - 88, top + 28);
        startRegionTravelBtn.visible = !activeTracking && startingRegion != null && startingRegion.configured();
        int travelW = Math.min(right - left - 35, font.width(startRegionTravelBtn.getMessage()) + 12);
        startRegionTravelBtn.setRectangle(travelW, 20, right - travelW - 5, top + 28);

        int span = right - left + 3;
        for (Tab tab : Tab.values()) {
            int i = tab.ordinal();
            int x = left + span * i / 4;
            int next = left + span * (i + 1) / 4;
            MidgroundPanelButton widget = tabs[i];
            widget.setRectangle(next - x - 3, 19, x, top + 58);
            widget.selected = activeTab == tab;
        }

        boolean wpTab = activeTab == Tab.WAYPOINTS;
        int listRight = listRight();
        int barY = top + BODY_TOP;
        inputBox.visible = showsInputBar();
        inputBox.active = inputBox.visible;
        inputBox.setRectangle(listRight - left - (wpTab ? 68 : 0), 17, left, barY);
        String hint = switch (activeTab) {
            case ORES -> "Search vanilla & modded ores...";
            case BIOMES -> "Search caves & biomes...";
            case WAYPOINTS -> "Waypoint name (blank for auto)";
            case DIMENSIONS -> "";
        };
        inputBox.setMessage(Component.literal(wpTab ? "Waypoint name" : "Search " + activeTab.label));
        inputBox.setHint(Component.literal(WayfinderDisplay.fit(font, hint, inputBox.getInnerWidth()))
                .withColor(WayfinderDisplay.MUTED & 0xFFFFFF));
        saveWaypointBtn.visible = wpTab;
        saveWaypointBtn.setRectangle(65, 17, listRight - 65, barY);

        int visible = visibleRows();
        int size = currentListSize();
        scrollOffset = Math.clamp(scrollOffset, 0, Math.max(0, size - visible));
        ActiveNavigationTarget target = ClientNavigationState.isActive() ? ClientNavigationState.getTarget() : null;
        for (int slot = 0; slot < MAX_ROW_POOL; slot++) {
            int idx = scrollOffset + slot;
            MidgroundPanelButton primary = primaryRowBtns[slot];
            MidgroundPanelButton secondary = secondaryRowBtns[slot];
            primary.visible = slot < visible && idx < size;
            secondary.visible = false;
            if (!primary.visible) continue;
            String title;
            String detail;
            String action = "Track";
            String secondaryLabel = null;
            String key = "";
            NavigationTargetType type = null;
            ItemStack icon;
            primary.active = true;
            switch (activeTab) {
                case ORES -> {
                    var ore = filteredOres.get(idx);
                    title = ore.displayName();
                    detail = ore.groupKey();
                    key = ore.groupKey();
                    type = NavigationTargetType.ORE;
                    icon = WayfinderDisplay.oreIcon(key);
                }
                case BIOMES -> {
                    BiomeRow row = filteredBiomeRows.get(idx);
                    key = row.biomeId().toString();
                    title = (row.isCave() ? "[Cave] " : "") + row.displayName();
                    detail = row.isCave() ? row.x() + ", " + row.y() + ", " + row.z() + "  (" + row.distance() + " m)" : key;
                    type = row.isCave() ? NavigationTargetType.ALEXS_CAVE : NavigationTargetType.BIOME;
                    icon = WayfinderDisplay.icon(row.isCave() ? Items.AMETHYST_CLUSTER : Items.SPRUCE_SAPLING);
                    if (row.isCave() && allowCaveTeleport) secondaryLabel = "TP";
                }
                case WAYPOINTS -> {
                    WayfinderWaypoint wp = waypoints.get(idx);
                    title = wp.name();
                    detail = wp.dimensionId().getPath() + " @ " + wp.x() + ", " + wp.y() + ", " + wp.z();
                    key = wp.id();
                    type = NavigationTargetType.WAYPOINT;
                    icon = WayfinderDisplay.icon(Items.CYAN_BANNER);
                    secondaryLabel = "X";
                }
                case DIMENSIONS -> {
                    var dim = dimensions.get(idx);
                    boolean locked = !dim.unlocked() && requiresKeys;
                    title = dim.displayName();
                    detail = locked && !dim.keyItemName().isEmpty() ? "Requires 1x " + dim.keyItemName() : dim.subtitle();
                    action = dim.currentDimension() ? "Here" : locked ? "Unlock" : "Travel";
                    primary.active = !dim.currentDimension();
                    icon = WayfinderDisplay.dimensionIcon(dim.dimensionId());
                }
                default -> throw new IllegalStateException();
            }
            boolean tracked = target != null && target.type() == type && key.equals(target.targetKey());
            primary.row(icon, title, detail, tracked ? "Tracking" : action, tracked);
            int rowY = listTop() + slot * ROW_H;
            int rowRight = listRight - 7;
            if (secondaryLabel != null) {
                int secondaryW = activeTab == Tab.WAYPOINTS ? 22 : 29;
                secondary.visible = true;
                secondary.setMessage(Component.literal(secondaryLabel));
                secondary.setTooltip(Tooltip.create(Component.literal((activeTab == Tab.WAYPOINTS ? "Delete " : "Teleport to ") + title)));
                secondary.accent = activeTab == Tab.WAYPOINTS ? 0xFFFFA88E : WayfinderDisplay.INK;
                secondary.setRectangle(secondaryW, ROW_H - 2, rowRight - secondaryW, rowY);
                rowRight -= secondaryW + 2;
            }
            primary.setRectangle(rowRight - left, ROW_H - 2, left, rowY);
        }

        boolean overworld = currentDimId().equals(Level.OVERWORLD.identifier());
        setStartBtn.active = overworld;
        setStartBtn.setTooltip(Tooltip.create(Component.literal(overworld
                ? "Set your current Overworld spot as the Starting Region (/midground start) and update your respawn."
                : "Stand in the Overworld to set the Starting Region.")));
        closeBtn.setRectangle(57, 17, right - 57, footerY() + 6);
        setStartBtn.setRectangle(91, 17, right - 152, footerY() + 6);
    }

    @Override
    public void tick() {
        super.tick();
        ActiveNavigationTarget target = ClientNavigationState.getTarget();
        if (target != lastTarget) {
            lastTarget = target;
            awaitingTarget = false;
            refreshControlStates();
        }
    }

    private void onPrimaryRowClick(int slotIdx) {
        int idx = scrollOffset + slotIdx;
        if (idx < 0 || idx >= currentListSize()) {
            return;
        }
        switch (activeTab) {
            case ORES -> {
                OpenWayfinderPayload.OreEntry ore = filteredOres.get(idx);
                trackAndClose(
                        NavigationTargetType.ORE,
                        ore.groupKey(),
                        ore.displayName(),
                        currentDimId(),
                        0, 0, 0
                );
            }
            case BIOMES -> {
                BiomeRow row = filteredBiomeRows.get(idx);
                NavigationTargetType type = row.isCave() ? NavigationTargetType.ALEXS_CAVE : NavigationTargetType.BIOME;
                trackAndClose(
                        type,
                        row.biomeId().toString(),
                        row.displayName(),
                        row.isCave() ? Level.OVERWORLD.identifier() : currentDimId(),
                        row.x(), row.y(), row.z()
                );
            }
            case WAYPOINTS -> {
                WayfinderWaypoint wp = waypoints.get(idx);
                trackAndClose(
                        NavigationTargetType.WAYPOINT,
                        wp.id(),
                        wp.name(),
                        wp.dimensionId(),
                        wp.x(), wp.y(), wp.z()
                );
            }
            case DIMENSIONS -> {
                OpenWayfinderPayload.WayfinderEntry entry = dimensions.get(idx);
                if (!entry.currentDimension()) {
                    ClientPacketDistributor.sendToServer(new WayfinderTeleportPayload(entry.dimensionId()));
                    this.onClose();
                }
            }
        }
    }

    private void onSecondaryRowClick(int slotIdx) {
        int idx = scrollOffset + slotIdx;
        if (idx < 0 || idx >= currentListSize()) {
            return;
        }
        switch (activeTab) {
            case BIOMES -> {
                BiomeRow row = filteredBiomeRows.get(idx);
                if (row.isCave() && allowCaveTeleport) {
                    ClientPacketDistributor.sendToServer(new WayfinderCaveTeleportPayload(
                            row.x(), row.y(), row.z(), row.biomeId()
                    ));
                    this.onClose();
                }
            }
            case WAYPOINTS -> {
                WayfinderWaypoint wp = waypoints.get(idx);
                ClientPacketDistributor.sendToServer(new WayfinderWaypointPayload(true, wp.id()));
            }
            default -> {
            }
        }
    }

    private String buildStartingBiomeTooltip() {
        if (startingRegion == null) {
            return "One-time travel to your Starting Biome.";
        }
        String raw = startingRegion.startingBiome();
        String label = "Starting Biome";
        if (raw != null && !raw.isBlank()) {
            Identifier parsed = raw.contains(":") ? Identifier.tryParse(raw) : null;
            label = parsed != null ? BiomeLocatorService.formatBiomeName(parsed) : raw;
        }
        return "One-time travel to " + label + " (" + startingRegion.spawnX() + ", " + startingRegion.spawnZ()
                + "). Removed from the top once used.";
    }

    private void trackAndClose(
            NavigationTargetType type,
            String key,
            String name,
            Identifier dimId,
            int x,
            int y,
            int z
    ) {
        ClientPacketDistributor.sendToServer(new WayfinderTrackPayload(type, key, name, dimId, x, y, z));
        this.onClose();
    }

    private Identifier currentDimId() {
        Minecraft mc = Minecraft.getInstance();
        return (mc.level != null) ? mc.level.dimension().identifier() : Level.OVERWORLD.identifier();
    }

    private int currentListSize() {
        return switch (activeTab) {
            case ORES -> filteredOres.size();
            case BIOMES -> filteredBiomeRows.size();
            case WAYPOINTS -> waypoints.size();
            case DIMENSIONS -> dimensions.size();
        };
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        extractTransparentBackground(g);
        int x = left();
        int y = top();
        int w = panelWidth();
        int h = panelHeight();
        WayfinderDisplay.frame(g, x, y, w, h, 0xF5121B23, WayfinderDisplay.CYAN);
        g.fill(x + 6, y + 2, x + w - 6, y + 3, 0xFF52616B);
        g.fill(x + 7, y + h - 3, x + w - 7, y + h - 2, 0xFF36434D);
        WayfinderDisplay.hatches(g, innerLeft() + 4, y + 10, WayfinderDisplay.CYAN);
        WayfinderDisplay.hatches(g, innerRight() - 18, y + 10, WayfinderDisplay.AMBER);
        g.centeredText(font, getTitle(), x + w / 2, y + 7, WayfinderDisplay.CYAN);

        ActiveNavigationTarget target = ClientNavigationState.isActive() ? ClientNavigationState.getTarget() : null;
        WayfinderDisplay.Reading reading = WayfinderDisplay.Reading.measure(minecraft.player, target);
        int left = innerLeft();
        int right = innerRight();
        int statusY = y + 21;
        WayfinderDisplay.frame(g, left, statusY, right - left, 34, 0xFF071A22, WayfinderDisplay.EDGE);
        WayfinderDisplay.radar(g, left + 3, statusY + 2, 30, reading);
        int end = right - 7;
        if (stopTrackBtn.visible) end = stopTrackBtn.getX() - 6;
        if (startRegionTravelBtn.visible) end = startRegionTravelBtn.getX() - 6;
        int labelX = left + 38;
        if (target != null) {
            g.item(WayfinderDisplay.targetIcon(target), labelX, statusY + 9);
            labelX += 20;
        }
        String name = target != null ? target.displayName() : trackingLabel;
        String heading = tracking() ? "Tracking: " + name : "Standby";
        g.text(font, WayfinderDisplay.fit(font, heading, end - labelX), labelX, statusY + 6,
                tracking() ? WayfinderDisplay.CYAN : WayfinderDisplay.INK, false);
        String detail;
        if (reading.resolved()) {
            detail = reading.distance() + " m   " + elevationText(reading);
        } else if (tracking()) {
            detail = WayfinderDisplay.unavailable(target, reading);
        } else {
            detail = "Select a target to track";
        }
        boolean barsFit = tracking() && end - labelX > 72;
        g.text(font, WayfinderDisplay.fit(font, detail, end - labelX - (barsFit ? 20 : 0)),
                labelX, statusY + 19, tracking() && !reading.resolved() ? WayfinderDisplay.AMBER : WayfinderDisplay.MUTED, false);
        if (barsFit) WayfinderDisplay.bars(g, end - 15, statusY + 28, reading.bars());

        if (hasSideRadar()) renderSideRadar(g, reading);
        g.fill(left, listTop() - 1, listRight(), footerY() - 2, 0xFF0A1118);
        if (showsInputBar() && inputBox.isFocused()) {
            g.outline(inputBox.getX() - 1, inputBox.getY() - 1, inputBox.getWidth() + 2, inputBox.getHeight() + 2,
                    WayfinderDisplay.CYAN);
        }
        int size = currentListSize();
        int visible = visibleRows();
        if (size > visible) {
            int trackX = listRight() - 5;
            g.fill(trackX, listTop(), listRight(), listTop() + visible * ROW_H - 2, 0xFF25343B);
            g.fill(trackX + 1, thumbTop(), listRight() - 1, thumbTop() + thumbHeight(), WayfinderDisplay.CYAN);
        } else if (size == 0) {
            String empty = switch (activeTab) {
                case ORES -> "No matching ores";
                case BIOMES -> "No matching biomes";
                case WAYPOINTS -> "No saved waypoints. Use Save Here to add one.";
                case DIMENSIONS -> "No destinations available";
            };
            int emptyW = listRight() - left - 14;
            var lines = font.split(Component.literal(empty), emptyW);
            int lineY = listTop() + 5;
            for (var line : lines) {
                g.text(font, line, left + (listRight() - left - font.width(line)) / 2, lineY,
                        WayfinderDisplay.MUTED, false);
                lineY += 10;
            }
        }
        g.fill(left, footerY() + 1, right, footerY() + 2, 0xFF354852);
        String counter = size == 0 ? "0" : (scrollOffset + 1) + "–" + Math.min(size, scrollOffset + visible) + " / " + size;
        g.text(font, WayfinderDisplay.fit(font, counter, setStartBtn.getX() - left - 4), left + 2, footerY() + 11,
                WayfinderDisplay.MUTED, false);
    }

    private String elevationText(WayfinderDisplay.Reading reading) {
        if (reading.deltaY() == 0) return "Level";
        return (reading.deltaY() > 0 ? "▲ " : "▼ ") + reading.elevation();
    }

    private void renderSideRadar(GuiGraphicsExtractor g, WayfinderDisplay.Reading reading) {
        int x = listRight() + 5;
        int y = top() + BODY_TOP;
        int w = innerRight() - x;
        int h = footerY() - y - 3;
        WayfinderDisplay.frame(g, x, y, w, h, 0xFF081A21, WayfinderDisplay.EDGE);
        g.text(font, "RADAR", x + 7, y + 5, WayfinderDisplay.CYAN, false);
        WayfinderDisplay.hatches(g, x + w - 22, y + 8, WayfinderDisplay.EDGE);
        int size = Math.min(80, h - 47) & ~1;
        int radarY = y + 15 + Math.max(0, (h - 47 - size) / 2);
        WayfinderDisplay.radar(g, x + (w - size) / 2, radarY, size, reading);
        int readoutY = y + h - 28;
        g.fill(x + 4, readoutY, x + w - 4, readoutY + 1, WayfinderDisplay.EDGE);
        g.text(font, "Range", x + 5, readoutY + 5, WayfinderDisplay.MUTED, false);
        g.text(font, "Height", x + 5, readoutY + 16, WayfinderDisplay.MUTED, false);
        String range = reading.resolved() ? reading.distance() + " m" : "—";
        String height = reading.resolved() ? reading.elevation() : "—";
        g.text(font, range, x + w - 5 - font.width(range), readoutY + 5, WayfinderDisplay.INK, false);
        g.text(font, height, x + w - 5 - font.width(height), readoutY + 16, WayfinderDisplay.INK, false);
    }

    private int trackHeight() {
        return visibleRows() * ROW_H - 2;
    }

    private int thumbHeight() {
        return Math.max(8, trackHeight() * visibleRows() / currentListSize());
    }

    private int thumbTop() {
        int travel = trackHeight() - thumbHeight();
        return listTop() + Math.round((float) scrollOffset * travel / (currentListSize() - visibleRows()));
    }

    private void dragThumb(double mouseY) {
        int max = currentListSize() - visibleRows();
        int travel = trackHeight() - thumbHeight();
        if (max <= 0 || travel <= 0) return;
        scrollOffset = Math.clamp(Math.round((mouseY - thumbGrab - listTop()) * max / travel), 0, max);
        refreshControlStates();
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == 0 && currentListSize() > visibleRows()
                && event.x() >= listRight() - 7 && event.x() < listRight()
                && event.y() >= listTop() && event.y() < listTop() + trackHeight()) {
            draggingScroll = true;
            thumbGrab = event.y() >= thumbTop() && event.y() < thumbTop() + thumbHeight()
                    ? event.y() - thumbTop() : thumbHeight() / 2.0;
            dragThumb(event.y());
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (draggingScroll && event.button() == 0) {
            dragThumb(event.y());
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (draggingScroll && event.button() == 0) {
            draggingScroll = false;
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int max = currentListSize() - visibleRows();
        if (max > 0 && scrollY != 0) {
            scrollOffset = Math.clamp(scrollOffset + (scrollY > 0 ? -1 : 1), 0, max);
            refreshControlStates();
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (this.inputBox != null && this.inputBox.isFocused()) {
            if (event.key() == GLFW.GLFW_KEY_ESCAPE) {
                this.onClose();
                return true;
            }
            if (this.inputBox.keyPressed(event)) {
                return true;
            }
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private record BiomeRow(
            boolean isCave,
            Identifier biomeId,
            String displayName,
            int x,
            int y,
            int z,
            int distance
    ) {
    }
}
