# Rebuild script for rust_core targeting Android
param(
    [string]$BuildMode = "release"
)

$ErrorActionPreference = "Stop"

# Determine project root safely using $PSScriptRoot
$projectRoot = $PSScriptRoot
if (-not $projectRoot) {
    $projectRoot = Split-Path -Parent $MyInvocation.MyCommand.Path
}

# Android NDK configuration
$ndkPath = "E:\Android\Sdk\ndk\28.2.13676358"
if (Test-Path $ndkPath) {
    $env:ANDROID_NDK_HOME = $ndkPath
    $env:NDK_HOME = $ndkPath
}

# Ensure Cargo & Rust tools are available in PATH
$cargoBin = Join-Path $env:USERPROFILE ".cargo\bin"
if (Test-Path $cargoBin) {
    $env:PATH = "$cargoBin;$env:PATH"
}

Write-Host "==========================================================" -ForegroundColor Cyan
Write-Host " Building rust_core with cargo-ndk (Mode: $BuildMode)       " -ForegroundColor Cyan
Write-Host "==========================================================" -ForegroundColor Cyan

$rustDir = Join-Path $projectRoot "rust_core"
$jniLibsDir = Join-Path $projectRoot "app\src\main\jniLibs"

Push-Location $rustDir

try {
    if ($BuildMode -eq "dev") {
        # Dev mode: arm64-v8a target only for ultra-fast iteration (~5s)
        cargo ndk -t arm64-v8a -o "$jniLibsDir" build --release
    } else {
        # Release mode: all 3 production ABIs
        cargo ndk -t arm64-v8a -t armeabi-v7a -t x86_64 -o "$jniLibsDir" build --release
    }

    if ($LASTEXITCODE -ne 0) {
        throw "cargo ndk failed with exit code $LASTEXITCODE"
    }

    Write-Host "`n[SUCCESS] rust_core rebuilt successfully ($BuildMode)!" -ForegroundColor Green
    Write-Host "Binaries updated in: $jniLibsDir`n" -ForegroundColor Green
} finally {
    Pop-Location
}
