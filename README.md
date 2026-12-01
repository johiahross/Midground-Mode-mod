# Midground Mode — Visual, Audio & UI Reference Repository

This private repository contains the complete **Midground Mode (`v1.3.20`)** visual/audio design kit, interactive UI & 3D device source files, and latest compiled JARs for reference and editing in Google AI Studio or local tooling.

## Repository Structure

- [`00_READ_ME_FIRST_AI_STUDIO_GUIDE.md`](./00_READ_ME_FIRST_AI_STUDIO_GUIDE.md) — Quick-start instructions for AI Studio and exact native PNG resolutions for round-trip edits.
- [`01_COPY_PASTE_AI_STUDIO_PROMPT.md`](./01_COPY_PASTE_AI_STUDIO_PROMPT.md) — Ready-to-paste prompt for building the interactive 6-tab visual/audio design studio in Google AI Studio.
- [`02_COMPLETE_VISUAL_AUDIO_AND_UI_SPEC.md`](./02_COMPLETE_VISUAL_AUDIO_AND_UI_SPEC.md) — Exact colors, stepped frame/hatch geometry, HUD/screen dimensions, animation tick timings, and sound pitch/volume mappings.
- `01-reference-and-screenshots/` — Approved Matter Scanner & Wayfinder concept cards plus 14 in-game Minecraft `26.1.2` screenshots.
- `02-textures-1x-exact/` — Native 1:1 PNG sprites and `128×128` 3D hardware UV atlases (`item/`, `gui/`, `entity/`).
- `03-textures-upscaled-for-ai-studio/` — Nearest-neighbor `512px` upscales + labeled `00-ALL-TEXTURES-OVERVIEW-SHEET.png`.
- `04-audio/` — AI Studio–compatible `.wav` and `.mp3` clips (`scanner_open`, `scanner_scan`, `wayfinder_activate`), original source WAVs (`original-source-wavs/`), and Minecraft `.ogg` + `sounds.json` configs (`minecraft-ogg/`).
- `05-models-and-lang-json/` — Minecraft `26.1.2` item dispatch JSONs (`items/`), 3D geometry JSONs (`models/item/devices/`), and `lang/en_us.json`.
- `06-ui-and-device-java-sources/` — Live Java classes driving procedural UI drawing, HUD layout, 3D grip/frame animation, and audio sync.
- `07-reference-jars/` — Latest compiled builds from `ready-to-install/`: `midgroundmode-1.3.20.jar` and `midgroundrealms-1.0.0.jar`.

> **Audio Note:** `04-audio/` contains private local franchise audio clips (`tricopen`, `tricscan1`, `scrdisplay1`) for personal/family builds only; keep this repository private.
