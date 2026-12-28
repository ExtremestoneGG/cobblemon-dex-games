<div align="center">
  <a href="docs/images/dex-island.png"><img src="docs/images/dex-island.png" width="456" alt="Dex Games pixel art with a floating island and a waterfall spilling from a red handheld"></a>
  <h1>Cobblemon: Dex Games</h1>
  <p>Play on a handheld, or leave the screen floating in your Minecraft world.</p>
  <p>
    <a href="https://github.com/ExtremestoneGG/cobblemon-dex-games/actions/workflows/verify.yml"><img src="https://github.com/ExtremestoneGG/cobblemon-dex-games/actions/workflows/verify.yml/badge.svg" alt="Source checks"></a>
    <img src="https://img.shields.io/badge/Minecraft-1.21.1-57A05A" alt="Minecraft 1.21.1">
    <img src="https://img.shields.io/badge/Fabric-Java%2021-DFCDA2" alt="Fabric with Java 21">
    <img src="https://img.shields.io/badge/Windows-x64-377DBB" alt="Windows x64">
  </p>
  <p><b><a href="https://github.com/ExtremestoneGG/cobblemon-dex-games/releases/download/v1.0.0-beta.1/dexgames-1.0.0-beta.1.jar">Download Beta 1 · Windows x64 JAR</a></b> &nbsp;·&nbsp; <a href="https://github.com/ExtremestoneGG/cobblemon-dex-games/releases/tag/v1.0.0-beta.1">Release notes &amp; checksums</a> &nbsp;·&nbsp; <a href="docs/BUILD.md">Build from source</a></p>
</div>

**Dex Games** is an open-source Fabric addon for Cobblemon. Your selected game connects to a party, storage boxes, an item bag and a Pokédex. The Windows JAR includes all three emulation engines.

## Play on a floating screen

[![A screen anchored above a forest path, with Cobblemon in the background and the control guide along the bottom](docs/images/floating-display.png)](docs/images/floating-display.png)

*An in-world projection in Minecraft. We fed the display an original pixel-art test frame to show the controls without running a game.*

1. Hold a console, right-click, select an imported game and choose **Project**. The screen stays where you placed it. You can still turn your head.
2. Play on one screen with DexBoy. DexDS and Dex3DS project two panels with the lower touchscreen angled toward you. The Dex3DS upper display is wider.
3. Press **Esc** to release control. Walk around while the game continues. Come back and right-click the display to play again. Moving too far away dismisses the projection.
4. Prefer to carry the game? Choose the handheld option on the same menu. Use the wheel to zoom. On dual-screen devices, hold **Shift** while scrolling to adjust the hinge.

## Install Beta 1

