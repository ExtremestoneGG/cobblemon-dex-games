#Requires -Version 7.2
[CmdletBinding()]
param(
    [ValidateRange(1,32)][int]$Jobs=3,
    [string]$MsysRoot=$env:MSYS2_ROOT,
    [string]$CoreDirectory,
    [string]$AzaharCore,
    [switch]$CheckOnly
)
$ErrorActionPreference='Stop'
$root=(Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$upstream=Join-Path $root 'build/upstream'
$local=Join-Path $root 'build/local-cores'
$oldPath=$env:Path
$oldCores=$env:DEXGAMES_CORES
$oldFlags=$env:CARGO_ENCODED_RUSTFLAGS

function Invoke-Tool([string]$Tool,[string[]]$Arguments) {
    & $Tool @Arguments
    if ($LASTEXITCODE -ne 0) { throw "$Tool failed with exit code $LASTEXITCODE" }
}
function Get-PinnedSource([string]$Name,[string]$Project,[string]$Revision) {
    $dir=Join-Path $upstream $Name
    $url="https://github.com/$Project.git"
    if (!(Test-Path -LiteralPath $dir)) {
        Invoke-Tool git @('init','-q',$dir)
        Invoke-Tool git @('-C',$dir,'remote','add','origin',$url)
    }
    if (!(Test-Path -LiteralPath "$dir/.git") -or (git -C $dir remote get-url origin) -ne $url) {
        throw "Unexpected build checkout for $Name. Use a new workspace."
    }
    $head=git -C $dir rev-parse --verify -q HEAD
    if (!$head) {
        Invoke-Tool git @('-C',$dir,'fetch','--no-tags','--depth=1','origin',$Revision)
        Invoke-Tool git @('-C',$dir,'checkout','--detach',$Revision)
    }
    if ((git -C $dir rev-parse HEAD) -ne $Revision) { throw "Unexpected revision in $dir" }
    Write-Host "$Name at $Revision"
}
function Build-Libretro {
    if (!$MsysRoot) {throw 'Pass -MsysRoot with the MSYS2 installation directory.'}
    $ucrt=Join-Path $MsysRoot 'ucrt64/bin'
    foreach($exe in 'cmake','ninja','gcc','g++','mingw32-make'){
        if(!(Test-Path -LiteralPath "$ucrt/$exe.exe")){throw "Missing UCRT64 tool $exe"}
    }
    Get-PinnedSource mgba libretro/mgba 0756cfb071bf1031b60777cfa02efa360a015c32
    Get-PinnedSource desmume libretro/desmume 95b4d798731caa809125b6c3c11d17cc332ff6ef
    $env:Path="$ucrt;$MsysRoot/usr/bin;$oldPath"
    # MinGW needs the UCRT floating-point environment pulled in before libmingwex.
    $flags=@(
        '-DCMAKE_BUILD_TYPE=Release', '-DBUILD_LIBRETRO=ON', '-DBUILD_QT=OFF',
        '-DBUILD_SDL=OFF', '-DBUILD_GL=OFF', '-DBUILD_GLES2=OFF',
        '-DBUILD_GLES3=OFF', '-DBUILD_SHARED=OFF', '-DBUILD_STATIC=ON',
        '-DUSE_DISCORD_RPC=OFF', '-DUSE_FFMPEG=OFF', '-DUSE_MINIZIP=OFF',
        '-DUSE_LIBZIP=OFF', '-DUSE_SQLITE3=OFF', '-DUSE_LUA=OFF',
        '-DUSE_ZLIB=OFF', '-DUSE_PNG=OFF', '-DUSE_LZMA=OFF',
        '-DUSE_ELF=OFF', '-DUSE_JSON_C=OFF', '-DUSE_FREETYPE=OFF',
        '-DCMAKE_SHARED_LINKER_FLAGS=-static', '-DSKIP_LIBRARY=ON', '-DUSE_EPOXY=OFF'
    )
    try {
        Invoke-Tool "$ucrt/cmake.exe" (@('-S',"$upstream/mgba",'-B',"$upstream/obj-mgba",'-G','Ninja')+$flags)
        Invoke-Tool "$ucrt/cmake.exe" @('--build',"$upstream/obj-mgba",'--target','mgba_libretro','--parallel',"$Jobs")
        Copy-Item -LiteralPath "$upstream/obj-mgba/mgba_libretro.dll" -Destination $local -Force
        $ds="$upstream/desmume/desmume/src/frontend/libretro"
        Invoke-Tool "$ucrt/mingw32-make.exe" @('-C',$ds,"-j$Jobs",'platform=win','LDFLAGS=-static -Wl,--undefined=__mingw_fe_dfl_env')
        Copy-Item -LiteralPath "$ds/desmume_libretro.dll" -Destination $local -Force
    } finally { $env:Path=$oldPath }
}
function Build-Azahar {
    if ($AzaharCore) {
        Copy-Item -LiteralPath $AzaharCore -Destination "$local/azahar_dex25.dll" -Force
        return
    }
    Get-Command cl.exe,cmake.exe,ninja.exe | Out-Null
    Get-PinnedSource azahar azahar-emu/azahar 5f885223e336d9059835cc37255a3999f7dcb042
    $src="$upstream/azahar"
    Invoke-Tool git @('-C',$src,'submodule','update','--init','--recursive')
    Invoke-Tool node @('tools/azahar-video.mjs',$src)
    $flags=@(
        '-DCMAKE_BUILD_TYPE=Release', '-DENABLE_LIBRETRO=ON', '-DENABLE_QT=OFF',
        '-DENABLE_SDL2=OFF', '-DENABLE_VULKAN=ON', '-DENABLE_OPENGL=ON',
        '-DENABLE_ROOM=OFF', '-DENABLE_ROOM_STANDALONE=OFF', '-DENABLE_TESTS=OFF',
        '-DENABLE_CUBEB=OFF', '-DENABLE_OPENAL=OFF', '-DENABLE_FFMPEG=OFF',
        '-DENABLE_WEB_SERVICE=OFF', '-DENABLE_DISCORD_RPC=OFF', '-DENABLE_LIBUSB=OFF',
        '-DCITRA_WARNINGS_AS_ERRORS=OFF'
    )
    Invoke-Tool cmake.exe (@('-S',$src,'-B',"$upstream/obj-azahar",'-G','Ninja')+$flags)
    Invoke-Tool cmake.exe @('--build',"$upstream/obj-azahar",'--target','citra_libretro','--parallel',"$Jobs")
    Copy-Item -LiteralPath "$upstream/obj-azahar/bin/Release/azahar_libretro.dll" -Destination "$local/azahar_dex25.dll" -Force
}
Push-Location $root
try {
    if (!$IsWindows -or ![Environment]::Is64BitProcess) {throw 'Use 64-bit PowerShell on Windows x64.'}
    Get-Command git,java,cargo,dotnet,gradle.bat,node | Out-Null
    if (!$CheckOnly -and !$CoreDirectory) {
        if (!$AzaharCore) { Get-Command cl.exe,cmake.exe,ninja.exe | Out-Null }
        New-Item -Type Directory -Force -Path $local,$upstream | Out-Null
        Build-Libretro
        Build-Azahar
        $CoreDirectory=$local
    }
    $flags=@("--remap-path-prefix=$root=/dexgames")
    $registry=if($env:CARGO_HOME){$env:CARGO_HOME}else{Join-Path $HOME '.cargo'}
    $flags+="--remap-path-prefix=$registry=/cargo"
    $env:CARGO_ENCODED_RUSTFLAGS=$flags -join [char]31
    Invoke-Tool cargo @('test','--locked','--manifest-path','native/Cargo.toml')
    Invoke-Tool cargo @('build','--release','--locked','--manifest-path','native/Cargo.toml')
    New-Item -Type Directory -Force -Path build/jni/native | Out-Null
    Copy-Item -LiteralPath native/target/release/cobbleverse_native.dll -Destination build/jni/native -Force
    $adapter='tools/BlackLink/CobbleGames.Black.csproj'
    Invoke-Tool dotnet @('restore',$adapter,'--locked-mode')
    Invoke-Tool dotnet @('build',$adapter,'-c','Release','--no-restore')
    if($CheckOnly) {
        Invoke-Tool gradle.bat @('--no-daemon','--console=plain','-PverificationOnly','check')
    } else {
        $env:DEXGAMES_CORES=(Resolve-Path -LiteralPath $CoreDirectory).Path
        Invoke-Tool gradle.bat @('--no-daemon','--console=plain','-PsourceBuilt','build')
        Get-ChildItem build/libs -File -Filter 'dexgames-*.jar' | Get-FileHash -Algorithm SHA256
    }
} finally {
    $env:Path=$oldPath
    $env:DEXGAMES_CORES=$oldCores
    $env:CARGO_ENCODED_RUSTFLAGS=$oldFlags
    Pop-Location
}
