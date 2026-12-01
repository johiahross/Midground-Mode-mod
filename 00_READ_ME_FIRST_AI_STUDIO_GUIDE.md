# Midground Mode — Google AI Studio Visual & Audio Handoff Kit

This folder contains **zero `.jar` files**. Every image, audio clip, 3D model JSON, and UI/animation specification from **Midground Mode `v1.3.20`** is extracted in standard formats that Google AI Studio accepts directly.

---

## Folder Contents

| Folder / File | Purpose | Upload to AI Studio? |
|---|---|---|
| `00_READ_ME_FIRST_AI_STUDIO_GUIDE.md` | This orientation & round-trip workflow guide | Optional context |
| `01_COPY_PASTE_AI_STUDIO_PROMPT.md` | Ready-to-paste prompt for AI Studio (**Build** or **Chat**) to recreate interactive visual & audio editors | **Yes — copy/paste text** |
| `02_COMPLETE_VISUAL_AUDIO_AND_UI_SPEC.md` | Exact `v1.3.20` code spec: ARGB colors, pixel coordinates, 3D UV layout, tick timings, audio pitch/volume | **Yes — attach for exact recreation** |
| `01-reference-and-screenshots/` | Both approved concept cards (`01`, `02`) + 14 live in-game Minecraft `26.1.2` screenshots (`03`–`16`) | **Yes — attach concept cards + key screenshots** |
| `02-textures-1x-exact/` | Exact 1:1 PNG sprites & UV sheets (`9×9` to `128×128`) as used by Minecraft | Attach if editing 1:1 assets directly |
| `03-textures-upscaled-for-ai-studio/` | Nearest-neighbor `512px` upscaled previews + `00-ALL-TEXTURES-OVERVIEW-SHEET.png` so AI Studio vision sees every pixel clearly | **Yes — attach `00-ALL-TEXTURES-OVERVIEW-SHEET.png` + hardware sheets** |
| `04-audio/` | Normalized `.wav` and `.mp3` clips for AI Studio + original WAVs (`original-source-wavs/`) + Minecraft `.ogg` & `sounds.json` (`minecraft-ogg/`) | **Yes — attach `.wav` (or `.mp3`) files** |
| `05-models-and-lang-json/` | Exact Minecraft `26.1.2` item dispatch JSONs (`items/*.json`), 3D cube geometry JSONs (`models/item/devices/*.json`), and `lang/en_us.json` | **Yes — attach when editing 3D shapes, poses, or UV mappings** |

---

## Quick Start in Google AI Studio

### Recommended Option A: AI Studio **Build** Mode (Interactive Browser Studio)
Use this if you want a live clickable web app where you can play the **Matter Scanner** animation synced with audio, test the **Wayfinder** rotating radar & HUD, visually tweak every screen's layout/colors, edit pixel textures, and export updated files.

1. Open Google AI Studio and start a **Build** app (React + Canvas/Three.js).
2. Upload/attach:
   - `02_COMPLETE_VISUAL_AUDIO_AND_UI_SPEC.md`
   - `01-reference-and-screenshots/01-concept-card-matter-scanner.jpg`
   - `01-reference-and-screenshots/02-concept-card-wayfinder.jpg`
   - `01-reference-and-screenshots/04-ingame-scanner-open-scanning.png`
   - `01-reference-and-screenshots/08-ingame-wayfinder-corner-hud.png`
   - `01-reference-and-screenshots/10-ingame-wayfinder-ui-ores.png`
   - `01-reference-and-screenshots/14-ingame-blueprint-catalog-ui.png`
   - `03-textures-upscaled-for-ai-studio/00-ALL-TEXTURES-OVERVIEW-SHEET.png`
   - `04-audio/scanner_open.wav`, `04-audio/scanner_scan.wav`, `04-audio/wayfinder_activate.wav`
   - (If AI Studio allows more files or you want exact 3D UV parity, also attach `05-models-and-lang-json/items/*.json`, `05-models-and-lang-json/models/item/devices/*.json`, `05-models-and-lang-json/lang/en_us.json`, and the `02-textures-1x-exact/` PNGs.)
3. Paste the prompt from `01_COPY_PASTE_AI_STUDIO_PROMPT.md`.

### Option B: AI Studio **Chat** Mode (Focused Concept / Sprite / UI Tweaks)
1. Upload the concept card (`01` or `02`), the matching upscaled sheet from `03-textures-upscaled-for-ai-studio/`, and `02_COMPLETE_VISUAL_AUDIO_AND_UI_SPEC.md`.
2. Describe the visual or audio edit you want, asking it to output either a pixel-exact PNG at the **native pixel resolution** listed below or an updated color/layout diff.

---

## Native Asset Resolutions (Keep Exact on Round-Trip!)
When bringing edited textures back into Minecraft / Antigravity, keep these exact native dimensions with transparent backgrounds where applicable and hard-edged pixel art (no blurry antialiasing):

- `scanner_pick.png` (`Matter Scanner` inventory icon): `16 × 16`
- `scanner_pick_hardware.png` (`Matter Scanner` 3D body/lid/keypad/LEDs/screen UV atlas): `128 × 128`
- `wayfinder_compass.png` (`Wayfinder` inventory icon): `16 × 16`
- `wayfinder_compass_hardware.png` (`Wayfinder` 3D octagonal body/trim/lights UV atlas): `128 × 128`
- `wayfinder_compass_display_idle.png`: `64 × 64`
- `wayfinder_compass_display_startup.png`: `64 × 64`
- `wayfinder_compass_display_radar.png`: `64 × 64`
- `wayfinder_compass_needle.png`: `32 × 32`
- `gui/wayfinder_dial.png` (side radar dial inside Wayfinder UI): `80 × 80`
- `gui/wayfinder_dial_small.png` (HUD + top banner radar dial): `30 × 30`
- `gui/wayfinder_arrow.png` (GUI/HUD rotating arrow): `32 × 32`
- `gui/wing_feather_full.png` & `gui/wing_feather_empty.png`: `9 × 9`
- `entity/flap_wings.png`: `128 × 64`

---

## Bringing AI Studio Edits Back Into Minecraft
Once you finalize your visual or audio changes with AI Studio:
1. Export any updated PNG textures, `.wav`/`.mp3` audio clips, or UI color/layout changes from AI Studio into a folder (or paste the updated spec/code snippet here).
2. Tell Antigravity what you changed and point to the exported files—Antigravity will re-encode audio to mono `.ogg`, place textures/models/UI code back into `midgroundmode`, rebuild the mod JAR, and drop it into `ready-to-install` and your CurseForge `mods` folder.
