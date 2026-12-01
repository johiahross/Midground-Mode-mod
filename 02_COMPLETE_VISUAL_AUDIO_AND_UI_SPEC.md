# Midground Mode `v1.3.20` — Complete Visual, 3D Device, Audio & UI Specification

Exact technical breakdown extracted from the live `midgroundmode` codebase (`Minecraft 26.1.2` / `NeoForge 26.1.2.130`).

---

## 1. Shared Design System & Color Palette

All UI panels and devices share the same retro-futuristic hardware language:

| Token | Code Reference | ARGB Hex | RGB / Usage |
|---|---|---|---|
| `CYAN` | `WayfinderDisplay.CYAN` | `#FF65F1EE` | Active borders, titles, top/bottom highlight stripes, selected tab indicator, active signal bars, radar rings |
| `EDGE` | `WayfinderDisplay.EDGE` | `#FF267882` | Inner sub-panel outlines, HUD/status frames, dial rim contrast |
| `IRON` | `WayfinderDisplay.IRON` | `#FF596B73` | Brushed iron trim highlights |
| `AMBER` | `WayfinderDisplay.AMBER` | `#FFF4BF62` | Warning states, `Set Start Here` accent, top-right diagonal hatches, centered target dot |
| `INK` | `WayfinderDisplay.INK` | `#FFECF4F5` | Primary bright text labels, range/height values |
| `MUTED` | `WayfinderDisplay.MUTED` | `#FFA2B9C1` | Subtitles, search hints, inactive counts, `Range`/`Height` labels |
| `BG_MAIN` | `WayfinderScreen` / `BlueprintCatalogScreen` | `#F5121B23` / `#FF131D25` | Main container graphite dark metal fill |
| `BG_WELL` | List & Inventory wells | `#FF0A1118` / `#FF0D171F` | Recessed dark display/grid wells |
| `BG_STATUS` | Wayfinder top status & radar box | `#FF071A22` / `#FF081A21` | Deep teal-black CRT display well |
| `HUD_BG` | `WayfinderHudOverlay` | `#DB09171E` | Translucent dark cyan-tinted HUD backdrop |
| `ROW_SELECTED` | `MidgroundPanelButton` | `#FF123A42` | Tracked target row fill (+ `2px` `CYAN` bar on left) |
| `ROW_HOVER` | `MidgroundPanelButton` | `#FF22333B` | Hovered row fill |
| `ROW_IDLE` | `MidgroundPanelButton` | `#FF151E26` | Unselected row fill |
| `SLOT_FACE` / `SLOT_EDGE` | `BlueprintCatalogScreen` | `#FF17232C` / `#FF344852` | Inventory & catalog slot wells |
| `TRASH_FACE` / `TRASH_EDGE` | `BlueprintCatalogScreen` | `#FF352427` / `#FFC77D70` | Trash slot background & coral-red icon/border |
| `SCANNER_GREEN` | `ScannerHandler.DISCOVERY_DUST` | `#FF81FF32` | Full-bright Matter Scanner cube graphic & discovery dust particles |

### Procedural Panel Primitives (`WayfinderDisplay.java`)
1. **Stepped-Corner Frame (`frame(g, x, y, w, h, face, edge)`):**
   - Draws a `3px` diagonal chamfer on all 4 corners (top/bottom edges inset by `3px`, 2 stepped `1×1` diagonal pixels per corner) so surrounding Minecraft terrain stays visible cleanly outside the clipped metal silhouette.
2. **Diagonal Vent Hatches (`hatches(g, x, y, color)`):**
   - Draws 3 slanted `3×3` vents spaced every `5px` horizontally (top bar `[+2..+5]`, middle `[+1..+4]`, bottom `[+0..+3]`). Used symmetrically (`CYAN` on top-left, `AMBER` on top-right) in the Wayfinder header and Blueprint Catalog header.
3. **5-Bar Signal Strength Meter (`bars(g, x, baseline, count)`):**
   - 5 vertical bars, `2px` wide, `1px` gap (`3px` stride), heights `2px, 4px, 6px, 8px, 10px` growing upward from `baseline`.
   - Lit color: `CYAN` (`#FF65F1EE`); Unlit color: `#FF2C424B`.
   - Distance thresholds (`Reading.bars()`):
     - Not resolved: `0` bars
     - `<= 8m`: `5` bars
     - `<= 32m`: `4` bars
     - `<= 96m`: `3` bars
     - `<= 256m`: `2` bars
     - `> 256m`: `1` bar

