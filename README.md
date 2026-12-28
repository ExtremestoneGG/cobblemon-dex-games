<div align="center">
  <h1>Cobblemon: Dex Games</h1>
  <p>Three handhelds. One Minecraft world. Your own games.</p>
  <p>
    <a href="https://github.com/ExtremestoneGG/cobblemon-dex-games/actions/workflows/verify.yml"><img src="https://github.com/ExtremestoneGG/cobblemon-dex-games/actions/workflows/verify.yml/badge.svg" alt="Source checks"></a>
    <img src="https://img.shields.io/badge/Minecraft-1.21.1-57A05A" alt="Minecraft 1.21.1">
    <img src="https://img.shields.io/badge/Fabric-Java%2021-DFCDA2" alt="Fabric with Java 21">
    <img src="https://img.shields.io/badge/Windows-x64-377DBB" alt="Windows x64">
  </p>
  <p><a href="docs/BUILD.md">Build from source</a> · <a href="docs/PLAY.md">Controls and compatibility</a> · <a href="THIRD_PARTY.md">Credits and licenses</a> · <a href="CONTRIBUTING.md">Contribute</a></p>
</div>

**Dex Games** is an open-source Fabric addon for Cobblemon. Pick up a handheld, choose a locally imported game and play on the device or project its display into the world. Supported games can share party members, storage and selected items with Cobblemon.

| DexBoy · GBA | DexDS · DS | Dex3DS · 3DS |
| :---: | :---: | :---: |
| [![DexBoy with its green single-screen menu](docs/images/dexboy.png)](docs/images/dexboy.png) | [![DexDS with the calendar and empty cartridge slot](docs/images/dexds.png)](docs/images/dexds.png) | [![Dex3DS with a wide upper screen and empty game grid](docs/images/dex3ds.png)](docs/images/dex3ds.png) |

*Captured in Minecraft with an empty library. Select any image to see it at full size.*

> [!IMPORTANT]
> This repository contains source code, original interface assets, credited UI sounds and documentation. It includes no compiled mod, emulator binaries, Nintendo games, updates, system files, keys, saves, extracted game sprites or game audio. Supply your own compatible game files. Please keep them out of issues and pull requests.

## What you can do

- **Play in-world.** Use the device in first person or place a floating display. Release the controls and walk away while the session continues.
- **Switch campaigns.** Each player and title has separate progress. The mod waits for the outgoing session to confirm a checkpoint before switching.
- **Connect to Cobblemon.** Inspect the active party, open a physical Cobblemon PC to access supported boxes, and move supported items through a campaign bag.
- **Explore the Pokédex.** Scan a Pokémon to record a sighting. Catching it is a separate event.
- **Measure performance.** Check frame time and the active renderer with Alt + 1. Toggle a local trace with Alt + 2.

## Get started

This is the **0.0.25 alpha source tree**. Test in a separate world and back up your profiles. The current playable build targets Windows x64, Java 21 and Minecraft 1.21.1 with Fabric Loader, Fabric API and [Cobblemon 1.8.4](https://modrinth.com/mod/cobblemon/version/PdOzYHKU).

1. Follow the [Windows build guide](docs/BUILD.md). GitHub's **Download ZIP** gives you source files. The local build produces a mod JAR under `build/libs/`.
2. Put one copy of the built JAR in your Fabric instance's `mods` directory alongside the required mods. Start Minecraft.
3. Use the cartridge button on the title or pause screen. Select a compatible file for a game. For 3DS integration, add the matching update separately.
4. Start a local world, equip the matching handheld from the Creative inventory and right-click. Try handheld mode first.

See the [tested profiles, controls and known limitations](docs/PLAY.md) before moving items or switching campaigns. Compatibility depends on the exact game revision. Some in-game messages are still in Brazilian Portuguese.

## For developers

The [architecture overview](docs/ARCHITECTURE.md) maps the Fabric client, local workers, storage bridge and renderer. The [source checks](.github/workflows/verify.yml) run without games or emulator binaries. There is no automatic binary release.

Dex Games was developed **with AI assistance**, including OpenAI Codex, for implementation, diagnostics, tests, artwork tooling and documentation. The maintainer directs development and performs gameplay testing. Review changes and run the checks before using a build with important saves.

The independent code is [MIT-licensed](LICENSE). [Component-specific licenses and upstream credits](THIRD_PARTY.md) cover the other files and runtime dependencies.

*Independent fan project. No affiliation with Nintendo, The Pokémon Company, Game Freak, Creatures, Mojang, Microsoft or the Cobblemon team.*
