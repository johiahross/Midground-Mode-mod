package com.midground.midgroundmode.client;

import com.midground.midgroundmode.region.BiomeConstraint;
import com.midground.midgroundmode.region.MinecraftGeneratorBackend;
import com.midground.midgroundmode.region.PendingStartingRegion;
import com.midground.midgroundmode.region.StartingRegionPreferences;
import com.midground.midgroundmode.region.StartingRegionResult;
import com.midground.midgroundmode.region.StartingRegionSearchEngine;
import com.midground.midgroundmode.region.StartingRegionSpec;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationContext;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.OptionalLong;
import java.util.Set;

/**
 * Starting Region Designer screen embedded in Minecraft's world creation flow.
 * Allows selecting a required starting biome, required/preferred surrounding biomes with max
 * distances, running a non-blocking search against the actual modded Overworld ChunkGenerator,
 * inspecting distance results (or closest fallback match), and accepting or keeping standard creation.
 */
public class StartingRegionScreen extends Screen {
    private static final int[] SEED_BUDGET_OPTIONS = {200, 400, 800, 1500};
    private static final int[] SPAWN_RADIUS_OPTIONS = {1024, 1536, 2048};
    private static final int[] DEFAULT_DIST_STEP = {100, 250};

    private static final int BROWSER_ROW_H = 18;
    private static final int CONSTRAINT_ROW_H = 22;
    private static final int RESULT_ROW_H = 24;

    private final CreateWorldScreen parent;
    private final StartingRegionSearchEngine searchEngine = new StartingRegionSearchEngine();

    private final List<BiomeEntry> allBiomes = new ArrayList<>();
    private final List<BiomeEntry> filteredBiomes = new ArrayList<>();

    private Identifier startingBiome;
    private final List<BiomeConstraint> constraints = new ArrayList<>();
    private int maxSeeds;
    private int maxSearchSeconds;
    private int maxSpawnOffset;

    private boolean overworldScopeOnly = true;
    private int selectedBrowserIndex = -1;
    private int browserScroll = 0;
    private int constraintScroll = 0;
    private int resultScroll = 0;

    private boolean showResultsView = false;
    private volatile StartingRegionResult latestResult;
    private long searchBatchOffset = 0L;

    private EditBox searchBox;
    private Button scopeBtn;
    private Button setStartBtn;
    private Button addReqBtn;
    private Button addPrefBtn;
    private Button seedLimitBtn;
    private Button radiusLimitBtn;
    private Button cancelSearchBtn;
    private Button acceptBtn;
    private Button searchMoreBtn;
    private Button editSpecBtn;
    private Button searchFooterBtn;
    private Button clearAllBtn;

    public StartingRegionScreen(CreateWorldScreen parent) {
        super(Component.translatable("screen.midgroundmode.starting_region"));
        this.parent = parent;
        StartingRegionSpec loaded = StartingRegionPreferences.load();
        this.startingBiome = loaded.startingBiome();
        this.constraints.addAll(loaded.surroundingBiomes());
        this.maxSeeds = loaded.maxSeeds();
        this.maxSearchSeconds = loaded.maxSearchSeconds();
        this.maxSpawnOffset = loaded.maxSpawnOffset();
        this.latestResult = PendingStartingRegion.get();
        loadBiomesFromRegistry();
    }

    private void loadBiomesFromRegistry() {
        allBiomes.clear();
        WorldCreationContext ctx = parent.getUiState().getSettings();
        Registry<Biome> biomeRegistry = ctx.worldgenLoadContext().lookupOrThrow(Registries.BIOME);
        BiomeSource source = ctx.selectedDimensions().overworld().getBiomeSource();

        Set<Identifier> overworldIds = new HashSet<>();
        try {
            for (Holder<Biome> holder : source.possibleBiomes()) {
                holder.unwrapKey().ifPresent(k -> overworldIds.add(k.identifier()));
            }
        } catch (Exception ignored) {
        }

        biomeRegistry.listElements().forEach(ref -> {
            Identifier id = ref.key().identifier();
            boolean inOverworld = overworldIds.isEmpty() || overworldIds.contains(id);
            String displayName = resolveBiomeName(id);
            String modName = resolveModName(id.getNamespace());
            allBiomes.add(new BiomeEntry(id, displayName, modName, inOverworld));
        });

        allBiomes.sort(Comparator.comparing(BiomeEntry::displayName, String.CASE_INSENSITIVE_ORDER));
    }

