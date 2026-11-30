# ⚡ XploitLauncher — Minecraft Launcher

A fast, modern Minecraft launcher with a JavaFX UI. Custom accounts, version
management, mods and modpacks — packaged as a single Windows installer.

---

## ⬇️ Download & Install (Windows)

**You do not need to install Java.** The launcher ships with its own runtime.

1. Open the **[latest release](https://github.com/BlowMyKindAway/Xploit-Launcher-Minecraft/releases/latest)**
2. Download **`XploitLauncher-setup.exe`**
3. Run it → **Next → Install**
4. Start **XploitLauncher** from the Start Menu or the desktop shortcut

> Windows SmartScreen / antivirus may warn because the installer is not code-signed.
> Choose **More info → Run anyway**.

Prefer no installer? The same release also has **`XploitLauncher-win64.zip`** —
extract it anywhere and run `XploitLauncher.exe`.

| Requirement | Notes |
|---|---|
| OS | Windows 10 / 11 (64-bit) |
| Java | Not required — bundled with the launcher |
| Internet | Needed the first time you play a version (game files download on demand) |

---

## 🎮 Using the launcher

1. **Login** — Premium account or offline mode.
2. **Select version** — Vanilla, Forge, Fabric or Quilt.
3. **Configure RAM** — Settings → Java.
4. **Play** — the launcher downloads the required assets and starts the game.

Your settings, accounts and game files live in:

```
%APPDATA%\.tlauncher\        launcher settings & logs
%APPDATA%\.minecraft\        game directory (versions, mods, saves)
```

### Mods

Put mod `.jar` files into `%APPDATA%\.minecraft\mods\` (Forge / Fabric / Quilt
depending on the selected version).

---

## 🐛 Troubleshooting

**The installer/exe does not start**
- Right-click → **Properties** → **Unblock** (if Windows marked it as downloaded from the internet).
- Allow it in Windows Defender / antivirus, then run again.

**The launcher opens but a version will not start**
- Make sure the selected version has finished downloading.
- Check logs in `%APPDATA%\.tlauncher\logs\`.
- Lower the allocated RAM in Settings → Java.

**Game crashes on launch**
- Update your graphics drivers.
- Try the "recommended" Java runtime in Settings → Java.

---

## 🛠️ Building from source (developers)

Requirements: **JDK 21** (tested with Eclipse Adoptium) and Windows for packaging.

```bat
:: portable build + single-file installer -> dist\
build_setup.ps1

:: debug run from the sources
gradlew :bootstrap:exportRunClasspath
run.bat
```

`build_setup.ps1` creates:

| Output | What it is |
|---|---|
| `dist\XploitLauncher\` | Portable app folder (exe + jars + bundled JRE) |
| `dist\XploitLauncher-win64.zip` | Portable zip |
| `dist\XploitLauncher-setup.exe` | **Single-file installer** (what users download) |

Publishing a release (uploads both assets, version is read from
`launcher/gradle.properties`):

```bat
update_release.ps1 -Build
```

Packaging needs [Inno Setup 6](https://jrsoftware.org/isinfo.php)
(`winget install --id JRSoftware.InnoSetup -e`).

### Project layout

| Path | Description |
|---|---|
| `launcher` | Main launcher UI (JavaFX 21) |
| `bootstrap` | Startup/bootstrap logic |
| `bridge` | Bridge between launcher and game |
| `common`, `utils` | Shared models and helpers |
| `dbus-java-transport-junixsocket` | Linux DBus transport |
| `packages/installer` | Inno Setup installer (used by `build_setup.ps1`) |
| `packages/portable` | Portable build packaging |
| `packages/dmg` | macOS DMG packaging (not used for Windows releases) |
| `scripts` | Dev helper scripts |

Useful Gradle tasks: `gradlew build`, `gradlew :launcher:build`,
`gradlew :bootstrap:exportRunClasspath`, `gradlew clean`.

---

## 📜 License

See [LICENSE.txt](LICENSE.txt).
