# ⚡ XploitLauncher — Minecraft Launcher

A fast, modern Minecraft launcher built on Java 21 with JavaFX UI.  
Supports custom accounts, version management, mods, and more.

---

## 📋 Requirements

| Requirement | Version |
|-------------|---------|
| Java JDK | **21+** (Eclipse Adoptium / OpenJDK recommended) |
| Gradle | **8+** (wrapper included — no install needed) |
| OS | Windows / Linux / macOS |
| RAM | 2 GB minimum (4 GB recommended) |

> **Download Eclipse Adoptium JDK 21:** https://adoptium.net/

---

## 🚀 Quick Start

### 1. Clone the repository

```bash
git clone https://github.com/asrarkhann116-ops/Xploit-Launcher-Minecraft.git
cd Xploit-Launcher-Minecraft
```

### 2. Build the project

```bash
# Windows
gradlew.bat build

# Linux / macOS
./gradlew build
```

### 3. Run the launcher

**Windows (double-click or CMD):**

```bat
run.bat
```

**Manual run (after build):**

```bash
# Windows
java -Dfile.encoding=UTF-8 -cp "@run_classpath.txt" net.xploitlauncher.bootstrap.BootstrapDebug --debug

# Linux / macOS
java -Dfile.encoding=UTF-8 -cp "@run_classpath.txt" net.xploitlauncher.bootstrap.BootstrapDebug --debug
```

---

## 🛠️ Build System

The project uses **Gradle** with Kotlin DSL (`build.gradle.kts`).  
All modules are included automatically via `settings.gradle.kts`.

### Project Modules

| Module | Description |
|--------|-------------|
| `launcher` | Main launcher UI (JavaFX 21) |
| `bootstrap` | Startup/bootstrap logic |
| `bridge` | Bridge between launcher and game |
| `common` | Shared utilities and models |
| `utils` | Helper utilities |
| `dbus-java-transport-junixsocket` | Linux DBus transport |
| `packages/dmg` | macOS DMG packaging |
| `packages/installer` | Windows installer packaging |
| `packages/portable` | Portable build packaging |

### Useful Gradle tasks

```bash
# Build all modules
./gradlew build

# Build only the launcher jar
./gradlew :launcher:build

# Clean all build artifacts
./gradlew clean

# Run with debug bootstrap
./gradlew :bootstrap:run
```

---

## 🎮 Using the Launcher

1. **Launch** — Run `run.bat` (Windows) or the equivalent command on Linux/macOS.
2. **Login** — Enter your Minecraft account credentials (Premium or offline mode).
3. **Select Version** — Choose your Minecraft version from the dropdown.
4. **Configure RAM** — Adjust memory allocation in Settings → Java.
5. **Play** — Hit the Play button. The launcher will download required assets automatically.

---

## ⚙️ Configuration

The launcher stores its config in your user home directory:

```
Windows:  %APPDATA%\XploitLauncher\
Linux:    ~/.config/XploitLauncher/
macOS:    ~/Library/Application Support/XploitLauncher/
```

You can customize:
- **Java path** — Point to any JDK installation.
- **Game directory** — Change where `.minecraft` is stored.
- **JVM arguments** — Add custom flags (e.g., `-XX:+UseG1GC`).
- **Window resolution** — Set custom game window size.

---

## 🧩 Mods & Modpacks

XploitLauncher supports:
- **Vanilla** Minecraft
- **Forge** modloader
- **Fabric** modloader
- **Quilt** modloader

Place mod `.jar` files in:
```
%APPDATA%\XploitLauncher\instances\<your-instance>\mods\
```

---

## 🐛 Troubleshooting

**Launcher won't start:**
- Confirm Java 21 is installed and `JAVA_HOME` is set correctly.
- Run `java -version` in a terminal — must show `21.x.x`.

**Build fails:**
- Run `./gradlew clean build --refresh-dependencies`.
- Ensure you have internet access (Gradle downloads dependencies on first build).

**Game crashes on launch:**
- Check logs at `%APPDATA%\XploitLauncher\logs\`.
- Try reducing allocated RAM in Settings.
- Verify your Minecraft version is fully downloaded.

**`run.bat` path error:**
- Edit `run.bat` and update `JAVA_HOME` to your actual JDK 21 install path.

---

## 📂 Project Structure

```
XploitLauncher/
├── launcher/           # Main JavaFX launcher application
├── bootstrap/          # Bootstrap & debug entry point
├── bridge/             # Game bridge layer
├── common/             # Shared models and utilities
├── utils/              # Helper utilities
├── buildSrc/           # Gradle build plugins (Kotlin)
├── gradle/             # Gradle wrapper files
├── packages/           # Platform-specific packaging
│   ├── dmg/            # macOS .dmg
│   ├── installer/      # Windows installer
│   └── portable/       # Portable ZIP
├── scripts/            # Build & deploy scripts
├── build.gradle.kts    # Root Gradle build file
├── settings.gradle.kts # Module definitions
├── gradle.properties   # Build configuration
├── run.bat             # Windows run script
└── README.md           # This file
```

---

## 📜 License

See [LICENSE.txt](LICENSE.txt) for details.

---

## 🤝 Contributing

Pull requests are welcome. For major changes, open an issue first.

```bash
# Fork → Clone → Branch → Commit → Push → PR
git checkout -b feature/your-feature
git commit -m "Add your feature"
git push origin feature/your-feature
```

