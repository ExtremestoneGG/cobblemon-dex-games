# Build the Azahar core for Dex3DS

Use a fresh checkout in a short local path. Start in the Dex Games repository, in an x64 MSVC developer shell with Git, Node.js, CMake, Ninja, the Windows SDK and Vulkan development tools. Follow [Azahar's build documentation](https://github.com/azahar-emu/azahar/tree/5f885223e336d9059835cc37255a3999f7dcb042) for compiler dependencies. Do not apply this script to a checkout with other changes.

```powershell
git clone https://github.com/azahar-emu/azahar.git build/azahar-src
git -C build/azahar-src checkout --detach 5f885223e336d9059835cc37255a3999f7dcb042
git -C build/azahar-src submodule update --init --recursive
node tools/azahar-video.mjs build/azahar-src
git -C build/azahar-src diff --stat
cmake -S build/azahar-src -B build/azahar-obj -G Ninja -DCMAKE_BUILD_TYPE=Release -DENABLE_LIBRETRO=ON -DENABLE_QT=OFF -DENABLE_SDL2=OFF -DENABLE_VULKAN=ON -DENABLE_OPENGL=ON -DENABLE_ROOM=OFF -DENABLE_ROOM_STANDALONE=OFF -DENABLE_TESTS=OFF -DENABLE_CUBEB=OFF -DENABLE_OPENAL=OFF -DENABLE_FFMPEG=OFF -DENABLE_WEB_SERVICE=OFF -DENABLE_DISCORD_RPC=OFF -DENABLE_LIBUSB=OFF -DCITRA_WARNINGS_AS_ERRORS=OFF
cmake --build build/azahar-obj --target citra_libretro --parallel 3
Get-ChildItem build/azahar-obj -Recurse -Filter azahar_libretro.dll
```

Copy the resulting library into the core directory as `azahar_dex25.dll`. Review the pins in [the build guide](../docs/BUILD.md) before packaging.

## What changes

- [azahar-video.mjs](azahar-video.mjs) checks the upstream revision and the exact edit locations. It integrates the two source fragments, adjusts the libretro settings and synchronizes video work on shutdown and resize.
- [azahar-dex.inc](azahar-dex.inc) handles party, PC and bag requests between frames. The game must be in a supported state. Importing the matching update enables the corresponding integration.
- [azahar-vk.inc](azahar-vk.inc) presents through an off-screen Vulkan device. The asynchronous option can add one frame of latency. The Minecraft renderer remains independent.

The worker owns its graphics device. Use Alt + 1 to check the active renderer. Alt + 2 toggles local frame timing logs. Compare the same scene and resolution after the shader cache has warmed up. Back up the entire profile before changing cores. Use a disposable copy for tests.
