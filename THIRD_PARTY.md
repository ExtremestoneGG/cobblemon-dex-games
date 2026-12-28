# Credits and license scope

Dex Games is an independent community project by **ExtremestoneGG**. The [MIT license](LICENSE) covers the independently authored mod code, native bridge, scripts, documentation and original artwork except where a file or the table below specifies otherwise. It does not grant rights to other projects, their names, their game content or their trademarks.

## Files in this repository

| Path | Origin and terms |
| --- | --- |
| [tools/BlackLink](tools/BlackLink) | Save and inventory adapter for PKHeX.Core. The C# helper is licensed under [GPL-3.0-or-later](tools/licenses/pkhex.txt). The project and lockfile describe how to build it. |
| [azahar-dex.inc](tools/azahar-dex.inc) | Local integration fragment. Its source header specifies [GPL-2.0-or-later](tools/licenses/desmume.txt). When combined with Azahar, use the GPLv3 option. |
| [azahar-vk.inc](tools/azahar-vk.inc) and [azahar-video.mjs](tools/azahar-video.mjs) | Off-screen Vulkan integration and patch script for the Azahar libretro port. [GPL-3.0-or-later](tools/licenses/azahar.txt). The script contains matching source excerpts from the pinned upstream revision. |
| [Portable sounds](src/main/resources/assets/cobblegames/sounds/portable) | Eight UI sound effects from [Kenney, Interface Sounds 1.0](https://kenney.nl/assets/interface-sounds). [CC0 1.0](https://creativecommons.org/publicdomain/zero/1.0/). The original [notice](src/main/resources/assets/cobblegames/sounds/portable/kenney-license.txt) is included. |
| [Screenshots](docs/images) | In-game views of the mod in Minecraft with Cobblemon installed. They illustrate the project. Minecraft visuals remain the property of their respective owners. |
| [License texts](tools/licenses) | Upstream license notices are reproduced under their own terms. |

## External engines and runtime components

The repository contains integration source and version references. It does not contain compiled copies of the following projects.

| Component | Maintainers and source used | Terms and role |
| --- | --- | --- |
| mGBA | [endrift, mGBA and libretro contributors · 0756cfb](https://github.com/libretro/mgba/tree/0756cfb071bf1031b60777cfa02efa360a015c32) | [MPL-2.0](tools/licenses/mgba.txt). GBA libretro core. |
| DeSmuME | [DeSmuME team and libretro contributors · 95b4d79](https://github.com/libretro/desmume/tree/95b4d798731caa809125b6c3c11d17cc332ff6ef) | [GNU GPL](tools/licenses/desmume.txt). DS libretro core. Check individual file notices for later-version permissions. |
| Azahar | [Azahar contributors · 5f88522](https://github.com/azahar-emu/azahar/tree/5f885223e336d9059835cc37255a3999f7dcb042) | [GNU GPL v3](tools/licenses/azahar.txt). 3DS libretro core based on Citra, with [local changes](tools/azahar-dex.md). See the upstream tree for submodule notices. |
| PKHeX.Core | [Kaphotics and contributors · 26.12.02](https://github.com/kwsch/PKHeX/tree/26.12.02) · [NuGet 26.12.2](https://www.nuget.org/packages/PKHeX.Core/26.12.2) | [GPL-3.0-or-later](tools/licenses/pkhex.txt). Data formats and validation in a separate helper. |
| .NET | [Microsoft and .NET contributors · 10.0.12](https://github.com/dotnet/runtime/tree/v10.0.12) | [MIT and third-party notices](https://github.com/dotnet/runtime/blob/v10.0.12/THIRD-PARTY-NOTICES.TXT). The local packager includes the runtime notices alongside the self-contained helper. |

## Mod platform and tooling

- [Minecraft Java Edition](https://www.minecraft.net/) belongs to Mojang and Microsoft. Users supply their own installation.
- [Cobblemon](https://gitlab.com/cable-mc/cobblemon) supplies the Pokémon, party, storage and item APIs. Its [project page](https://modrinth.com/mod/cobblemon/version/PdOzYHKU) identifies the tested build. Its code and art are external.
- [Fabric Loader](https://github.com/FabricMC/fabric-loader), [Fabric API](https://github.com/FabricMC/fabric), [Yarn](https://github.com/FabricMC/yarn) and [Loom](https://github.com/FabricMC/fabric-loom) are maintained by the Fabric community. See [build.gradle](build.gradle) for versions.
- [JNA](https://github.com/java-native-access/jna) and [LWJGL](https://github.com/LWJGL/lwjgl3) provide native interop. [jni-rs](https://github.com/jni-rs/jni-rs) connects Rust and Java. See [Cargo.lock](native/Cargo.lock) for dependencies.
- [Mega Showdown](https://modrinth.com/mod/cobblemon-mega-showdown), [Complete Cobblemon Collection](https://modrinth.com/version/rWyUftCW) and [VulkanMod](https://modrinth.com/mod/vulkanmod) were used for optional compatibility tests. None is bundled here.

## Before sharing a binary

The published repository is source-only. An all-in-one build can contain native engines, a .NET runtime and a helper with their own licenses. Review the actual build and its dependencies. Preserve license texts, copyright notices, modifications and the corresponding source and build instructions required by each component. A link to the unmodified upstream project alone will not describe local patches. Do not present the combined package as MIT-only.

Nintendo, The Pokémon Company, Game Freak, Creatures, Mojang, Microsoft and the upstream teams do not sponsor or endorse this project. No Nintendo games, game updates, firmware, keys, extracted game graphics or game audio are supplied here.