    @Override
    protected void init() {
        String prevQuery = searchBox != null ? searchBox.getValue() : "";

        LayoutGeom g = geom();
        this.searchBox = new EditBox(this.font, g.leftX + 6, g.panelTop + 22, g.leftW - 12, 16,
                Component.translatable("screen.midgroundmode.search_biomes_hint"));
        this.searchBox.setMaxLength(64);
        this.searchBox.setHint(Component.translatable("screen.midgroundmode.search_biomes_hint")
                .withStyle(ChatFormatting.DARK_GRAY));
        this.searchBox.setValue(prevQuery);
        this.searchBox.setResponder(s -> {
            this.browserScroll = 0;
            this.selectedBrowserIndex = -1;
            rebuildFilteredBiomes();
        });
        this.addRenderableWidget(this.searchBox);

        this.scopeBtn = this.addRenderableWidget(Button.builder(scopeLabel(), btn -> {
            this.overworldScopeOnly = !this.overworldScopeOnly;
            this.browserScroll = 0;
            this.selectedBrowserIndex = -1;
            btn.setMessage(scopeLabel());
            rebuildFilteredBiomes();
        }).bounds(g.leftX + 6, g.panelTop + 42, g.leftW - 12, 18).tooltip(Tooltip.create(Component.literal(
                "Switch between all Overworld biomes and all installed biomes."
        ))).build());

        int actionY = g.panelBottom - 24;
        int thirdW = (g.leftW - 20) / 3;
        this.setStartBtn = this.addRenderableWidget(Button.builder(
                Component.literal("Set Start"),
                btn -> assignSelectedAsStart()
        ).bounds(g.leftX + 6, actionY, thirdW, 18).tooltip(Tooltip.create(Component.literal(
                "Set selected biome as your starting biome (or double-click)"
        ))).build());

        this.addReqBtn = this.addRenderableWidget(Button.builder(
                Component.literal("+ Req"),
                btn -> addSelectedConstraint(true)
        ).bounds(g.leftX + 10 + thirdW, actionY, thirdW, 18).tooltip(Tooltip.create(Component.literal(
                "Add selected biome as a REQUIRED nearby biome"
        ))).build());

        this.addPrefBtn = this.addRenderableWidget(Button.builder(
                Component.literal("+ Pref"),
                btn -> addSelectedConstraint(false)
        ).bounds(g.leftX + 14 + thirdW * 2, actionY, g.leftW - 20 - thirdW * 2, 18).tooltip(Tooltip.create(Component.literal(
                "Add selected biome as a PREFERRED nearby biome"
        ))).build());

        // Right-panel setup buttons
        int cfgY = g.panelBottom - 24;
        int halfRight = (g.rightW - 16) / 2;
        this.seedLimitBtn = this.addRenderableWidget(Button.builder(seedLimitLabel(), btn -> {
            this.maxSeeds = nextOption(SEED_BUDGET_OPTIONS, this.maxSeeds);
            btn.setMessage(seedLimitLabel());
            savePreferences();
        }).bounds(g.rightX + 6, cfgY, halfRight, 18).tooltip(Tooltip.create(Component.literal(
                "Maximum number of seeds to scan per search."
        ))).build());

        this.radiusLimitBtn = this.addRenderableWidget(Button.builder(radiusLimitLabel(), btn -> {
            this.maxSpawnOffset = nextOption(SPAWN_RADIUS_OPTIONS, this.maxSpawnOffset);
            btn.setMessage(radiusLimitLabel());
            savePreferences();
        }).bounds(g.rightX + 10 + halfRight, cfgY, g.rightW - 16 - halfRight, 18).tooltip(Tooltip.create(Component.literal(
                "Maximum distance from world origin to look for your starting biome."
        ))).build());

        // Right-panel search & results buttons
        this.cancelSearchBtn = this.addRenderableWidget(Button.builder(
                Component.literal("Cancel"),
                btn -> searchEngine.cancel()
        ).bounds(g.rightX + g.rightW - 74, g.panelTop + 26, 66, 18).tooltip(Tooltip.create(Component.literal(
                "Stop the active seed search"
        ))).build());

        int resFooterY = g.panelBottom - 24;
        int resAvail = g.rightW - 20;
        int editW = 42;
        int moreW = Math.min(72, Math.max(52, (resAvail - editW) / 2));
        int acceptW = Math.max(70, resAvail - editW - moreW);

        this.acceptBtn = this.addRenderableWidget(Button.builder(
                Component.literal("Accept"),
                btn -> acceptLatestResult()
        ).bounds(g.rightX + 6, resFooterY, acceptW, 18).build());

        this.searchMoreBtn = this.addRenderableWidget(Button.builder(
                Component.literal("More"),
                btn -> beginSearch(false)
        ).bounds(g.rightX + 10 + acceptW, resFooterY, moreW, 18).tooltip(Tooltip.create(Component.literal(
                "Search additional seeds"
        ))).build());

        this.editSpecBtn = this.addRenderableWidget(Button.builder(
                Component.literal("Edit"),
                btn -> {
                    searchEngine.cancel();
                    showResultsView = false;
                    updateControlVisibility();
                }
        ).bounds(g.rightX + 14 + acceptW + moreW, resFooterY, editW, 18).build());

        // Screen footer buttons (80 + 6 + 92 + 6 + 108 = 292px): Back | Clear All | Select
        int footY = this.height - 26;
        int footX = this.width / 2 - 146;
        this.addRenderableWidget(Button.builder(
                Component.literal("Back"),
                btn -> this.onClose()
        ).bounds(footX, footY, 80, 20).build());

        this.clearAllBtn = this.addRenderableWidget(Button.builder(
                Component.literal("Clear All"),
                btn -> {
                    searchEngine.cancel();
                    this.startingBiome = null;
                    this.constraints.clear();
                    this.constraintScroll = 0;
                    this.latestResult = null;
                    this.showResultsView = false;
                    PendingStartingRegion.clear();
                    WorldCreationUiState ui = parent.getUiState();
                    if (ui.getSeed() != null && !ui.getSeed().isBlank()) {
                        ui.setSeed("");
                    }
                    savePreferences();
                    updateControlVisibility();
                }
        ).bounds(footX + 86, footY, 92, 20).tooltip(Tooltip.create(Component.literal(
                "Clear starting biome, nearby biomes, and any accepted seed"
        ))).build());

        this.searchFooterBtn = this.addRenderableWidget(Button.builder(
                Component.literal("Select").withStyle(ChatFormatting.AQUA),
                btn -> beginSearch(true)
        ).bounds(footX + 184, footY, 108, 20).tooltip(Tooltip.create(Component.literal(
                "Find a world seed matching your biome choices"
        ))).build());

        rebuildFilteredBiomes();
        updateControlVisibility();
    }

