param(
    [switch]$SkipDist
)

$ErrorActionPreference = "Stop"

$root     = Split-Path -Parent $MyInvocation.MyCommand.Path
$distDir  = Join-Path $root "dist\XploitLauncher"
$iss      = Join-Path $root "packages\installer\xploit-dist.iss"
$outExe   = Join-Path $root "dist\XploitLauncher-setup.exe"

# Launcher version: single source of truth is launcher/gradle.properties.
. (Join-Path $root "scripts\version.ps1")
$appVer = Get-LauncherVersion -Root $root

# 1. Rebuild the portable distribution (exe + jars + libraries + JRE)
if (-not $SkipDist) {
    Write-Host "Building distribution..."
    # Runs in-process; $ErrorActionPreference stops on failure, so no exit-code
    # check here ($LASTEXITCODE is only meaningful for external programs).
    & (Join-Path $root "build_dist.ps1")
}

if (-not (Test-Path (Join-Path $distDir "XploitLauncher.exe"))) {
    throw "Distribution not found at $distDir - run build_dist.ps1 first"
}

# 2. Locate the Inno Setup compiler
$iscc = @(
    "$env:LOCALAPPDATA\Programs\Inno Setup 6\ISCC.exe",
    "${env:ProgramFiles(x86)}\Inno Setup 6\ISCC.exe",
    "$env:ProgramFiles\Inno Setup 6\ISCC.exe"
) | Where-Object { Test-Path $_ } | Select-Object -First 1

if (-not $iscc) {
    throw "ISCC.exe not found. Install Inno Setup 6: winget install --id JRSoftware.InnoSetup -e"
}

# 3. Compile the single setup exe
Write-Host "Compiling installer for version $appVer..."
& $iscc "/DSourceDir=$distDir" "/DOutDir=$(Join-Path $root 'dist')" "/DAppVer=$appVer" $iss
if ($LASTEXITCODE -ne 0) { throw "ISCC failed with exit code $LASTEXITCODE" }

$size = [Math]::Round((Get-Item $outExe).Length / 1MB, 1)
Write-Host ""
Write-Host "=== XploitLauncher Setup ==="
Write-Host "File: $outExe"
Write-Host "Version: $appVer"
Write-Host "Size: $size MB"
