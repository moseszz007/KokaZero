#Requires -Version 5.1
<#
.SYNOPSIS
    Builds libZeroTierOneJNI.so from upstream ZeroTier sources and drops it into
    core/src/main/jniLibs/<abi>/ so Gradle packages it.

.DESCRIPTION
    We do not use upstream's top-level CMake project: it is wired for vcpkg,
    OpenSSL and the full daemon (controller + HTTP control plane), none of which
    a mobile client needs. native/CMakeLists.txt compiles the node core plus the
    com.zerotier.sdk JNI wrapper directly, which is what the official Android app
    ships as well.

.EXAMPLE
    .\scripts\build-native.ps1 -Ndk "D:\Android\Sdk\ndk\28.2.13676358" -Abi arm64-v8a

.EXAMPLE
    .\scripts\build-native.ps1 -Ndk $env:ANDROID_NDK_HOME -Abi "arm64-v8a","armeabi-v7a"
#>
param(
    [Parameter(Mandatory = $false)]
    [string]$Ndk = $env:ANDROID_NDK_HOME,

    [string[]]$Abi = @("arm64-v8a"),

    # Branch or tag of zerotier/ZeroTierOne. "dev" carries the CMake-friendly
    # layout; tag 1.16.2 is the same engine version.
    [string]$Ref = "dev",

    [int]$MinSdk = 26,

    [switch]$Clean,

    [switch]$SkipFetch
)

# git and cmake write progress to stderr; PowerShell 5.1 turns that into
# terminating errors, so we check exit codes explicitly instead.
$ErrorActionPreference = "Continue"

$root = Split-Path -Parent $PSScriptRoot
$vendor = Join-Path $root "third_party\ZeroTierOne"
$jniLibs = Join-Path $root "core\src\main\jniLibs"

# The NDK toolchain chokes on non-ASCII paths (clang receives a mangled file
# name), so fail early with a clear message instead of a cryptic one.
if ($root -match '[^\x00-\x7F]') {
    throw "Project path contains non-ASCII characters ($root). Build from an ASCII path, e.g. D:\KokaZero."
}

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
    throw "cmake is not in PATH. Install it with Android Studio (SDK Tools > CMake) or add <sdk>\cmake\<ver>\bin to PATH."
}

if (-not $SkipFetch -and -not (Test-Path (Join-Path $vendor "node\Node.cpp"))) {
    Write-Host "Fetching ZeroTierOne $Ref ..." -ForegroundColor Cyan
    if (Test-Path $vendor) { Remove-Item -Recurse -Force $vendor }
    New-Item -ItemType Directory -Force -Path (Split-Path -Parent $vendor) | Out-Null
    git clone --depth 1 --branch $Ref https://github.com/zerotier/ZeroTierOne.git $vendor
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
        "-DANDROID_PLATFORM=$MinSdk",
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
    Write-Host ("  -> {0} ({1:N1} MB)" -f $targetDir, ($candidates[0].Length / 1MB)) -ForegroundColor Green
}

Write-Host ""
Write-Host "Done. Rebuild the app: .\gradlew :app:assembleDebug" -ForegroundColor Green
