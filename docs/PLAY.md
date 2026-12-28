# Playing and testing

[Home](../README.md) · [Screenshot tour](GALLERY.md) · [Build instructions](BUILD.md) · [Report a problem](https://github.com/ExtremestoneGG/cobblemon-dex-games/issues/new/choose)

Use a disposable world and a backup of the **entire** game profile. Test with single-player first. Keep native game saves as well as mod checkpoints. Checkpoints may depend on the exact emulator revision.

## Requirements

| Component | Reference setup |
| --- | --- |
| Host | Windows x64, Java 21, current graphics drivers and Visual C++ x64 runtime |
| Minecraft | Java Edition 1.21.1 |
| Loader | Fabric Loader 0.18.6 in the test instance. The mod declares 0.17.2 as its minimum. |
| Required mods | [Fabric API](https://modrinth.com/mod/fabric-api) 0.116.10 and [Cobblemon](https://modrinth.com/mod/cobblemon/version/PdOzYHKU) 1.8.4 for 1.21.1 |
| Optional | [Mega Showdown](https://modrinth.com/version/pToIDLtC) and [Complete Cobblemon Collection](https://modrinth.com/version/rWyUftCW) for additional mechanics and models. Install their dependencies. |
| Rendering | Minecraft can use its standard renderer. [VulkanMod](https://modrinth.com/mod/vulkanmod) is optional. Its tested version 0.6.7 requires Fabric Loader 0.18.0 or newer. |

## Import a game

Open the cartridge icon in the title or pause menu. Select a single local file in the row for its title. Choose an uncompressed file. The library checks the file against known profiles. A shared title, language or extension alone does not establish compatibility.

| Device | File | Profiles in this alpha |
| --- | --- | --- |
| DexBoy | `.gba` | Emerald, Ruby, Sapphire, FireRed, LeafGreen |
| DexDS | `.nds` | HeartGold, SoulSilver, Platinum, Black, White, Black 2, White 2 |
| Dex3DS | `.cci` or `.3ds` | X, Y, Omega Ruby, Alpha Sapphire, Sun, Moon, Ultra Sun, Ultra Moon |

For 3DS, use a supported unencrypted image and keep it at the selected path. Add the corresponding unencrypted `.cia` update separately in the same row. X and Y use 1.5, Omega Ruby and Alpha Sapphire use 1.4, and the four Alola titles use 1.2. Party, storage and bag integration require the matching update. No games, keys, patches or update downloads are provided.

The five GBA profiles include English Ruby and Sapphire revisions and specific Brazilian Portuguese versions of the other three games. The DS profiles use particular Brazilian Portuguese revisions. See [GameProfile](../src/main/java/io/github/extremestonegg/cobbleverse/GameProfile.java) and [CtrGame](../src/main/java/io/github/extremestonegg/cobbleverse/CtrGame.java) for the actual checks.

## Controls

| Input | Action |
| --- | --- |
| Right-click with the device | Open its home screen |
| Right-click a nearby projected screen | Take control |
| W A S D | Move in the game |
| Left / right mouse | A / B when aiming at the upper display |
| Left mouse on the lower display | Tap or drag with the stylus. Middle mouse acts as A and right mouse as B. |
| E / Q on a dual-screen device | X / Y |
| 1 / 3 on a dual-screen device | L / R |
| C / X | A / B. Use Z to toggle 2× speed with muted game audio. |
| Q / E on DexBoy | L / R |
| Space or Enter | Start |
| Shift | Select on DexBoy and on dual-screen projections. Use Tab for Select on a dual-screen handheld. |
| Wheel in handheld mode | Adjust zoom. Shift + wheel adjusts the hinge on dual-screen devices. |
| Esc | Return from handheld play to the menu or release a projection. Press again from the home screen to put the device away. |
| Alt + 1 / Alt + 2 | Show metrics / toggle local CSV capture |

Use the physical Cobblemon PC for storage. For a first transfer, return to the game map with in-game menus closed. Move one supported item, wait for confirmation, then check the result on both sides. A busy game can delay writes. Do not force-close the game during a pending transfer.

## What has been tested

The Beta 1 JAR was opened on Windows x64 with Fabric Loader 0.18.6, Fabric API 0.116.10 and Cobblemon 1.8.4. The screenshot checks used an empty library, a test frame for projection and sample stacks for the bag UI. These checks do not establish transfer compatibility for every game.

The development series includes local testing of five GBA, seven DS and eight 3DS profiles. Test coverage varies by title and version. The 0.0.25 checks focused on Moon 1.2, including party recovery, a held item, bag transfers, renderer switching and a restart with the same party. Ultra Sun previously showed a black screen during a visual check and remains under investigation.

The 3DS graphics settings are independent of Minecraft's. Start at native resolution. Use Apply, then return to the world for changes that require a worker restart. Compare Vulkan and OpenGL on the same scene. Higher scales cost more memory and GPU time.

Multiplayer transport and pairing are experimental. Do not assume cross-device battles or full multiplayer parity. Existing legacy Gen3Recomp profiles may require their original local installation.