Use **Minecraft Java 1.21.1**, **Java 21** and **Windows x64**. The reference setup uses Fabric Loader 0.18.6, [Fabric API 0.116.10](https://modrinth.com/mod/fabric-api) and [Cobblemon 1.8.4](https://modrinth.com/mod/cobblemon/version/PdOzYHKU). Install their required dependencies and the Visual C++ x64 runtime.

1. Get **dexgames-1.0.0-beta.1.jar** from [Releases](https://github.com/ExtremestoneGG/cobblemon-dex-games/releases). Place one copy in the instance's `mods` folder. Remove any older Dex Games JAR from the same folder.
2. Click the cartridge icon on the title or pause screen. Select your own compatible file. For 3DS integration, add the matching game update separately.
3. Back up existing profiles. Try a separate single-player world first. Search Creative for **DexBoy**, **DexDS** or **Dex3DS**.

> [!IMPORTANT]
> No Nintendo games, updates, firmware, keys, saves, extracted game graphics or game audio are distributed here. You provide your own files. Only specific game revisions are supported. Check the [20 game profiles, update versions and known issues](docs/PLAY.md) before importing.

[**Mega Showdown**](https://modrinth.com/version/pToIDLtC) and [**Complete Cobblemon Collection**](https://modrinth.com/version/rWyUftCW) add optional mechanics and models. Install them separately if desired. Minecraft's standard renderer works without VulkanMod.

## Three handhelds

| DexBoy · GBA | DexDS · DS | Dex3DS · 3DS |
| :---: | :---: | :---: |
| [![DexBoy green home menu](docs/images/dexboy.png)](docs/images/dexboy.png) | [![DexDS clock and cartridge carousel](docs/images/dexds.png)](docs/images/dexds.png) | [![Dex3DS wide display and game grid](docs/images/dex3ds.png)](docs/images/dex3ds.png) |
| Pick one of five games on a single green display. The bottom row shows party size. | Check the clock and party above. Swipe through seven cartridges on the lower screen. | Browse eight tiles, check update status and open the party guide or Scan. |

Each device comes in **16 colors**. Find every variant in Creative or combine the console with a dye in a crafting grid. Red restores the original color. The dye leaves your progress intact.

| Yellow DexBoy | Light blue DexDS | Purple Dex3DS |
| :---: | :---: | :---: |
| [![Yellow shell](docs/images/yellow-dexboy.png)](docs/images/yellow-dexboy.png) | [![Light blue shell](docs/images/blue-dexds.png)](docs/images/blue-dexds.png) | [![Purple shell](docs/images/purple-dex3ds.png)](docs/images/purple-dex3ds.png) |
| [![All Creative DexBoy icons](docs/images/creative-dexboy.png)](docs/images/creative-dexboy.png) | [![All Creative DexDS icons](docs/images/creative-dexds.png)](docs/images/creative-dexds.png) | [![All Creative Dex3DS icons](docs/images/creative-dex3ds.png)](docs/images/creative-dex3ds.png) |

## Your Pokémon in Cobblemon

**Party sync.** The selected campaign supplies the active team. Supported changes can travel both ways, including party order, HP, status, experience, moves and compatible held items. Catch a compatible Pokémon, return to the overworld and check both parties. Battles, menus and scripted events can delay changes. Support varies by title, game update and species.

**PC storage.** Place and use a physical Cobblemon PC to reach supported campaign boxes. Finish pending changes before switching games. Each player and title keeps separate progress.

**Pokédex and Scan.** Open the active game's guide with **P** from the console menu. Browse entries and moves. Select **Scan**, aim through the device at a nearby Pokémon and keep it in view for about two seconds. A scan marks the species **seen**. Only a real capture counts as **caught**. Dex3DS stores field sightings in its local notebook. [Explore the guide for each device](docs/GALLERY.md#pokedex-and-scan).

### Campaign bags

| Creative inventory · 20 bag icons | Emerald · open bag |
| :---: | :---: |
| [![Creative search showing game-specific bags](docs/images/creative-bags.png)](docs/images/creative-bags.png) | [![Emerald with the game inventory above the Minecraft inventory](docs/images/bag-emerald.png)](docs/images/bag-emerald.png) |

Reach the game map first, then right-click that game's bag. The top three rows show compatible items in the campaign. Your Minecraft inventory sits below. Try moving a single item and wait for confirmation. A second bag opens the same player's inventory for that title. [See the Black and Moon bags and transfer controls](docs/GALLERY.md#campaign-bags). Inventory examples use sample stacks.

## Controls

| DexDS | Dex3DS |
| :---: | :---: |
| [![DexDS controls on the lower display](docs/images/controls-ds.png)](docs/images/controls-ds.png) | [![Dex3DS controls on the lower display](docs/images/controls-3ds.png)](docs/images/controls-3ds.png) |

| Input | Action |
| --- | --- |
| **W A S D** · **C / X** | Move · A / B |
| **Left / right mouse** | A / B on the main display |
| **Lower screen** | Left-click or drag to use the stylus. Middle-click for A and right-click for B. |
| **Q / E** · **1 / 3** | GBA L / R on Q / E. Dual screen Y / X on Q / E and L / R on 1 / 3. |
| **Space or Enter** · **Shift** | Start · Select. Use **Tab** for Select on a dual-screen handheld. |
| **Z** | Toggle 2× speed. Fast mode pauses game audio. |
| **Esc** | Leave the projection or return to the handheld menu. Press again there to put the device away. |
| **Alt + 1** · **Alt + 2** | Show performance metrics · start or stop a local frame-time trace |

## Engines and settings

Open **My games → Engines**. Select the device, adjust the settings and choose **Apply**. Use **Advanced** for engine-specific options. Settings marked with an asterisk take effect after the engine restarts. The 3DS renderer is independent of Minecraft's renderer.

| Game display settings | Azahar advanced settings |
| :---: | :---: |
| [![DS volume, interpolation, resolution and filter](docs/images/engine-ds.png)](docs/images/engine-ds.png) | [![Vulkan, internal resolution and asynchronous shaders](docs/images/azahar.png)](docs/images/azahar.png) |

| Handheld | Engine source | Settings to try |
| --- | --- | --- |
| DexBoy | [mGBA](https://github.com/mgba-emu/mgba) · [libretro port](https://github.com/libretro/mgba) | Pixel scale, color correction, frame blending, audio filter |
| DexDS | [DeSmuME](https://github.com/TASEmulators/desmume) · [libretro port](https://github.com/libretro/desmume) | 3D resolution, texture smoothing, CPU settings |
| Dex3DS | [Azahar](https://github.com/azahar-emu/azahar) · [local patches](tools/azahar-dex.md) | Vulkan or OpenGL, internal resolution, shader cache, asynchronous presentation |

[Settings gallery](docs/GALLERY.md#engine-settings) · [Exact engine revisions and license texts](THIRD_PARTY.md) · [PKHeX.Core](https://github.com/kwsch/PKHeX)

## Road to 1.0

- [x] Package three engines for Windows x64 and support file-by-file imports.
- [x] Add floating and handheld play, touch input, dyes, campaign bags and a field scanner.
- [x] Implement party and PC links for supported game profiles.
- [ ] Recheck every supported revision on a clean machine, including the Ultra Sun black-screen report.
- [ ] Test party changes, held items, PC moves and bag recovery across all 20 profiles.
- [ ] Measure frame-time spikes on lower-end hardware and test more graphics configurations.
- [ ] Complete English localization. Some menus and messages still use Brazilian Portuguese.
- [ ] Validate multiplayer pairing, link battles, spectator privacy and PvP across game families. These remain experimental.

## Source and credits

The Git tree contains code, original artwork, documentation and credited sound effects. Prebuilt files are separate [release downloads](https://github.com/ExtremestoneGG/cobblemon-dex-games/releases). **Download ZIP** gives you source code. [Build instructions](docs/BUILD.md) cover the engines and the mod. [Source checks](.github/workflows/verify.yml) run without games.

**AI disclosure.** ExtremestoneGG developed Dex Games with AI assistance, including OpenAI Codex, for implementation, diagnostics, testing, artwork tooling and documentation.

The [Dex Games logo](docs/images/dex-island.png) is drawn on a 228 × 108 pixel grid. Rebuild it with [the Node.js script](scripts/wordmark.mjs) and no external fonts or image libraries.

The independent code uses the [MIT license](LICENSE). The combined JAR includes components with separate license terms. See [credits, source links and notices](THIRD_PARTY.md) before redistributing it.

[Architecture](docs/ARCHITECTURE.md) · [Contributing](CONTRIBUTING.md) · [Report a bug](https://github.com/ExtremestoneGG/cobblemon-dex-games/issues/new/choose) · [Security](SECURITY.md)

*Independent fan project. No affiliation with Nintendo, The Pokémon Company, Game Freak, Creatures, Mojang, Microsoft or the Cobblemon team.*