    @Override
    public void tick() {
        super.tick();
        if (showResultsView) {
            StartingRegionSearchEngine.SearchProgress prog = searchEngine.getProgress();
            if (!prog.running() && prog.bestSoFar() != null && latestResult != prog.bestSoFar()) {
                latestResult = prog.bestSoFar();
            }
            updateControlVisibility();
        }
    }

    @Override
    public void onClose() {
        searchEngine.cancel();
        savePreferences();
        Minecraft.getInstance().setScreen(parent);
    }

    @Override
    public void removed() {
        searchEngine.cancel();
        super.removed();
    }

    private StartingRegionSpec currentSpec() {
        return new StartingRegionSpec(startingBiome, constraints, maxSeeds, maxSearchSeconds, maxSpawnOffset);
    }

    private void savePreferences() {
        StartingRegionPreferences.save(currentSpec());
    }

    private void beginSearch(boolean tryCurrentSeedFirst) {
        StartingRegionSpec spec = currentSpec();
        if (!spec.hasAnyRequirement()) {
            return;
        }
        savePreferences();
        this.showResultsView = true;
        this.resultScroll = 0;
        this.latestResult = null;
        this.searchBatchOffset++;

        OptionalLong initialSeed = OptionalLong.empty();
        if (tryCurrentSeedFirst) {
            String rawSeed = parent.getUiState().getSeed();
            if (rawSeed != null && !rawSeed.isBlank()) {
                initialSeed = WorldOptions.parseSeed(rawSeed);
            }
        }

        MinecraftGeneratorBackend backend = new MinecraftGeneratorBackend(parent.getUiState().getSettings());
        searchEngine.startSearch(backend, spec, initialSeed, res -> this.latestResult = res);
        updateControlVisibility();
    }

    private void acceptLatestResult() {
        StartingRegionResult res = this.latestResult;
        if (res == null) {
            return;
        }
        savePreferences();
        PendingStartingRegion.set(res);
        parent.getUiState().setSeed(Long.toString(res.seed()));
        Minecraft.getInstance().setScreen(parent);
    }

    private void assignSelectedAsStart() {
        BiomeEntry sel = getSelectedBrowserEntry();
        if (sel != null) {
            this.startingBiome = sel.id();
            savePreferences();
            updateControlVisibility();
        }
    }

    private void addSelectedConstraint(boolean required) {
        BiomeEntry sel = getSelectedBrowserEntry();
        if (sel == null) {
            return;
        }
        for (int i = 0; i < constraints.size(); i++) {
            BiomeConstraint c = constraints.get(i);
            if (c.biomeId().equals(sel.id())) {
                constraints.set(i, c.withRequired(required));
                savePreferences();
                updateControlVisibility();
                return;
            }
        }
        if (constraints.size() < 12) {
            constraints.add(new BiomeConstraint(sel.id(), 600, required));
            savePreferences();
            updateControlVisibility();
        }
    }

    private BiomeEntry getSelectedBrowserEntry() {
        if (selectedBrowserIndex >= 0 && selectedBrowserIndex < filteredBiomes.size()) {
            return filteredBiomes.get(selectedBrowserIndex);
        }
        return null;
    }

