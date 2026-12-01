# Copy-Paste Prompt for Google AI Studio (Build Mode or Chat Mode)

Copy everything inside the prompt block below into **Google AI Studio**, along with the attached reference cards, screenshots, `02_COMPLETE_VISUAL_AUDIO_AND_UI_SPEC.md`, `03-textures-upscaled-for-ai-studio/00-ALL-TEXTURES-OVERVIEW-SHEET.png`, the `.wav`/`.mp3` audio files from `04-audio/`, and the `.json` files from `05-models-and-lang-json/` (and optionally the `02-textures-1x-exact/` PNGs).

---

```text
You are recreating the visual, 3D handheld device, audio, and UI design system of **Midground Mode** (a Minecraft 26.1.2 / NeoForge 26.1.2 mod) as an interactive **Midground Visual & Audio Design Studio** web app so we can preview, test, and visually edit every device, animation, sound, and screen together.

Use the attached `02_COMPLETE_VISUAL_AUDIO_AND_UI_SPEC.md`, the two approved concept cards (`01-concept-card-matter-scanner.jpg` & `02-concept-card-wayfinder.jpg`), the in-game Minecraft screenshots (`03-ingame-*` through `16-ingame-*`), the texture overview sheet & native textures, the `.json` device model definitions, and the three `.wav` / `.mp3` audio files as the ground-truth specification.

Build an interactive single-page studio with 6 synchronized tabs:

### Tab 1: Matter Scanner (3D Handheld + Animation + Audio Sync + Pixel/UV Editor)
- Recreate the rectangular, hinged green/graphite tricorder from `scanner_base.json`, `scanner_lid.json`, `scanner_screen.json`, and `scanner_pick_hardware.png` (`128x128` UV atlas) in an interactive WebGL/Three.js viewport (both **First-Person Held** with forearm grip and **Orbit Inspection** views), using crisp pixelated nearest-neighbor filtering (`THREE.NearestFilter`) and full-bright emissive shaders (`toneMapped: false`) on the screen and green/amber LEDs.
- Implement the exact 60-tick (`3.00s` at 20 Hz) server-synchronized scan timeline with a "Left-Click Scan Block" button, scrubber, and loop toggle:
  - **Idle:** Closed in hand.
  - **0.00s – 0.55s (Ticks 0–11):** Suppress attack swing, extend forward in hand, hinge lid opens (`0` to `96°` across 8 discrete keyframes matching `scanner_pick.json`), play `scanner_open.wav`.
  - **0.55s – 2.75s (Ticks 11–55):** Full-bright green cube screen illuminated, play `scanner_scan.wav`.
  - **2.75s (Tick 55):** Spawn green `#81FF32` discovery dust particles around the target block + short discovery chime (`experience_orb.pickup` pitch `1.25`) + overlay message `"Scanned: Oak Planks (+14 Blueprints Unlocked!)"`.
  - **2.75s – 3.00s (Ticks 55–60):** Lid folds shut and returns smoothly to idle.
- Include live color/pixel editing and **1:1 PNG export (`128x128` UV sheet and `16x16` inventory icon)** so edits round-trip cleanly into Minecraft.

### Tab 2: Wayfinder Device (3D Octagonal Compass + Audio + Radar Shader/Animation)
- Recreate the circular/faceted octagonal Wayfinder from `wayfinder_body.json`, `wayfinder_idle.json`, `wayfinder_startup.json`, `wayfinder_radar.json`, `wayfinder_needle.json`, `wayfinder_compass_hardware.png` (`128x128`), the `64x64` display states (`idle` 3 bars, `startup` ring, `radar` grid), and `32x32` needle.
- Let me drag a simulated **Target Direction / Azimuth slider (0°–360°)** to watch the **32-step quantized needle** (`11.25°` increments) rotate in real time, and click **"Open Interface"** to trigger the `7-tick` (`0.35s`) startup ring animation + `wayfinder_activate.wav` played at `0.85x` playback rate.
- Allow live pixel/palette editing and 1:1 PNG export (`16x16`, `32x32`, `64x64`, `128x128`).