---

## 2. Matter Scanner (`midgroundmode:scanner_pick`)

### Gameplay & Interaction (`MatterScannerItem.java`, `ScannerHandler.java`, `MinecraftScannerInputMixin.java`)
- **Registry ID preserved for world compatibility:** `midgroundmode:scanner_pick`, Display Name: `"Matter Scanner"`.
- **Non-destructive tool:** `stacksTo(1)`, **no** tool mining speed/tier, **no** attack damage, **no** durability bar (`setDamageValue(0)`).
- **Input:** Client `InputEvent.InteractionKeyMappingTriggered` (`ClientDeviceVisuals.onAttack` at `HIGHEST` priority) intercepts left-click attack while holding `Matter Scanner` in main hand, calls `event.setSwingHand(false)` and `event.setCanceled(true)` (so vanilla swing & block-breaking never occur), and sends `ScanBlockPayload(blockPos, hitPoint)` to the server.
- **Server validation:** Verifies player is alive, not Spectator, world has Midground Mode enabled, block is within world border & reach (`blockInteractionRange + 0.05`), and raycast reaches the target block. Ignores overlapping scan requests while `ACTIVE.containsKey(player)` is true.
- **Multiplayer sync:** Broadcasts `ScannerAnimationPayload(playerId, age)` to all tracking players and self (plus `PlayerEvent.StartTracking` for late observers), and cancels cleanly (`ScannerAnimationPayload.CANCELLED`) if the player swaps off the item or dies mid-scan.

### 3D Model Architecture & Animation (`items/scanner_pick.json`, `models/item/devices/scanner_*.json`)
- **Inventory / GUI / Ground (`scanner_pick.png`, `16×16`):** Closed rectangular tricorder isometric sprite with graphite shell, brushed iron collar, green + amber front LEDs.
- **Held First-Person & Third-Person (`minecraft:composite`):**
  1. `scanner_base.json`: Rectangular graphite lower chassis (`[2.34, 4.55, 2.82]` to `[13.66, 6.3, 13.62]`), brushed iron side bumpers, keypad deck with tactile dark keys, green button (`shade: false, light_emission: 15`), and amber key (`shade: false, light_emission: 15`).
  2. `device_grip` (`DeviceGripRenderer.java`, First-Person only): Attaches the live player skin's forearm (`renderRightHand` / `renderLeftHand`) directly to the base housing at `[0.5 ± 0.21, 0.21, 0.68]` rotated along `(-0.45 * side, 0.43, -0.75)` so extending the scanner extends the player's arm smoothly together.
  3. `scanner_lid.json`: Hinged upper clamshell lid with armored back plate, side rails, metal nose cap, **green status light** (`tip` & `inward`), and **amber status light** (`tip` & `inward`), both full-bright (`shade: false, light_emission: 15`).
  4. `scanner_screen.json` (**visible at frames `5–8`**): Full-bright phosphor screen (`[4.57, 6.815, 4.99]` to `[11.43, 6.815, 11.16]`, `shade: false, light_emission: 15`) showing the glowing green wireframe cube + 3 status readout bars from UV `[11.0, 2.125, 16.0, 5.875]` of `scanner_pick_hardware.png` (`128×128`).

### Animation Timeline & Audio Synchronization (`ScannerAnimation.java`)
Minecraft runs at `20 ticks/sec` (`50ms/tick`):
- **`OPEN_TICKS = 11` (`0.55s`):** Synced to `scanner_open` (`tricopen.wav` normalized `scanner_open.ogg`, `0.553s`).
  - Lid hinges smoothly open from Frame `0` (closed) through Frames `1..7` -> Frame `8` (fully open `~96°`), while the whole device translates forward/up toward camera (`[0, 0.00625, -0.02125]` -> `[0, 0.050, -0.170]`).
  - At `age = 0`, server plays `ModSounds.SCANNER_OPEN` (`matter_scanner_open`, vol `0.85`, pitch `1.0`).