    private void rebuildFilteredBiomes() {
        filteredBiomes.clear();
        String query = searchBox != null ? searchBox.getValue().trim().toLowerCase(Locale.ROOT) : "";
        for (BiomeEntry entry : allBiomes) {
            if (overworldScopeOnly && !entry.inOverworld()) {
                continue;
            }
            if (query.isEmpty()
                    || entry.displayName().toLowerCase(Locale.ROOT).contains(query)
                    || entry.id().toString().toLowerCase(Locale.ROOT).contains(query)
                    || entry.modName().toLowerCase(Locale.ROOT).contains(query)) {
                filteredBiomes.add(entry);
            }
        }
        int maxScroll = maxBrowserScroll();
        browserScroll = Math.max(0, Math.min(browserScroll, maxScroll));
    }

    private void updateControlVisibility() {
        boolean running = searchEngine.isRunning();
        boolean hasSelection = getSelectedBrowserEntry() != null;

        setStartBtn.active = !running && hasSelection;
        addReqBtn.active = !running && hasSelection && constraints.size() < 12;
        addPrefBtn.active = !running && hasSelection && constraints.size() < 12;
        searchFooterBtn.active = !running && currentSpec().hasAnyRequirement();
        boolean hasAnythingToClear = startingBiome != null || !constraints.isEmpty() || PendingStartingRegion.get() != null;
        clearAllBtn.active = !running && hasAnythingToClear;

        seedLimitBtn.visible = !showResultsView;
        radiusLimitBtn.visible = !showResultsView;

        cancelSearchBtn.visible = showResultsView && running;
        cancelSearchBtn.active = running;

        StartingRegionResult shown = latestResult != null ? latestResult : searchEngine.getProgress().bestSoFar();
        boolean hasResultToAccept = showResultsView && !running && shown != null;
        acceptBtn.visible = showResultsView;
        acceptBtn.active = hasResultToAccept;
        if (shown != null && !shown.allRequiredMet()) {
            acceptBtn.setMessage(Component.literal("Use Closest").withStyle(ChatFormatting.YELLOW));
        } else {
            acceptBtn.setMessage(Component.literal("Accept").withStyle(ChatFormatting.GREEN));
        }

        searchMoreBtn.visible = showResultsView;
        searchMoreBtn.active = !running && currentSpec().hasAnyRequirement();

        editSpecBtn.visible = showResultsView;
        editSpecBtn.active = true;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        this.extractTransparentBackground(graphics);
        LayoutGeom g = geom();
        // Left & Right panels
        graphics.fill(g.leftX, g.panelTop, g.leftX + g.leftW, g.panelBottom, 0xD8151D26);
        graphics.outline(g.leftX, g.panelTop, g.leftW, g.panelBottom - g.panelTop, 0xFF3A7B88);

        graphics.fill(g.rightX, g.panelTop, g.rightX + g.rightW, g.panelBottom, 0xD8151D26);
        graphics.outline(g.rightX, g.panelTop, g.rightW, g.panelBottom - g.panelTop, 0xFF3A7B88);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        LayoutGeom g = geom();

        graphics.centeredText(this.font,
                Component.literal("Choose Starting Biome").withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD),
                this.width / 2, 10, 0xFFFFFFFF);
        graphics.centeredText(this.font,
                Component.literal(trimToWidth("Pick a starting biome and optional nearby biomes", this.width - 24))
                        .withStyle(ChatFormatting.GRAY),
                this.width / 2, 22, 0xFFAAAAAA);

        // Left Panel: Biome Browser
        graphics.text(this.font,
                "Biomes (" + filteredBiomes.size() + ")",
                g.leftX + 8, g.panelTop + 8, 0xFF88E8F0, false);

        int listTop = g.browserListTop();
        int listH = g.browserListBottom() - listTop;
        graphics.fill(g.leftX + 6, listTop, g.leftX + g.leftW - 6, g.browserListBottom(), 0x880B1016);
        int visibleBrowser = Math.max(1, listH / BROWSER_ROW_H);
        for (int i = 0; i < visibleBrowser; i++) {
            int idx = browserScroll + i;
            if (idx >= filteredBiomes.size()) break;
            BiomeEntry entry = filteredBiomes.get(idx);
            int ry = listTop + i * BROWSER_ROW_H;
            boolean selected = idx == selectedBrowserIndex;
            boolean hovered = mouseX >= g.leftX + 6 && mouseX < g.leftX + g.leftW - 6 && mouseY >= ry && mouseY < ry + BROWSER_ROW_H;
            if (selected) {
                graphics.fill(g.leftX + 7, ry, g.leftX + g.leftW - 7, ry + BROWSER_ROW_H - 1, 0xAA255C6E);
            } else if (hovered) {
                graphics.fill(g.leftX + 7, ry, g.leftX + g.leftW - 7, ry + BROWSER_ROW_H - 1, 0x55223645);
            }
            String tag = trimToWidth(entry.modName(), Math.min(62, g.leftW / 3));
            int tagW = this.font.width(tag);
            String name = trimToWidth(entry.displayName(), Math.max(40, g.leftW - tagW - 26));
            graphics.text(this.font, name, g.leftX + 10, ry + 5, selected ? 0xFFFFFFFF : 0xFFE2ECF4, false);
            graphics.text(this.font, tag, g.leftX + g.leftW - 12 - tagW, ry + 5, 0xFF7D95AA, false);
        }

