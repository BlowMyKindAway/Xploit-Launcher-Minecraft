# Shared launcher version lookup for the build/release scripts.
# launcher/gradle.properties is the single source of truth; nothing else
# should hardcode a version. Dot-source this file:
#   . (Join-Path $root "scripts\version.ps1")
#   $version = Get-LauncherVersion -Root $root

function Get-LauncherVersion {
    param(
        [Parameter(Mandatory = $true)][string]$Root
    )

    $props = Join-Path $Root "launcher\gradle.properties"
    if (-not (Test-Path $props)) {
        throw "Cannot read launcher version: $props not found"
    }

    $match = Select-String -Path $props -Pattern '^\s*version\s*=\s*(.+?)\s*$' | Select-Object -First 1
    if (-not $match) {
        throw "No 'version=...' entry in $props"
    }

    # Inno Setup's VersionInfoVersion and the git tag both need x.y.z, so fail
    # loudly instead of producing a bogus release.
    $version = $match.Matches[0].Groups[1].Value.Trim()
    if ($version -notmatch '^\d+(\.\d+){1,3}$') {
        throw "Launcher version '$version' is not numeric (x.y.z)"
    }

    return $version
}
