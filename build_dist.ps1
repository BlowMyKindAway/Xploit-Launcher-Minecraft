$ErrorActionPreference = "Stop"

$baseDir = "E:\asrar\projects\XploitLauncher\packages\portable\build\portableBase\develop"
$jreDir  = "E:\asrar\projects\XploitLauncher\packages\portable\build\xploit-jre"
$distDir = "E:\asrar\projects\XploitLauncher\dist\XploitLauncher"
$zipOut  = "E:\asrar\projects\XploitLauncher\dist\XploitLauncher-win64.zip"

# Clean and create dist
if (Test-Path $distDir) { Remove-Item -Recurse -Force $distDir }
if (Test-Path $zipOut)  { Remove-Item -Force $zipOut }
New-Item -ItemType Directory -Force $distDir | Out-Null

# Copy portable base (exe, bootstrap.jar, launcher.jar, libraries)
Write-Host "Copying portable base..."
Copy-Item -Path "$baseDir\*" -Destination $distDir -Recurse -Force

# Rename LL.exe → XploitLauncher.exe
Rename-Item "$distDir\LL.exe" "XploitLauncher.exe"
# Remove debug symbols (not needed in distribution)
Remove-Item "$distDir\LL.pdb" -ErrorAction SilentlyContinue
# Remove source
Remove-Item "$distDir\src" -Recurse -ErrorAction SilentlyContinue

# Update stubLauncher.args to reference XploitLauncher.exe + bundled launcher & no-overwrite flags.
# NOTE: must be written WITHOUT a BOM. The native stub prepends the BOM to the first
# argument, which makes the JVM fail with "Could not find or load main class".
$stubArgs = @"
-Dtlauncher.bootstrap.restartExec=XploitLauncher.exe
-Dtlauncher.bootstrap.ignoreUpdate=true
-Dtlauncher.bootstrap.ignoreSelfUpdate=true
-Dtlauncher.bootstrap.targetJar=launcher/launcher.jar
-Dtlauncher.bootstrap.targetLibFolder=launcher/libraries
-Xmx64M
-jar
launcher/bootstrap.jar
"@
[System.IO.File]::WriteAllText((Join-Path $distDir "stubLauncher.args"), $stubArgs, (New-Object System.Text.UTF8Encoding($false)))

# Copy JRE into jre/x64/ (LL.exe looks for jre/<arch>/bin/java.exe)
Write-Host "Copying JRE..."
New-Item -ItemType Directory -Force "$distDir\jre\x64" | Out-Null
Copy-Item -Path "$jreDir\*" -Destination "$distDir\jre\x64" -Recurse -Force

# Create zip
Write-Host "Creating zip..."
if (Test-Path $zipOut) { Remove-Item -Force $zipOut }
Compress-Archive -Path $distDir -DestinationPath $zipOut -CompressionLevel Optimal

# Report sizes
$exeSize = (Get-Item "$distDir\XploitLauncher.exe").Length / 1MB
$jreSize = (Get-ChildItem -Recurse "$distDir\jre" | Measure-Object -Property Length -Sum).Sum / 1MB
$launcherSize = (Get-Item "$distDir\launcher\launcher.jar").Length / 1MB
$bootstrapSize = (Get-Item "$distDir\launcher\bootstrap.jar").Length / 1MB
$zipSize = (Get-Item $zipOut).Length / 1MB

Write-Host ""
Write-Host "=== XploitLauncher Distribution ==="
Write-Host "EXE:         $([Math]::Round($exeSize, 1)) MB"
Write-Host "Bootstrap:   $([Math]::Round($bootstrapSize, 1)) MB"
Write-Host "Launcher:    $([Math]::Round($launcherSize, 1)) MB"
Write-Host "JRE (x64):   $([Math]::Round($jreSize, 1)) MB"
Write-Host "ZIP total:   $([Math]::Round($zipSize, 1)) MB"
Write-Host "Output:      $zipOut"
Write-Host "Directory:   $distDir"
