#Requires -Version 5.1
<#
.SYNOPSIS
    Builds libZeroTierOneJNI.so from upstream ZeroTier sources and drops it into
    core/src/main/jniLibs/<abi>/ so Gradle packages it.

.EXAMPLE
    .\scripts\build-native.ps1 -Ndk "C:\Android\Sdk\ndk\28.0.13004108" -Abi arm64-v8a

.EXAMPLE
    .\scripts\build-native.ps1 -Ndk $env:ANDROID_NDK_HOME -Abi "arm64-v8a","armeabi-v7a","x86_64"
#>
param(
    [Parameter(Mandatory = $false)]
    [string]$Ndk = $env:ANDROID_NDK_HOME,

    [string[]]$Abi = @("arm64-v8a"),

    [string]$Tag = "v1.16.2",

    [int]$MinSdk = 26,

    [switch]$Clean,

    [switch]$SkipFetch
)

$ErrorActionPreference = "Stop"

$root = Split-Path -Parent $PSScriptRoot
$vendor = Join-Path $root "third_party\ZeroTierOne"
$jniLibs = Join-Path $root "core\src\main\jniLibs"

if (-not $Ndk) {
    throw "Android NDK path is required. Pass -Ndk or set ANDROID_NDK_HOME."
}
if (-not (Test-Path $Ndk)) {
    throw "NDK not found at $Ndk"
}

$toolchain = Join-Path $Ndk "build\cmake\android.toolchain.cmake"
if (-not (Test-Path $toolchain)) {
    throw "Missing CMake toolchain file: $toolchain"
}

if (-not (Get-Command cmake -ErrorAction SilentlyContinue)) {
    throw "cmake is not in PATH. Install it with Android Studio (SDK Tools > CMake) or from cmake.org."
}

if (-not $SkipFetch -and -not (Test-Path (Join-Path $vendor "node\Node.cpp"))) {
    Write-Host "Fetching ZeroTierOne $Tag ..." -ForegroundColor Cyan
    if (Test-Path $vendor) { Remove-Item -Recurse -Force $vendor }
    New-Item -ItemType Directory -Force -Path (Split-Path -Parent $vendor) | Out-Null
    git clone --depth 1 --branch $Tag https://github.com/zerotier/ZeroTierOne.git $vendor
    if ($LASTEXITCODE -ne 0) { throw "git clone failed" }
}

foreach ($arch in $Abi) {
    Write-Host "Building ZeroTierOneJNI for $arch (minSdk $MinSdk)" -ForegroundColor Cyan

    $buildDir = Join-Path $root "build-native\$arch"
    if ($Clean -and (Test-Path $buildDir)) {
        Remove-Item -Recurse -Force $buildDir
    }
    New-Item -ItemType Directory -Force -Path $buildDir | Out-Null

    $cmakeArgs = @(
        "-S", (Join-Path $root "native"),
        "-B", $buildDir,
        "-G", "Ninja",
        "-DCMAKE_TOOLCHAIN_FILE=$toolchain",
        "-DANDROID_ABI=$arch",
        "-DANDROID_PLATFORM=android$MinSdk",
        "-DCMAKE_BUILD_TYPE=Release",
        "-DZT_SOURCE_DIR=$vendor",
        "-DANDROID_STL=c++_shared"
    )

    & cmake @cmakeArgs
    if ($LASTEXITCODE -ne 0) { throw "cmake configure failed for $arch" }

    & cmake --build $buildDir --target ZeroTierOneJNI --parallel
    if ($LASTEXITCODE -ne 0) { throw "cmake build failed for $arch" }

    $candidates = Get-ChildItem -Path $buildDir -Recurse -Filter "libZeroTierOneJNI.so" |
        Sort-Object LastWriteTime -Descending
    if (-not $candidates) { throw "libZeroTierOneJNI.so was not produced for $arch" }

    $targetDir = Join-Path $jniLibs $arch
    New-Item -ItemType Directory -Force -Path $targetDir | Out-Null
    Copy-Item $candidates[0].FullName (Join-Path $targetDir "libZeroTierOneJNI.so") -Force
    Write-Host "  -> $targetDir\libZeroTierOneJNI.so" -ForegroundColor Green
}

Write-Host ""
Write-Host "Done. Rebuild the app: .\gradlew :app:assembleDebug" -ForegroundColor Green

