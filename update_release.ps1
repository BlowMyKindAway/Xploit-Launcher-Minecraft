param(
    [switch]$Build
)

$ErrorActionPreference = "Stop"

$root  = Split-Path -Parent $MyInvocation.MyCommand.Path
$gh    = "C:\Program Files\GitHub CLI\gh.exe"
$repo  = "BlowMyKindAway/Xploit-Launcher-Minecraft"
$zip   = Join-Path $root "dist\XploitLauncher-win64.zip"
$setup = Join-Path $root "dist\XploitLauncher-setup.exe"

# Launcher version: single source of truth is launcher/gradle.properties.
. (Join-Path $root "scripts\version.ps1")
$version = Get-LauncherVersion -Root $root
$tag = "v$version"

# Optional: rebuild dist + installer first so the release never uploads stale files.
if ($Build) {
    Write-Host "Building distribution and installer..."
    & (Join-Path $root "build_setup.ps1")
}

foreach ($file in @($zip, $setup)) {
    if (-not (Test-Path $file)) {
        throw "Missing release asset: $file - run build_setup.ps1 (or pass -Build)"
    }
}
if (-not (Test-Path $gh)) {
    throw "GitHub CLI not found at $gh"
}

Write-Host "Releasing $tag"
Write-Host "  $zip"
Write-Host "  $setup"

& $gh release delete $tag --repo $repo --yes 2>$null
& $gh release create $tag $zip $setup --repo $repo --title "XploitLauncher $tag" --notes "Custom Minecraft Launcher. Run XploitLauncher-setup.exe to install, or extract the zip for the portable build."

if ($LASTEXITCODE -ne 0) {
    throw "gh release create failed with exit code $LASTEXITCODE"
}
Write-Host "Released $tag with the installer and portable zip."