- **Active Scan (`age` 11..54 ticks, `2.20s` duration):**
  - At `age == 11` (`OPEN_TICKS`), server plays `ModSounds.SCANNER_SCAN` (`matter_scanner_scan`, `tricscan1.wav` / `scanner_scan.ogg`, `2.213s`, vol `0.85`, pitch `1.0`).
  - Scanner holds at Frame `8` (lid fully open `~96°`, phosphor cube lit at `light_emission: 15`).
- **`DISCOVERY_TICK = 55` (`2.75s`):**
  - `finishScan()` evaluates `BuilderFilter.isEligibleToScan(item)` and `BlueprintManager.unlockWithCascadeDetailed(player, item)`.
  - On **new discovery**:
    - Action-bar message: `"Scanned: <Block> (+N Blueprints Unlocked!)"` or `"Scanned Ingredient: <Item> (saved for future building recipes!)"`
    - Sound: `minecraft:entity.experience_orb.pickup` (`vol 0.7`, `pitch 1.25`)
    - Particles: `24` `DustParticleOptions(0x81FF32, 0.9F)` spawned in a box (`0.49 × 0.46 × 0.49`) around the block center `(x+0.5, y+0.6, z+0.5)`.
- **Close Sequence (`age` 55..60 ticks, `0.25s`):**
  - Frames step `7 -> 0`, folding the lid shut and returning to idle hold pose at `TOTAL_TICKS = 60` (`3.00s`).

---

## 3. Midground Wayfinder Device (`midgroundmode:wayfinder_compass`)

### 3D Model Architecture (`items/wayfinder_compass.json`, `models/item/devices/wayfinder_*.json`)
- **Does NOT hinge or fold.** Always circular/faceted octagonal housing (`wayfinder_body.json`) in graphite with brushed iron bezels, amber side trim & 3 bottom amber LEDs (`light_emission: 15`), and 4 cyan perimeter cardinal/lamp accents (`light_emission: 15`), textured from `wayfinder_compass_hardware.png` (`128×128`).
- **Inventory / GUI / Ground (`wayfinder_compass.png`, `16×16`):** Circular pixel icon matching the octagonal ring, cyan accents, amber trim, and central arrow.
- **Held Display States (`wayfinder_frame` property in `ClientDeviceVisuals.java`):**
  - `0` — **Idle:** `wayfinder_idle.json` -> `wayfinder_compass_display_idle.png` (`64×64`, 3 horizontal cyan bars). Shown when no target is tracked and UI isn't opening.
  - `1` — **Power-On (`age` 2..6 ticks, `0.25s`):** `wayfinder_startup.json` -> `wayfinder_compass_display_startup.png` (`64×64`, glowing cyan activation ring). Triggered by `wakeWayfinder()` when opening the Wayfinder UI (`OpenWayfinderPayload`), paired once with `ModSounds.WAYFINDER_ACTIVATE` (`wayfinder_activate.ogg` / `scrdisplay1.wav`, UI pitch `0.85F`, vol `1.0F`).
  - `2` — **Radar Standby / Cross-Dimension / Searching:** `wayfinder_radar.json` -> `wayfinder_compass_display_radar.png` (`64×64`, concentric cyan radar grid without directional arrow).
  - `3..34` — **Active Directional Tracking (32 discrete steps = `11.25°` per step):** Renders `wayfinder_radar.json` plus `wayfinder_needle.json` (`wayfinder_compass_needle.png`, `32×32`, `light_emission: 15`) rotated in-plane (`-11.25° * step`) to point toward `NavigationMath.relativeBearingDegrees(playerX, playerZ, playerYRot, targetX+0.5, targetZ+0.5)`.
- **First-Person Forearm (`DeviceGripRenderer.java`):** Anchored at `[0.5 ± 0.25, 0.19, 0.41]` so holding it in either mainhand or offhand frames the player's arm behind the lower rim.

---

## 4. Wayfinder Navigation Interface (`WayfinderScreen.java`)