### Tab 3: Wayfinder Full Navigation Screen (`WayfinderScreen`)
- Recreate the exact `490x254` (responsive up to viewport-8px) retro-futuristic metallic panel using the stepped 3px corner frame (`WayfinderDisplay.frame`), cyan/amber 3px diagonal hatches, top status readout (`30x30` radar dial + target item icon + `"Tracking: <Name>"` + distance/elevation + 5-bar signal meter + `Stop Tracking` / `Travel to Starting Biome` button), 4 icon tabs (`Ores`, `Biomes`, `Waypoints`, `Dimensions`), search/waypoint bar + `Save Here`, 6-row scrollable list (`24px` rows with active cyan left bar), right `106px`-wide `RADAR` preview panel (`80x80` rotating dial + `Range` & `Height`), and footer (`Set Start Here` + `Close` + counter).
- Every button, tab, search filter, and radar preview must be interactive, AND let me click/inspect/adjust colors (`CYAN`, `EDGE`, `IRON`, `AMBER`, `INK`, `MUTED`, panel fills) and padding/sizes live, with a **Spec/CSS/JSON Diff Export** button.

### Tab 4: Corner Tracking HUD (`WayfinderHudOverlay`) & Wing Stamina HUD (`WingHudOverlay`)
- Render over a live simulated Minecraft first-person viewport (and allow switching held item between Wayfinder and Pickaxe/Axe to prove the HUD stays visible).
- Exact geometry: default Top-Left `(6, 6)`, compact `MIN_BOX_W = 164`, `BOX_H = 30`, `30x30` circular radar protruding cleanly on the left (`x=0`), stepped metallic panel starting at `frameX = 13`, `"Wayfinder"` cyan header (`y=2`), 3 amber hatches top-right, `16x16` target item icon at `(32, 11)`, target name at `(50, 11)`, `dist + "m   ▲/▼"` at `(50, 20)`, 5-bar signal strength bottom-right, plus toggles for anchor position (`TOP_LEFT`, `TOP_CENTER`, `BOTTOM_LEFT`, `MID_LEFT`, `MID_RIGHT`), HUD scale (`0.65x`–`1.5x`), target state (`Found` / `No vein nearby` / `Other Dimension` / `Centered`), and optional **Iron Giant Companion** extra row (`+17px` height) and **Wing Stamina Feather Bar** (`9x9` feathers, starter 12 cyan / upgraded 24 gold).
- Keep the HUD compact to match the actual `1.3.20` in-game size (`08-ingame-wayfinder-corner-hud.png`), NOT oversized like the concept card's magnified inset.

### Tab 5: Blueprint Catalog (`BlueprintCatalogScreen`) & Companion Screens
- Recreate `BlueprintCatalogScreen` (`228x224` stepped cyan-bordered dark metal container, search bar, `9x5` grid slots, cyan scrollbar thumb, right telemetry card showing `Found / of Total`, `36` inventory+hotbar slots, red-brown `Trash` bin with custom drawn lid/bin icon, `Close` button).
- Also include visual style previews for `Choose Starting Biome` (`StartingRegionScreen`) and `Midground Settings` (`MidgroundSettingsScreen`) so all mod interfaces share a cohesive retro-futuristic aesthetic.

### Tab 6: Export & Round-Trip Inspector
- Provide a clean export panel that downloads:
  1. Edited PNG sprites/UV sheets at exact Minecraft native dimensions (`16x16`, `30x30`, `32x32`, `64x64`, `80x80`, `128x128`) using nearest-neighbor / crisp pixels.
  2. Edited color palette & UI layout override JSON (`midground_visual_overrides.json`) documenting any color/dimension/timing changes so Antigravity can immediately apply them back to the Java source code and modpack JAR.

Constraints:
- Do not change functional requirements or remove any existing controls/tabs/buttons (`Ores`, `Biomes`, `Waypoints`, `Dimensions`, `Stop Tracking`, `Travel to Starting Biome`, `Save Here`, `Set Start Here`, `Close`).
- Maintain Minecraft-native crisp pixel typography and hardware aesthetics (`graphite #121B23/#131D25`, `brushed iron #52616B/#596B73`, `cyan #65F1EE`, `deep teal edge #267882`, `amber #F4BF62`, `phosphor green #81FF32`).
```