        // Right Panel
        if (!showResultsView) {
            renderSetupPanel(graphics, g, mouseX, mouseY);
        } else {
            renderResultsPanel(graphics, g);
        }
    }

    private void renderSetupPanel(GuiGraphicsExtractor graphics, LayoutGeom g, int mouseX, int mouseY) {
        graphics.text(this.font, "Starting Biome", g.rightX + 8, g.panelTop + 8, 0xFF88E8F0, false);
        int startBoxY = g.panelTop + 21;
        graphics.fill(g.rightX + 6, startBoxY, g.rightX + g.rightW - 6, startBoxY + 24, 0xAA1F2B38);
        graphics.outline(g.rightX + 6, startBoxY, g.rightW - 12, 24, 0xFF4A90A4);

        if (startingBiome != null) {
            String startTitle = resolveBiomeName(startingBiome) + " (" + resolveModName(startingBiome.getNamespace()) + ")";
            graphics.text(this.font, trimToWidth(startTitle, g.rightW - 70), g.rightX + 12, startBoxY + 4, 0xFFFFFFFF, false);
            graphics.text(this.font, trimToWidth(startingBiome.toString(), g.rightW - 70), g.rightX + 12, startBoxY + 13, 0xFF8AA8BE, false);
            graphics.fill(g.rightX + g.rightW - 52, startBoxY + 4, g.rightX + g.rightW - 12, startBoxY + 20, 0xAA6A2B2B);
            graphics.centeredText(this.font, "Clear", g.rightX + g.rightW - 32, startBoxY + 8, 0xFFFFCCCC);
        } else {
            graphics.text(this.font, trimToWidth("Any biome (default)", g.rightW - 24),
                    g.rightX + 12, startBoxY + 8, 0xFFB0C0CE, false);
        }

        graphics.text(this.font,
                trimToWidth("Nearby Biomes (" + constraints.size() + "/12)", g.rightW - 16),
                g.rightX + 8, g.panelTop + 52, 0xFF88E8F0, false);

        int cTop = g.constraintListTop();
        int cBot = g.constraintListBottom();
        graphics.fill(g.rightX + 6, cTop, g.rightX + g.rightW - 6, cBot, 0x880B1016);
        int maxRows = Math.max(1, (cBot - cTop) / CONSTRAINT_ROW_H);

        if (constraints.isEmpty()) {
            graphics.centeredText(this.font,
                    trimToWidth("Pick a biome on the left,", g.rightW - 20),
                    g.rightX + g.rightW / 2, cTop + 20, 0xFF7D90A0);
            graphics.centeredText(this.font,
                    trimToWidth("then click Set Start, + Req, or + Pref.", g.rightW - 20),
                    g.rightX + g.rightW / 2, cTop + 32, 0xFF7D90A0);
            return;
        }

        for (int i = 0; i < maxRows; i++) {
            int idx = constraintScroll + i;
            if (idx >= constraints.size()) break;
            BiomeConstraint c = constraints.get(idx);
            int ry = cTop + i * CONSTRAINT_ROW_H;
            graphics.fill(g.rightX + 8, ry + 1, g.rightX + g.rightW - 8, ry + CONSTRAINT_ROW_H - 1, 0xAA1C2733);

            // REQ / PREF pill
            int badgeX = g.rightX + 11;
            int badgeColor = c.required() ? 0xFFB84D22 : 0xFF237586;
            graphics.fill(badgeX, ry + 3, badgeX + 34, ry + 18, badgeColor);
            graphics.centeredText(this.font, c.required() ? "REQ" : "PREF", badgeX + 17, ry + 7, 0xFFFFFFFF);

            // -, distance, +, remove X (compute right-side bounds first so biome name never overlaps)
            int rightEdge = g.rightX + g.rightW - 10;
            int xBtn = rightEdge - 16;
            int plusBtn = xBtn - 18;
            int distCenter = plusBtn - 24;
            int minusBtn = distCenter - 38;

            String bName = trimToWidth(resolveBiomeName(c.biomeId()), Math.max(36, minusBtn - (badgeX + 40) - 4));
            graphics.text(this.font, bName, badgeX + 40, ry + 7, 0xFFFFFFFF, false);

            graphics.fill(minusBtn, ry + 3, minusBtn + 14, ry + 18, 0xFF2D3C4E);
            graphics.centeredText(this.font, "-", minusBtn + 7, ry + 7, 0xFFFFFFFF);
            graphics.centeredText(this.font, c.maxDistance() + "m", distCenter, ry + 7, 0xFFBEEAF5);
            graphics.fill(plusBtn, ry + 3, plusBtn + 14, ry + 18, 0xFF2D3C4E);
            graphics.centeredText(this.font, "+", plusBtn + 7, ry + 7, 0xFFFFFFFF);
            graphics.fill(xBtn, ry + 3, xBtn + 14, ry + 18, 0xFF6B2A2A);
            graphics.centeredText(this.font, "x", xBtn + 7, ry + 7, 0xFFFFDDDD);
        }
    }

    private void renderResultsPanel(GuiGraphicsExtractor graphics, LayoutGeom g) {
        StartingRegionSearchEngine.SearchProgress prog = searchEngine.getProgress();
        StartingRegionResult res = latestResult != null ? latestResult : prog.bestSoFar();

        graphics.text(this.font, "Search Results", g.rightX + 8, g.panelTop + 8, 0xFF88E8F0, false);

        // Progress Bar
        int barX = g.rightX + 8;
        int barY = g.panelTop + 26;
        int barW = prog.running() ? g.rightW - 88 : g.rightW - 16;
        graphics.fill(barX, barY, barX + barW, barY + 14, 0xFF0A1118);
        graphics.outline(barX, barY, barW, 14, 0xFF3E7080);
        float frac = prog.maxSeeds() > 0 ? Math.min(1.0F, prog.seedsSearched() / (float) prog.maxSeeds()) : 0.0F;
        if (!prog.running() && res != null && res.exactMatch()) {
            frac = 1.0F;
        }
        int fillW = Math.round((barW - 2) * frac);
        if (fillW > 0) {
            int barCol = (res != null && res.allRequiredMet()) ? 0xFF2BA874 : 0xFF2A7FA8;
            graphics.fill(barX + 1, barY + 1, barX + 1 + fillW, barY + 13, barCol);
        }
        String statTxt = prog.seedsSearched() + "/" + prog.maxSeeds() + " seeds ("
                + String.format(Locale.ROOT, "%.1fs", prog.elapsedMillis() / 1000.0) + ")";
        graphics.centeredText(this.font, trimToWidth(statTxt, Math.max(40, barW - 8)), barX + barW / 2, barY + 3, 0xFFFFFFFF);

        // Banner
        int banY = g.panelTop + 46;
        if (res == null) {
            String waitMsg = prog.statusMessage().isBlank() ? "No matching seed evaluated yet." : prog.statusMessage();
            graphics.fill(g.rightX + 6, banY, g.rightX + g.rightW - 6, banY + 30, 0xAA2A2018);
            graphics.centeredText(this.font, trimToWidth(waitMsg, g.rightW - 20), g.rightX + g.rightW / 2, banY + 11, 0xFFFFDD99);
            return;
        }

        int banBg;
        int banBorder;
        String headline;
        if (res.allGoalsMet()) {
            banBg = 0xAA163826;
            banBorder = 0xFF45D08A;
            headline = "EXACT REGION MATCH — Seed: " + res.seed();
        } else if (res.allRequiredMet()) {
            banBg = 0xAA1B3338;
            banBorder = 0xFF55C8DE;
            headline = "ALL REQUIRED MET (Closest) — Seed: " + res.seed();
        } else {
            banBg = 0xAA472A12;
            banBorder = 0xFFE69D38;
            headline = (prog.running() ? "BEST SO FAR" : "NO FULL MATCH — CLOSEST SEED") + ": " + res.seed();
        }
        graphics.fill(g.rightX + 6, banY, g.rightX + g.rightW - 6, banY + 30, banBg);
        graphics.outline(g.rightX + 6, banY, g.rightW - 12, 30, banBorder);
        graphics.text(this.font, trimToWidth(headline, g.rightW - 20), g.rightX + 11, banY + 4, 0xFFFFFFFF, false);
        String subLine = String.format("Spawn: X=%d, Z=%d | Req: %d/%d | Pref: %d/%d",
                res.spawnX(), res.spawnZ(),
                res.requiredMet(), res.requiredTotal(),
                res.preferredMet(), res.preferredTotal());
        graphics.text(this.font, trimToWidth(subLine, g.rightW - 20), g.rightX + 11, banY + 16, 0xFFD0E4F0, false);

        // Per-biome distance rows
        int rTop = g.panelTop + 82;
        int rBot = g.panelBottom - 30;
        graphics.fill(g.rightX + 6, rTop, g.rightX + g.rightW - 6, rBot, 0x880B1016);

        List<ResultLine> lines = buildResultLines(res);
        int maxRows = Math.max(1, (rBot - rTop) / RESULT_ROW_H);
        resultScroll = Math.max(0, Math.min(resultScroll, Math.max(0, lines.size() - maxRows)));
        for (int i = 0; i < maxRows; i++) {
            int idx = resultScroll + i;
            if (idx >= lines.size()) break;
            ResultLine line = lines.get(idx);
            int ry = rTop + i * RESULT_ROW_H;
            graphics.fill(g.rightX + 8, ry + 1, g.rightX + g.rightW - 8, ry + RESULT_ROW_H - 1, 0x881B2430);
            graphics.text(this.font, trimToWidth(line.title(), g.rightW - 22), g.rightX + 12, ry + 3, line.titleColor(), false);
            graphics.text(this.font, trimToWidth(line.detail(), g.rightW - 22), g.rightX + 12, ry + 13, line.detailColor(), false);
        }
    }

    private List<ResultLine> buildResultLines(StartingRegionResult res) {
        List<ResultLine> lines = new ArrayList<>();
        if (res.startingBiome() != null) {
            String sName = resolveBiomeName(res.startingBiome());
            if (res.startingBiomeMatched()) {
                lines.add(new ResultLine(
                        "[START|REQ] " + sName, 0xFF77FFAA,
                        "Spawn lands inside biome (" + res.startingBiomeDistance() + "m from natural world origin)", 0xFFAADCC0
                ));
            } else {
                lines.add(new ResultLine(
                        "[START|REQ] " + sName + " — NOT FOUND AT SPAWN", 0xFFFF7766,
                        "Requirement unmet within spawn radius (" + maxSpawnOffset + "m)", 0xFFEEAA99
                ));
            }
        }
        for (StartingRegionResult.BiomeMatch m : res.surroundingMatches()) {
            String tag = m.required() ? "REQ" : "PREF";
            String bName = resolveBiomeName(m.biomeId());
            if (!m.found()) {
                lines.add(new ResultLine(
                        "[" + tag + "] " + bName + " — NOT FOUND", m.required() ? 0xFFFF7766 : 0xFFFFCC66,
                        "Not sampled within scan range (max wanted: " + m.maxDistance() + "m)", 0xFFB8C4CE
                ));
            } else if (m.satisfied()) {
                lines.add(new ResultLine(
                        "[" + tag + "] " + bName + " — OK", 0xFF77FFAA,
                        m.distanceBlocks() + "m " + m.direction() + " (<= " + m.maxDistance() + "m) @ X=" + m.foundX() + ", Z=" + m.foundZ(),
                        0xFFB8E8D0
                ));
            } else {
                lines.add(new ResultLine(
                        "[" + tag + "] " + bName + " — TOO FAR", m.required() ? 0xFFFF9955 : 0xFFFFD866,
                        m.distanceBlocks() + "m " + m.direction() + " (wanted <= " + m.maxDistance() + "m)", 0xFFE8C8A0
                ));
            }
        }
        return lines;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (this.searchBox != null && this.searchBox.mouseClicked(event, doubleClick)) {
            this.searchBox.setFocused(true);
            return true;
        }
        if (event.button() == 0) {
            LayoutGeom g = geom();
            double mx = event.x();
            double my = event.y();

            // Left Biome Browser clicks
            if (mx >= g.leftX + 6 && mx < g.leftX + g.leftW - 6
                    && my >= g.browserListTop() && my < g.browserListBottom()) {
                int rel = (int) (my - g.browserListTop()) / BROWSER_ROW_H;
                int idx = browserScroll + rel;
                if (idx >= 0 && idx < filteredBiomes.size()) {
                    this.selectedBrowserIndex = idx;
                    if (doubleClick) {
                        assignSelectedAsStart();
                    }
                    updateControlVisibility();
                    return true;
                }
            }

            if (!showResultsView) {
                // Clear starting biome
                int startBoxY = g.panelTop + 21;
                if (startingBiome != null
                        && mx >= g.rightX + g.rightW - 52 && mx <= g.rightX + g.rightW - 12
                        && my >= startBoxY + 4 && my <= startBoxY + 20) {
                    startingBiome = null;
                    savePreferences();
                    updateControlVisibility();
                    return true;
                }

                // Surrounding constraints row actions
                int cTop = g.constraintListTop();
                int cBot = g.constraintListBottom();
                if (mx >= g.rightX + 8 && mx <= g.rightX + g.rightW - 8 && my >= cTop && my < cBot) {
                    int rel = (int) (my - cTop) / CONSTRAINT_ROW_H;
                    int idx = constraintScroll + rel;
                    int ry = cTop + rel * CONSTRAINT_ROW_H;
                    if (idx >= 0 && idx < constraints.size() && my >= ry + 2 && my <= ry + 19) {
                        BiomeConstraint c = constraints.get(idx);
                        boolean shift = (event.modifiers() & GLFW.GLFW_MOD_SHIFT) != 0;
                        int delta = shift ? DEFAULT_DIST_STEP[1] : DEFAULT_DIST_STEP[0];

                        int badgeX = g.rightX + 11;
                        int rightEdge = g.rightX + g.rightW - 10;
                        int xBtn = rightEdge - 16;
                        int plusBtn = xBtn - 18;
                        int minusBtn = (plusBtn - 24) - 38;

                        if (mx >= badgeX && mx <= badgeX + 34) {
                            constraints.set(idx, c.withRequired(!c.required()));
                            savePreferences();
                            return true;
                        }
                        if (mx >= minusBtn && mx <= minusBtn + 14) {
                            constraints.set(idx, c.withMaxDistance(c.maxDistance() - delta));
                            savePreferences();
                            return true;
                        }
                        if (mx >= plusBtn && mx <= plusBtn + 14) {
                            constraints.set(idx, c.withMaxDistance(c.maxDistance() + delta));
                            savePreferences();
                            return true;
                        }
                        if (mx >= xBtn && mx <= xBtn + 14) {
                            constraints.remove(idx);
                            constraintScroll = Math.max(0, Math.min(constraintScroll, maxConstraintScroll(g)));
                            savePreferences();
                            updateControlVisibility();
                            return true;
                        }
                    }
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        LayoutGeom g = geom();
        int delta = scrollY > 0 ? -1 : 1;
        if (mouseX >= g.leftX && mouseX <= g.leftX + g.leftW) {
            browserScroll = Math.max(0, Math.min(browserScroll + delta, maxBrowserScroll()));
            return true;
        }
        if (mouseX >= g.rightX && mouseX <= g.rightX + g.rightW) {
            if (!showResultsView) {
                constraintScroll = Math.max(0, Math.min(constraintScroll + delta, maxConstraintScroll(g)));
            } else {
                resultScroll = Math.max(0, resultScroll + delta);
            }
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
        return super.keyPressed(event);
    }

    private int maxBrowserScroll() {
        LayoutGeom g = geom();
        int vis = Math.max(1, (g.browserListBottom() - g.browserListTop()) / BROWSER_ROW_H);
        return Math.max(0, filteredBiomes.size() - vis);
    }

    private int maxConstraintScroll(LayoutGeom g) {
        int vis = Math.max(1, (g.constraintListBottom() - g.constraintListTop()) / CONSTRAINT_ROW_H);
        return Math.max(0, constraints.size() - vis);
    }

    private Component scopeLabel() {
        return Component.literal(overworldScopeOnly ? "Show: Overworld" : "Show: All Biomes");
    }

    private Component seedLimitLabel() {
        return Component.literal("Seeds: " + maxSeeds);
    }

    private Component radiusLimitLabel() {
        return Component.literal("Radius: " + maxSpawnOffset + "m");
    }

    private static int nextOption(int[] options, int current) {
        for (int i = 0; i < options.length; i++) {
            if (options[i] == current) {
                return options[(i + 1) % options.length];
            }
        }
        return options[0];
    }

    private String resolveBiomeName(Identifier id) {
        String key = "biome." + id.getNamespace() + "." + id.getPath();
        String translated = Component.translatable(key).getString();
        if (!translated.equals(key)) {
            return translated;
        }
        String[] parts = id.getPath().split("_");
        StringBuilder sb = new StringBuilder();
        for (String part : parts) {
            if (part.isEmpty()) continue;
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
        }
        return sb.toString();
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

    private String trimToWidth(String text, int maxPx) {
        if (maxPx <= 10 || this.font.width(text) <= maxPx) {
            return text;
        }
        String ellipsis = "...";
        int target = Math.max(8, maxPx - this.font.width(ellipsis));
        String cut = this.font.plainSubstrByWidth(text, target);
        return cut + ellipsis;
    }

    private LayoutGeom geom() {
        int margin = 14;
        int totalW = Math.min(620, this.width - margin * 2);
        int startX = (this.width - totalW) / 2;
        int leftW = Math.max(190, (int) (totalW * 0.43));
        int gap = 8;
        int rightW = totalW - leftW - gap;
        int panelTop = 36;
        int panelBottom = this.height - 34;
        return new LayoutGeom(startX, leftW, startX + leftW + gap, rightW, panelTop, panelBottom);
    }

    private record LayoutGeom(int leftX, int leftW, int rightX, int rightW, int panelTop, int panelBottom) {
        int browserListTop() {
            return panelTop + 64;
        }

        int browserListBottom() {
            return panelBottom - 28;
        }

        int constraintListTop() {
            return panelTop + 64;
        }

        int constraintListBottom() {
            return panelBottom - 28;
        }
    }

    private record BiomeEntry(Identifier id, String displayName, String modName, boolean inOverworld) {
    }

    private record ResultLine(String title, int titleColor, String detail, int detailColor) {
    }
}