- **Trigger:** Right-click `Midground Wayfinder` -> server builds `OpenWayfinderPayload` -> client plays `wayfinder_activate` (`0.85` pitch) + opens `WayfinderScreen`.
- **Dimensions:** `panelWidth = Math.min(490, width - 8)`, `panelHeight = Math.min(81 + 21 + 24*6 + 28, height - 8)` (= `274px` max when `INPUT_H` shown, `253px` on `Dimensions`).
- **Layout Zones (from `top` downward):**
  1. **Title Bar (`y + 0..20`):** Stepped cyan-bordered dark metal chassis (`0xF5121B23`), top iron accent bar (`y+2`), left `CYAN` hatches (`innerLeft+4, y+10`), centered `"Midground Wayfinder"` (`CYAN`), right `AMBER` hatches (`innerRight-18, y+10`).
  2. **Integrated Target Status Panel (`y + 21..55`, height `34px`):**
     - `30×30` left radar dial (`wayfinder_dial_small.png` + rotating arrow / 3 idle bars / centered square+amber dot).
     - `16×16` target item icon (representative ore block/item, `SPRUCE_SAPLING` for biome, `AMETHYST_CLUSTER` for Alex's Cave, `CYAN_BANNER` for waypoint, `RED_BED` for Starting Region).
     - Top line: `"Tracking: <Target>"` (`CYAN`) or `"Standby"` (`INK`).
     - Second line: `"<dist> m   ▲ +<Y> m"` / `"▼ -<Y> m"` / `"Level"` (or `"No vein nearby"` / `"In <dim>"` in `AMBER`), plus 5-bar signal strength meter on the right.
     - Right action button: `Stop Tracking` (`83×20`, coral accent `#FFA88E`) if tracking, OR `Travel to Starting Biome` (one-time per player when configured and not tracking).
  3. **4 Navigation Tabs (`y + 58`, height `19px`):**
     - `Ores` (icon `DIAMOND_PICKAXE`), `Biomes` (`SPRUCE_SAPLING`), `Waypoints` (`CYAN_BANNER`), `Dimensions` (`ENDER_PEARL`).
     - Active tab gets `#FF13434B` fill, `CYAN` outline + bottom `2px` `CYAN` underline (`selected = true`).
  4. **Search / Waypoint Bar (`y + 81`, height `17px`, hidden on `Dimensions`):**
     - Full width of list column (`listRight - innerLeft`), or shortened by `68px` on `Waypoints` to leave room for `Save Here` (`65×17`).
  5. **Scrollable Target List (`listTop .. footerY - 2`):**
     - Up to `6` visible rows, `24px` row height (`22px` clickable `MidgroundPanelButton` + `2px` gap).
     - Each row: `16×16` native icon (`x+5`), Title (`y+3`), Subtitle (`y+13`), pill action badge (`Track` / `Tracking` / `Travel` / `Here` / `Unlock`), plus optional secondary button (`TP` `29px` on Alex's Caves, `X` `22px` delete on Waypoints).
     - Tracked target row highlights with `#FF123A42` fill, `2px` left `CYAN` strip, and `"Tracking"` badge.
     - Draggable `6px`-wide cyan scrollbar thumb (`listRight - 5`).
  6. **Right-Side Radar Preview Panel (`hasSideRadar()` when `panelWidth >= 416 && panelHeight >= 202`, width `101px`):**
     - Framed well (`#FF081A21`, `EDGE`), header `"RADAR"` + hatches.
     - `80×80` circular dial (`wayfinder_dial.png`) with rotating `16×16` directional arrow (or 3 cyan bars when standby/unresolved, or `CYAN` square + `AMBER` center dot when directly on `(X, Z)`).
     - Bottom readout table separated by horizontal rule: `"Range"` -> `"<dist> m"`, `"Height"` -> `"+/-<Y> m"` / `"Level"`.
  7. **Footer (`footerY`, height `28px`):**
     - Left: list counter (`"1–6 / 48"`).
     - Right: `Set Start Here` (`91×17`, `AMBER` accent — enabled in Overworld) and `Close` (`57×17`).

---

## 5. Corner Tracking HUD (`WayfinderHudOverlay.java`)

- **Size & Position Rule (Important):** Must stay compact at the exact `1.3.20` in-game size (`MIN_BOX_W = 164`, `BOX_H = 30`, default anchor `TOP_LEFT` at `(6, 6)`, scale `1.0`, range `0.65–1.5`), **not** oversized like the magnified corner inset on the concept card.
- **Persistent Visibility:** Renders on `VanillaGuiLayers.HOTBAR` whenever `ClientNavigationState.isActive()` is true and `wayfinderHudVisible` is true—**even while holding a Pickaxe, Sword, Axe, Blocks, or empty hand**.
- **Exact Pixel Layout (`boxW × 30`):**
  - `(0, 0)` `30×30` circular `wayfinder_dial_small.png` protruding cleanly on the left edge, with rotating `wayfinder_arrow.png`, 3 cyan standby bars if unresolved, or `CYAN` reticle + `AMBER` center dot if directly above/below target.
  - Stepped panel frame starting at `frameX = 13`, `y = 1`, height `28px`, fill `0xDB09171E`, outline `EDGE` (`#FF267882`), top/bottom `CYAN` accent bars.
  - `(33, 2)`: `"Wayfinder"` (`CYAN`).
  - `(boxW - 20, 4)`: 3 `AMBER` diagonal hatches.
  - `(32, 11)`: `16×16` native target icon (`oreIcon` / biome / cave / waypoint / bed).
  - `(50, 11)`: Target name fitted to `boxW - 55` (`INK`).
  - `(50, 20)`: `"<dist>m   ▲/▼<Y>"` (`INK`) or unavailable status (`AMBER`), scaled down automatically only if ultra-long coordinates exceed `boxW - 73`.
  - `(boxW - 19, baseline 26)`: 5-bar signal strength meter.
- **Companion Extension (IMC `"iron_giant_hud_v1"`):** If Iron Giant Companion is active, appends a `17px` second row (`+2px` text, `3px` cyan progress bar).

---

## 6. Blueprint Catalog & Other Mod UIs

- **Blueprint Catalog (`BlueprintCatalogScreen.java`, `F6`):**
  - Container dimensions: `228 × 224` (`9×5` catalog grid at `(8, 38)`, `6×90` scrollbar at `(173, 38)`, side telemetry box at `(184, 38)` size `37×90` showing `Found` / count / `of <total>`, `36` player inventory+hotbar slots below, Trash slot at `(176, 114)` with custom coral-red trash icon `#C77D70`, `Close` button `37×16` at `(184, 197)`).
  - Uses the exact same stepped metallic panel, `CYAN` top border, and left `CYAN` / right `AMBER` hatches as the Wayfinder.
- **Wing Stamina HUD (`WingHudOverlay.java`):**
  - Positioned above food bar (`screenW/2 + 91` right-aligned, `y = screenH - 49`, `-10` if underwater).
  - Up to `12` feather icons (`9×9`, `wing_feather_full.png` / `wing_feather_empty.png`, `7px` step), tinted cyan/white (`0xFFFFFFFF`) for flaps `1–12`, gold (`0xFFFFE566`) for upgraded flaps `13–24`, red (`0xFFFF8888`) during airborne damage cooldown, plus `<stamina>/<max>` text label.

---

## 7. Audio Asset Reference (`04-audio/`)

| Event Key (`ModSounds.java`) | Uploaded Source | `ffmpeg` Studio File (`04-audio/`) | Runtime `.ogg` (`minecraft-ogg/`) | Duration | Playback Trigger & Volume/Pitch |
|---|---|---|---|---|---|
| `midgroundmode:matter_scanner_open` | `tricopen.wav` | `scanner_open.wav` / `.mp3` | `scanner_open.ogg` | `0.553s` (~11 ticks) | World sound on Left-Click scan start (`age == 0`), `vol 0.85, pitch 1.0` |
| `midgroundmode:matter_scanner_scan` | `tricscan1.wav` | `scanner_scan.wav` / `.mp3` | `scanner_scan.ogg` | `2.213s` (~44 ticks) | World sound when lid reaches full open (`age == 11`), `vol 0.85, pitch 1.0` |
| *(vanilla)* `minecraft:entity.experience_orb.pickup` | Vanilla MC | *(uses MC sound)* | *(vanilla)* | ~`0.25s` | Played at block pos on new discovery (`age == 55`), `vol 0.70, pitch 1.25` |
| `midgroundmode:wayfinder_activate` | `scrdisplay1.wav` | `wayfinder_activate.wav` / `.mp3` | `wayfinder_activate.ogg` | `0.335s` | UI sound (`SimpleSoundInstance.forUI`) when Wayfinder UI opens, `vol 1.0, pitch 0.85` |

*Note on Copyrighted Audio:* As required, franchise `.wav` / `.ogg` files live in `local-device-audio` / local private builds only, while `src/fallbackAudio/resources/sounds.json` maps the same event keys to vanilla Minecraft sound events for public builds.
