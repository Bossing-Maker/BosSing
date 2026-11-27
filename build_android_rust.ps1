param(
    [string[]]$Abis = @("arm64-v8a", "armeabi-v7a"),
    [switch]$CheckHost,
    [switch]$TestHost,
    [switch]$SkipAndroid
)

$ErrorActionPreference = "Stop"

$projectRoot = $PSScriptRoot
if (-not $projectRoot) {
    $projectRoot = Split-Path -Parent $MyInvocation.MyCommand.Path
}

# Locate Android NDK
$candidateNdks = @(
    $env:ANDROID_NDK_HOME,
    $env:NDK_HOME,
    "E:\Android\Sdk\ndk\28.2.13676358"
) | Where-Object { $_ -and (Test-Path $_) }

if (-not $candidateNdks) {
    $sdkNdkDirs = @("E:\Android\Sdk\ndk", (Join-Path $env:LOCALAPPDATA "Android\Sdk\ndk")) | Where-Object { Test-Path $_ }
    foreach ($dir in $sdkNdkDirs) {
        $latest = Get-ChildItem -Path $dir -Directory | Sort-Object Name -Descending | Select-Object -First 1
        if ($latest) {
            $candidateNdks += $latest.FullName
        }
    }
}

$ndkPath = $candidateNdks | Select-Object -First 1
if (-not $ndkPath -and -not $SkipAndroid) {
    throw "Android NDK not found. Set ANDROID_NDK_HOME or install NDK under E:\Android\Sdk\ndk."
}

if ($ndkPath) {
    $env:ANDROID_NDK_HOME = $ndkPath
    $env:NDK_HOME = $ndkPath
}

# Ensure Cargo & Rust tools are on PATH
$cargoBin = Join-Path $env:USERPROFILE ".cargo\bin"
if (Test-Path $cargoBin) {
    $env:PATH = "$cargoBin;$env:PATH"
}

$rustDir = Join-Path $projectRoot "rust_core"
$jniLibsDir = Join-Path $projectRoot "app\src\main\jniLibs"

Push-Location $rustDir
try {
    if ($CheckHost) {
        Write-Host "[Rust Host] Running cargo check..." -ForegroundColor Cyan
        cargo check
        if ($LASTEXITCODE -ne 0) {
            throw "cargo check failed with exit code $LASTEXITCODE"
        }
    }

    if ($TestHost) {
        Write-Host "[Rust Host] Running cargo test..." -ForegroundColor Cyan
        cargo test
        if ($LASTEXITCODE -ne 0) {
            throw "cargo test failed with exit code $LASTEXITCODE"
        }
    }

    if (-not $SkipAndroid) {
        Write-Host "==========================================================" -ForegroundColor Cyan
        Write-Host " Building librust_core.so for Android ABIs: $($Abis -join ', ')" -ForegroundColor Cyan
        Write-Host " NDK: $ndkPath" -ForegroundColor Cyan
        Write-Host " Output: $jniLibsDir" -ForegroundColor Cyan
        Write-Host "==========================================================" -ForegroundColor Cyan

        $stopwatch = [System.Diagnostics.Stopwatch]::StartNew()
        $ndkArgs = @()
        foreach ($abi in $Abis) {
            $ndkArgs += @("-t", $abi)
        }
        $ndkArgs += @("-o", $jniLibsDir, "build", "--release")

        & cargo ndk @ndkArgs
        if ($LASTEXITCODE -ne 0) {
            throw "cargo ndk failed with exit code $LASTEXITCODE"
        }

        foreach ($abi in $Abis) {
            $libPath = Join-Path $jniLibsDir "$abi\librust_core.so"
            if (-not (Test-Path $libPath)) {
                throw "Expected Android native library missing: $libPath"
            }
            $info = Get-Item $libPath
            if ($info.Length -lt 1000) {
                throw "Generated Android native library looks invalid ($($info.Length) bytes): $libPath"
            }
            Write-Host "  [VERIFIED] $abi/librust_core.so ($($info.Length) bytes)" -ForegroundColor Green
        }

        $stopwatch.Stop()
        Write-Host "[SUCCESS] Android Rust libraries built in $([math]::Round($stopwatch.Elapsed.TotalSeconds, 2))s" -ForegroundColor Green
    }
} finally {
    Pop-Location
}
