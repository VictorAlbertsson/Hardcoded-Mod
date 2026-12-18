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

- **Mod Recipe Book fix** (1.2.0, a client mixin, `com.hardcoded.mixin.client.JeiRecipeLookupMixin`). Mod Recipe Book
  shows a JEI recipe that isn't a data recipe only once the data recipe with the same ID is unlocked, if one exists.
  Apothic Enchanting's anvil recipe for the Scrap Tome shares its ID with the tome's crafting recipe, so it stayed
  hidden. Anvil recipes now get no ID there, and show once the player has held an anvil. If a Mod Recipe Book update
  changes the patched method, the fix stops applying instead of stopping the game.
- **No Man's Delight fix** (1.2.0, `com.hardcoded.mixin.BronzeTierMixin`). The cleaver's bronze tier returns null as
  its repair material, so a cleaver and any other item in an anvil threw an error. It is now the empty ingredient:
  nothing repairs a cleaver, and two cleavers still combine. If a No Man's Delight update moves the tier, the fix
  stops applying instead of stopping the game.
- **Biolith fix** (1.2.0, `com.hardcoded.mixin.BiolithReplacementOrderMixin` and
  `com.hardcoded.worldgen.StableBiomeOrder`). Biolith shuffled the order of No Man's Land's biomes within each
  vanilla biome with one shared random, in an order that changes from launch to launch, so new worlds with the same
  seed differed. Each list is now sorted by name and shuffled with the world seed and the vanilla biome's name.
  Worlds keep the order Biolith stored for them. If a Biolith update changes the patched code, the fix stops
  applying instead of stopping the game.

## Building

The mod is built inside the modpack's folder, with this repo at `hardcoded-mod/`. It compiles against the pack's own
Hexal and Hex Casting jars in `../mods/` (file names in `gradle.properties`), so it doesn't build on its own. JEI's
API (for the Mod Recipe Book fix) comes from maven.blamejared.com, at `jei_version` in `gradle.properties`.

Run `build.ps1` (PowerShell, Java 21 JDK). It runs the Gradle build and copies the jar to `../mods/` as
`hardcoded-<version>.jar`, replacing an older build. `-OutDir <folder>` puts the jar elsewhere. The version is
`mod_version` in `gradle.properties`.

The tests live in the modpack's repo: a server selftest (`tests/selftest/zz_nexus_terminal.js`) and a client scene
(`tests/client/scene_50_nexus.js`) for the terminal. The client scene `tests/client/scene_60_recipebook.js` checks
the Mod Recipe Book fix; the server selftests `tests/selftest/zz_nmd_cleaver.js` and `zz_biolith_order.js` the No Man's
Delight and Biolith fixes.
