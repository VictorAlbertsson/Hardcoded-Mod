# Hardcoded

The Hardcoded modpack's own NeoForge mod, for Minecraft 1.21.1 and NeoForge 21.1. Its mod ID is `hardcoded`.

- It gives the pack's namespace (its KubeJS items and recipes, and the Cryptic Journal) the display name "Hardcoded".
- **Mote Nexus terminal** (1.1.0). Right-clicking Hexal's Mote Nexus without sneaking opens a storage window in the
  style of Refined Storage's crafting grid, drawn from vanilla's chest and crafting table textures. It has:
  - the Nexus's records in 27 slots, with a search bar (`@word` matches the mod) and sorting;
  - a crafting grid that refills itself from the Nexus;
  - the player's inventory.

  Every item put in becomes a new record, as Hexal's Mediafy Item makes one. The terminal never merges records:
  that stays the job of Stacking Distillation. There is no hopper interaction and no media cost.

## Building

The mod is built inside the modpack's folder, with this repo at `hardcoded-mod/`. It compiles against the pack's own
Hexal and Hex Casting jars in `../mods/` (file names in `gradle.properties`), so it doesn't build on its own.

Run `build.ps1` (PowerShell, Java 21 JDK). It runs the Gradle build and copies the jar to `../mods/` as
`hardcoded-<version>.jar`, replacing an older build. `-OutDir <folder>` puts the jar elsewhere. The version is
`mod_version` in `gradle.properties`.

The tests live in the modpack's repo: a server selftest (`tests/selftest/zz_nexus_terminal.js`) and a client scene
(`tests/client/scene_50_nexus.js`).
