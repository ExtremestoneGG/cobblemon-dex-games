# Build from source on Windows x64

[Home](../README.md) · [Engine credits](../THIRD_PARTY.md) · [Architecture](ARCHITECTURE.md)

There are two paths. The first checks the code without emulator libraries. The second builds a playable JAR locally. Neither requires a ROM, update, BIOS, save or account token. No executable wrapper, prebuilt native library, JAR or installer is stored in the repository.

## 1. Check the source

Use a short checkout path with no spaces. Install Git, PowerShell 7.2 or later, Node.js 22, a JDK 21 with `JAVA_HOME` set, Gradle 8.10.2, stable Rust for Windows MSVC, the Visual Studio 2022 C++ build tools, a Windows SDK and the .NET 10 SDK. Put the tools on PATH. A system Gradle installation replaces the usual binary wrapper JAR.

```powershell
git clone https://github.com/ExtremestoneGG/cobblemon-dex-games.git
Set-Location cobblemon-dex-games
node scripts/audit.mjs
pwsh -File scripts/build.ps1 -CheckOnly
```

The audit checks the Git index, including links, file formats and likely sensitive material. Review the files yourself too. CheckOnly tests the Rust bridge, builds the .NET helper using the NuGet lockfile and runs Gradle's synthetic checks. It does not produce a playable mod. Some dependencies and mapped Minecraft libraries are fetched on first use.

## 2. Build all three cores and the mod

In addition to the tools above, install MSYS2 with the UCRT64 compiler, CMake, Ninja, GNU Make and pkg-config. In the MSYS2 UCRT64 terminal, the packages can be installed with the following command.

```sh
pacman -S --needed mingw-w64-ucrt-x86_64-gcc mingw-w64-ucrt-x86_64-cmake mingw-w64-ucrt-x86_64-ninja mingw-w64-ucrt-x86_64-make mingw-w64-ucrt-x86_64-pkgconf
```

For the Azahar build, install the Visual Studio CMake tools, Ninja and the upstream project's required dependencies. Open an **x64 Native Tools Command Prompt for VS 2022** with `cl.exe`, `cmake.exe` and `ninja.exe` available. Start PowerShell 7 from that prompt. Run the following from the checkout. Set the MSYS2 root to the actual installation directory.

```powershell
pwsh -File scripts/build.ps1 -MsysRoot "$env:SystemDrive/msys64" -Jobs 3
```

The [build script](../scripts/build.ps1) fetches specific commits of mGBA, DeSmuME and Azahar into `build/upstream`. It builds the first two with UCRT64, then restores the MSVC environment and compiles the [Azahar extension](../tools/azahar-dex.md). The first 3DS build can take a long time. Keep the checkout and submodules under your control. Do not reuse a build tree modified by someone else. Upstream binaries are excluded from Git history. Playable Windows JARs are separate [release assets](https://github.com/ExtremestoneGG/cobblemon-dex-games/releases).

The script then runs the tests and packages the mod in `build/libs/`. Only the resulting `dexgames-1.0.0-beta.1.jar` goes in your Minecraft mods folder. The file printed at the end is accompanied by its local SHA-256. Gradle's clean task removes the local build directory, including these cached upstream trees.

## Reuse trusted local builds

If you already compiled **the patched Azahar revision** described above, supply just its DLL and build the other two cores from source.

```powershell
pwsh -File scripts/build.ps1 -MsysRoot "$env:SystemDrive/msys64" -AzaharCore "$env:MY_AZAHAR_DLL"
```

If all three cores are already built, put the following files in one private directory and point the build at it.

| File | Required build |
| --- | --- |
| `mgba_libretro.dll` | mGBA libretro x64 |
| `desmume_libretro.dll` | DeSmuME libretro x64 |
| `azahar_dex25.dll` | Azahar x64 with the Dex Games patches |

```powershell
pwsh -File scripts/build.ps1 -CoreDirectory "$env:MY_CORE_DIRECTORY"
```

Both reuse options trust the developer's inputs. Never point these options at an unreviewed download. The source build records SHA-256 values and sizes in generated Java constants, verifies the bytes during packaging and checks them on extraction. These checks detect changes to the files. They do not authenticate a third-party build. Toolchain differences affect hashes. Byte-for-byte reproducibility across machines has not been established.

Beta 1 was built locally with separate core builds and with the patched Azahar DLL reused during assembly. The complete automated path, including a fresh 3DS dependency checkout, still needs an independent clean-machine run. The .NET trimmed publish may report IL2104 for PKHeX.Core. Run a transfer test on a backed-up profile before distributing any build.

## Review the result

```powershell
$mod = Get-Item build/libs/dexgames-1.0.0-beta.1.jar
jar tf $mod.FullName
Get-FileHash -Algorithm SHA256 $mod.FullName
```

The local JAR contains executable code. Expect the JNI bridge, three native cores, the .NET helper and notices under `META-INF/dexgames`. See [third-party obligations](../THIRD_PARTY.md) before redistributing any binaries. Report build problems with the failing task and a short, redacted error excerpt.
