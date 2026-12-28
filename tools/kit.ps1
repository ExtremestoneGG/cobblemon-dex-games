# Build time only. The player does not need PowerShell or a .NET SDK.
$ErrorActionPreference='Stop'
$env:PSModulePath="$PSHOME\Modules;$env:PSModulePath"
Set-Location (Split-Path $PSScriptRoot)
$env:DOTNET_CLI_TELEMETRY_OPTOUT='1'
$dest=(New-Item -ItemType Directory -Force 'build/engines/native/dexgames/win-x64').FullName
$notices=(New-Item -ItemType Directory -Force 'build/engines/META-INF/dexgames').FullName
$dir=(New-Item -ItemType Directory -Force 'build/standalone/win-x64').FullName
$exe='CobbleGames.Black.exe'
$cores=@{
    '3ds/azahar_dex25.dll'='35247FCE4528A5CBFB2D41F8163B8530647BCABB3DC2BC64B3E0C0C0F9B9F58D'
    'mgba/mgba_libretro.dll'='DD729C90FC30688B220B8DDBC1FBFA6D51D07C8548BB948FC27F59126C62FD84'
    'ds/desmume_libretro.dll'='5157F86F7B8A515E60C5D2DB6C9DEA501CC9EF22DE846AD8FD570D913DB4E98C'
}
$built = Get-Content -Raw -LiteralPath 'build/verified-cores.json' | ConvertFrom-Json
foreach($part in $cores.Keys){
    $file=Split-Path -Leaf $part
    if(!$env:DEXGAMES_CORES){throw 'Set DEXGAMES_CORES to a directory of locally built cores. See docs/BUILD.md.'}
    $src=Join-Path $env:DEXGAMES_CORES $file
    $expected=if($built.$file){$built.$file}else{$cores[$part]}
    if((Get-FileHash -LiteralPath $src).Hash -ne $expected){throw "Unexpected hash for $file"}
    Copy-Item -LiteralPath $src -Destination "$dest/$file" -Force
    if((Get-FileHash -LiteralPath "$dest/$file").Hash -ne $expected){throw "Core changed while copying: $file"}
}
$runtime='10.0.12'
$inputs=@('tools/BlackLink/Program.cs','tools/BlackLink/GbaInventory.cs','tools/BlackLink/CobbleGames.Black.csproj','tools/BlackLink/packages.lock.json')
if(!(Test-Path -LiteralPath "$dir/$exe") -or (Get-Item $inputs | Where-Object LastWriteTimeUtc -gt (Get-Item "$dir/$exe").LastWriteTimeUtc)){
    & dotnet publish tools/BlackLink/CobbleGames.Black.csproj -c Release -r win-x64 --self-contained true -p:PublishSingleFile=true -p:UseAppHost=true -p:PublishTrimmed=true -p:EnableCompressionInSingleFile=true -p:IncludeNativeLibrariesForSelfExtract=true -p:DebugType=none -p:RuntimeFrameworkVersion=$runtime -p:RestorePackagesWithLockFile=false -p:NuGetLockFilePath="$dir/publish.lock" -o $dir
    if($LASTEXITCODE){throw 'Failed to build the save adapter'}
}
$nuget=if($env:NUGET_PACKAGES){$env:NUGET_PACKAGES}else{"$HOME/.nuget/packages"}
if((Get-FileHash -LiteralPath "$nuget/pkhex.core/26.12.2/lib/net10.0/PKHeX.Core.dll").Hash -ne '96FD7D875A23E5862DF110EDA0EA756083B3EC99019322233519967E17B58585'){throw 'PKHeX.Core hash mismatch'}
Copy-Item -LiteralPath "$dir/$exe" -Destination "$dest/$exe" -Force
[IO.File]::WriteAllText("$dest/$exe.sha256",(Get-FileHash -LiteralPath "$dest/$exe").Hash,[Text.Encoding]::ASCII)
foreach($entry in 'LICENSE.TXT','THIRD-PARTY-NOTICES.TXT'){
    Copy-Item -LiteralPath "$nuget/microsoft.netcore.app.runtime.win-x64/$runtime/$entry" -Destination "$notices/dotnet-$entry" -Force
}
foreach($f in $inputs){Copy-Item -LiteralPath $f -Destination $notices -Force}
foreach($f in 'mgba','desmume','pkhex','azahar','GPL-3.0-only','dependencies'){ Copy-Item -LiteralPath "tools/licenses/$f.txt" -Destination $notices -Force }
foreach($f in 'azahar-dex.inc','azahar-dex.md','azahar-vk.inc','azahar-video.mjs'){Copy-Item -LiteralPath "tools/$f" -Destination $notices -Force}
Copy-Item -LiteralPath 'LICENSE' -Destination "$notices/LICENSE.txt" -Force
Copy-Item -LiteralPath 'THIRD_PARTY.md' -Destination "$notices/THIRD_PARTY.md" -Force
Copy-Item -LiteralPath 'tools/kit.md' -Destination "$notices/README.md" -Force
Write-Output 'Dex Games | Local GBA, DS, 3DS and save adapter prepared'
