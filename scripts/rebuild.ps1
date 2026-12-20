<#
.SYNOPSIS
    Compiles readable Java from ./zenith_src into smali, then rebuilds, aligns, signs, and verifies the APK.
.DESCRIPTION
    Workflow:
      1. Edit readable Java code in ./zenith_src/com/zenith/backend/*.java (or resources/hooks in ./apktool).
      2. Run .\scripts\rebuild.ps1
    Compile-only stubs live in ./zenith_src/stubs and are NEVER packaged into the APK.
#>
param(
    [string]$OutputApk = "",
    [string]$Keystore = "",
    [string]$KeystorePass = "android",
    [string]$KeyAlias = "androiddebugkey",
    [string]$KeyPass = "android",
    [switch]$SkipJava,
    [switch]$OverwriteOriginal,
    [switch]$Install
)

$ErrorActionPreference = "Stop"

$ProjectRoot = Split-Path -Parent $PSScriptRoot
$ApktoolDir = Join-Path $ProjectRoot "apktool"
$ApktoolJar = Join-Path (Split-Path -Parent $ProjectRoot) ".tools\apktool.jar"
$ZenithSrcDir = Join-Path $ProjectRoot "zenith_src\com\zenith\backend"
$StubsDir = Join-Path $ProjectRoot "zenith_src\stubs"
$SmaliTargetDir = Join-Path $ApktoolDir "smali_classes2\com\zenith\backend"

if (-not (Test-Path $ApktoolDir)) { throw "Decoded apktool directory not found: $ApktoolDir" }
if (-not (Test-Path $ApktoolJar)) { throw "apktool.jar not found: $ApktoolJar" }

$BuildToolsRoot = Join-Path $env:LOCALAPPDATA "Android\Sdk\build-tools"
$BuildToolsDir = Get-ChildItem -Path $BuildToolsRoot -Directory -ErrorAction SilentlyContinue |
    Sort-Object Name -Descending |
    Select-Object -First 1 -ExpandProperty FullName
if (-not $BuildToolsDir) { throw "Android SDK build-tools not found under: $BuildToolsRoot" }

$PlatformsRoot = Join-Path $env:LOCALAPPDATA "Android\Sdk\platforms"
$AndroidJar = Get-ChildItem -Path $PlatformsRoot -Directory -ErrorAction SilentlyContinue |
    Sort-Object Name -Descending |
    ForEach-Object { Join-Path $_.FullName "android.jar" } |
    Where-Object { Test-Path $_ } |
    Select-Object -First 1
if (-not $AndroidJar) { throw "Android SDK android.jar not found under: $PlatformsRoot" }

$ZipAlign = Join-Path $BuildToolsDir "zipalign.exe"
$ApkSigner = Join-Path $BuildToolsDir "apksigner.bat"
$D8Bat = Join-Path $BuildToolsDir "d8.bat"
if (-not $Keystore) {
    $LocalKeystore = Join-Path $ProjectRoot ".signing\debug.keystore"
    $Keystore = if ($env:ANIREVIVE_KEYSTORE -and (Test-Path $env:ANIREVIVE_KEYSTORE)) {
        $env:ANIREVIVE_KEYSTORE
    } elseif (Test-Path $LocalKeystore) {
        $LocalKeystore
    } else {
        Join-Path $env:USERPROFILE ".android\debug.keystore"
    }
}
if (-not (Test-Path $ZipAlign)) { throw "zipalign.exe not found: $ZipAlign" }
if (-not (Test-Path $ApkSigner)) { throw "apksigner.bat not found: $ApkSigner" }
if (-not (Test-Path $Keystore)) { throw "Keystore not found: $Keystore" }

if ($OverwriteOriginal) {
    $FinalApk = Join-Path $ProjectRoot "anilab_1.1.3_patched.apk"
} elseif ($OutputApk) {
    $FinalApk = if ([System.IO.Path]::IsPathRooted($OutputApk)) { $OutputApk } else { Join-Path $ProjectRoot $OutputApk }
} else {
    $FinalApk = Join-Path $ProjectRoot "anilab_1.1.3_patched_rebuilt.apk"
}

$BuildTemp = Join-Path $ProjectRoot ".build_tmp"
if (Test-Path $BuildTemp) { Remove-Item -Recurse -Force $BuildTemp }
New-Item -ItemType Directory -Force -Path $BuildTemp | Out-Null

try {
    if (-not $SkipJava -and (Test-Path $ZenithSrcDir)) {
        if (-not (Test-Path $D8Bat)) { throw "d8.bat not found: $D8Bat" }

        Write-Host "[1/5] Compiling readable Java from zenith_src/..." -ForegroundColor Cyan
        $ClassesDir = Join-Path $BuildTemp "classes"
        $StubClassesDir = Join-Path $BuildTemp "stub_classes"
        $DexDir = Join-Path $BuildTemp "dex"
        $SmaliOutDir = Join-Path $BuildTemp "smali_out"
        New-Item -ItemType Directory -Force -Path $ClassesDir, $StubClassesDir, $DexDir | Out-Null

        $StubFiles = @(Get-ChildItem -Path $StubsDir -Recurse -Filter "*.java" -File | Select-Object -ExpandProperty FullName)
        $SourceFiles = @(Get-ChildItem -Path $ZenithSrcDir -Filter "*.java" -File | Select-Object -ExpandProperty FullName)
        if ($SourceFiles.Count -eq 0) { throw "No .java files found in $ZenithSrcDir" }

        # Compile compile-only stubs separately so they never mix with output classes.
        $StubArgFile = Join-Path $BuildTemp "stubs.args"
        ($StubFiles | ForEach-Object { '"' + $_.Replace('\', '/') + '"' }) | Set-Content -Path $StubArgFile -Encoding ASCII
        & javac --release 11 -Xlint:-options -cp $AndroidJar -d $StubClassesDir "@$StubArgFile"
        if ($LASTEXITCODE -ne 0) { throw "javac (stubs) failed with exit code $LASTEXITCODE" }

        # Compile real Zenith Java sources against android.jar + stubs.
        $SrcArgFile = Join-Path $BuildTemp "sources.args"
        ($SourceFiles | ForEach-Object { '"' + $_.Replace('\', '/') + '"' }) | Set-Content -Path $SrcArgFile -Encoding ASCII
        $CompileCp = "$AndroidJar;$StubClassesDir"
        & javac --release 11 -Xlint:-options -encoding UTF-8 -cp $CompileCp -d $ClassesDir "@$SrcArgFile"
        if ($LASTEXITCODE -ne 0) { throw "javac (zenith_src) failed with exit code $LASTEXITCODE" }

        # Convert ONLY compiled zenith_src classes to classes.dex using d8.
        $ClassFiles = @(Get-ChildItem -Path $ClassesDir -Recurse -Filter "*.class" -File | Select-Object -ExpandProperty FullName)
        if ($ClassFiles.Count -eq 0) { throw "No compiled .class files produced." }
        $D8Jar = Join-Path $BuildTemp "zenith_classes.jar"
        & jar cf $D8Jar -C $ClassesDir .
        if ($LASTEXITCODE -ne 0) { throw "jar packaging failed with exit code $LASTEXITCODE" }
        & $D8Bat --min-api 23 --lib $AndroidJar --classpath $StubClassesDir --output $DexDir $D8Jar
        if ($LASTEXITCODE -ne 0) { throw "d8 failed with exit code $LASTEXITCODE" }

        # Wrap dex into a minimal zip and decode into smali with apktool.
        $DexZip = Join-Path $BuildTemp "zenith_dex.apk"
        & jar cf $DexZip -C $DexDir classes.dex
        if ($LASTEXITCODE -ne 0) { throw "jar dex wrap failed with exit code $LASTEXITCODE" }

        & java -jar $ApktoolJar d -f -r -o $SmaliOutDir $DexZip
        if ($LASTEXITCODE -ne 0) { throw "apktool dex decode failed with exit code $LASTEXITCODE" }

        $GeneratedSmaliDir = Join-Path $SmaliOutDir "smali\com\zenith\backend"
        if (-not (Test-Path $GeneratedSmaliDir)) {
            throw "Expected generated smali directory missing: $GeneratedSmaliDir"
        }

        # Replace ONLY smali files belonging to the classes compiled from zenith_src.
        New-Item -ItemType Directory -Force -Path $SmaliTargetDir | Out-Null
        foreach ($srcFile in $SourceFiles) {
            $base = [System.IO.Path]::GetFileNameWithoutExtension($srcFile)
            Get-ChildItem -Path $SmaliTargetDir -File | Where-Object {
                $_.Name -eq "$base.smali" -or $_.Name.StartsWith("$base`$")
            } | Remove-Item -Force
        }
        Copy-Item -Path (Join-Path $GeneratedSmaliDir "*.smali") -Destination $SmaliTargetDir -Force
        Write-Host "  Updated smali for $($SourceFiles.Count) Java source file(s)." -ForegroundColor DarkGreen
    } else {
        Write-Host "[1/5] Skipping Java compilation (-SkipJava)." -ForegroundColor DarkYellow
    }

    $UnsignedApk = Join-Path $BuildTemp "unsigned.apk"
    $AlignedApk = Join-Path $BuildTemp "aligned.apk"

    Write-Host "[2/5] Building APK with apktool..." -ForegroundColor Cyan
    & java -jar $ApktoolJar b $ApktoolDir -o $UnsignedApk
    if ($LASTEXITCODE -ne 0) { throw "apktool build failed with exit code $LASTEXITCODE" }

    Write-Host "[3/5] Aligning APK with zipalign..." -ForegroundColor Cyan
    & $ZipAlign -p -f 4 $UnsignedApk $AlignedApk
    if ($LASTEXITCODE -ne 0) { throw "zipalign failed with exit code $LASTEXITCODE" }

    Write-Host "[4/5] Signing APK with apksigner..." -ForegroundColor Cyan
    & $ApkSigner sign `
        --ks $Keystore `
        --ks-pass "pass:$KeystorePass" `
        --ks-key-alias $KeyAlias `
        --key-pass "pass:$KeyPass" `
        --out $FinalApk `
        $AlignedApk
    if ($LASTEXITCODE -ne 0) { throw "apksigner sign failed with exit code $LASTEXITCODE" }

    Write-Host "[5/5] Verifying signature..." -ForegroundColor Cyan
    & $ApkSigner verify --print-certs $FinalApk
    if ($LASTEXITCODE -ne 0) { throw "apksigner verify failed with exit code $LASTEXITCODE" }

    $item = Get-Item $FinalApk
    $hash = (Get-FileHash -Algorithm SHA256 $FinalApk).Hash.ToLower()
    Write-Host ""
    Write-Host "Rebuilt APK ready:" -ForegroundColor Green
    Write-Host "  Path:   $($item.FullName)"
    Write-Host "  Size:   $($item.Length) bytes"
    Write-Host "  SHA256: $hash"

    if ($Install) {
        $adb = Get-Command adb -ErrorAction SilentlyContinue
        if (-not $adb) {
            $adbFallback = Join-Path $env:LOCALAPPDATA "Android\Sdk\platform-tools\adb.exe"
            if (Test-Path $adbFallback) { $adb = Get-Item $adbFallback }
        }
        if (-not $adb) { throw "adb not found on PATH or in Android SDK platform-tools." }
        $adbPath = if ($adb.Source) { $adb.Source } else { $adb.FullName }
        Write-Host "[+] Installing via adb..." -ForegroundColor Cyan
        & $adbPath install -r $FinalApk
        if ($LASTEXITCODE -ne 0) { throw "adb install failed with exit code $LASTEXITCODE" }
    }
}
finally {
    if (Test-Path $BuildTemp) {
        Remove-Item -Recurse -Force $BuildTemp -ErrorAction SilentlyContinue
    }
}
