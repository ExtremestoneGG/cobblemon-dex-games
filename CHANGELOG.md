# Changelog

## 1.0.0-beta.1 · Beta 1

First downloadable Windows x64 build of Cobblemon: Dex Games. This is a prerelease for local testing.

- Bundled the mGBA, DeSmuME and patched Azahar engines, the JNI bridge and the self-contained save adapter in one Fabric JAR. Minecraft, Fabric API and Cobblemon remain separate.
- Corrected the DexDS help panel. C sends A, X sends B and Z toggles fast mode. Updated English text in the control overlay, bag messages and engine settings.
- Added an illustrated guide to projection, handheld controls, 48 Creative console variants, 20 campaign bags and the seen/caught distinction.
- Published source links, build checks, component notices and checksums alongside the release.

See the [compatibility notes](docs/PLAY.md) before upgrading. Keep a backup of the entire profile and test on a copy first.

## 0.0.25-alpha

First public source snapshot. The development history and local test profiles remain private.

- Added the DexBoy, DexDS and Dex3DS handhelds, floating displays, touchscreen input and dye variants.
- Connected supported party, PC and inventory operations to Cobblemon. Added campaign bags and separate sighting and capture records.
- Fixed early-map synchronization for Moon and kept delayed transfer requests from being submitted twice.
- Added independent 3DS Vulkan and OpenGL selection, renderer diagnostics and a session restart for settings that require it.
- Documented source builds and added checks that require no game data. Captured all three device menus using an empty game library.

See [testing notes](docs/PLAY.md) for the scope of validation and known issues.
