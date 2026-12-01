package net.xploitlauncher.mods;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import lombok.extern.slf4j.Slf4j;
import net.minecraft.launcher.versions.CompleteVersion;
import net.xploitlauncher.XploitLauncher;
import net.xploitlauncher.configuration.Configuration;
import net.xploitlauncher.managers.VersionManager;
import net.xploitlauncher.util.FileUtil;
import net.xploitlauncher.util.MinecraftUtil;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Turns a modpack's declared loader + Minecraft version into a real launcher
 * instance. Without this a pack install just drops jars into whatever instance
 * happened to be selected, so the pack can never be started.
 *
 * <p>Fabric and Quilt publish a ready profile JSON on their meta APIs, which is
 * exactly the version file this launcher reads from {@code versions/<id>/<id>.json}.
 * Forge/NeoForge build that file with their own installer (processors, binary
 * patching), so for those the loader's official installer is run headless instead
 * of faking a profile that could never start the game.</p>
 */
@Slf4j
public final class ModpackInstaller {
    private static final String FABRIC_META = "https://meta.fabricmc.net/v2/versions/loader/";
    private static final String QUILT_META = "https://meta.quiltmc.org/v3/versions/loader/";
    private static final String FORGE_MAVEN = "https://maven.minecraftforge.net/net/minecraftforge/forge/";
    private static final String FORGE_MIRROR = "https://maven.creeperhost.net/net/minecraftforge/forge/";
    private static final String NEOFORGE_MAVEN = "https://maven.neoforged.net/releases/net/neoforged/neoforge/";
    private static final int INSTALLER_ATTEMPTS = 3;
    private static final DateTimeFormatter TIMESTAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssXXX");

    private ModpackInstaller() {
    }

    public static final class PackTarget {
        public final String loader;
        public final String loaderVersion;
        public final String mcVersion;

        PackTarget(String loader, String loaderVersion, String mcVersion) {
            this.loader = loader == null ? "" : loader;
            this.loaderVersion = loaderVersion == null ? "" : loaderVersion;
            this.mcVersion = mcVersion == null ? "" : mcVersion;
        }

        public boolean hasLoader() {
            return !loader.isEmpty();
        }

        /** Whether a launchable instance can be built for this loader. */
        public boolean isSupported() {
            boolean known = "fabric".equals(loader) || "quilt".equals(loader)
                    || "forge".equals(loader) || "neoforge".equals(loader);
            return known
                    && !loaderVersion.isEmpty()
                    && !mcVersion.isEmpty();
        }

        /** Forge/NeoForge have to be installed by the loader's own installer. */
        public boolean needsInstaller() {
            return "forge".equals(loader) || "neoforge".equals(loader);
        }

        public String describeLoader() {
            if (!hasLoader()) {
                return "vanilla " + mcVersion;
            }
            return loader + (loaderVersion.isEmpty() ? "" : " " + loaderVersion)
                    + (mcVersion.isEmpty() ? "" : " (Minecraft " + mcVersion + ")");
        }
    }

    /** Reads a {@code modrinth.index.json}. */
    public static PackTarget readModrinthTarget(JsonObject index) {
        JsonObject deps = index != null && index.has("dependencies") && index.get("dependencies").isJsonObject()
                ? index.getAsJsonObject("dependencies")
                : new JsonObject();
        String minecraft = string(deps, "minecraft");

        String fabric = string(deps, "fabric-loader");
        if (!fabric.isEmpty()) {
            return new PackTarget("fabric", fabric, minecraft);
        }
        String quilt = string(deps, "quilt-loader");
        if (!quilt.isEmpty()) {
            return new PackTarget("quilt", quilt, minecraft);
        }
        String neoforge = string(deps, "neoforge");
        if (!neoforge.isEmpty()) {
            return new PackTarget("neoforge", neoforge, minecraft);
        }
        String forge = string(deps, "forge");
        if (!forge.isEmpty()) {
            return new PackTarget("forge", forge, minecraft);
        }
        return new PackTarget("", "", minecraft);
    }

    /** Reads a CurseForge {@code manifest.json}. */
    public static PackTarget readCurseForgeTarget(JsonObject manifest) {
        if (manifest == null || !manifest.has("minecraft") || !manifest.get("minecraft").isJsonObject()) {
            return new PackTarget("", "", "");
        }
        JsonObject minecraft = manifest.getAsJsonObject("minecraft");
        String mcVersion = string(minecraft, "version");
        String loaderId = "";
        JsonArray loaders = minecraft.has("modLoaders") && minecraft.get("modLoaders").isJsonArray()
                ? minecraft.getAsJsonArray("modLoaders")
                : null;
        if (loaders != null) {
            for (JsonElement element : loaders) {
                if (!element.isJsonObject()) {
                    continue;
                }
                JsonObject entry = element.getAsJsonObject();
                if (entry.has("primary") && !entry.get("primary").getAsBoolean()) {
                    continue;
                }
                loaderId = string(entry, "id");
                break;
            }
        }
        if (loaderId.isEmpty()) {
            return new PackTarget("", "", mcVersion);
        }
        // e.g. "fabric-0.15.11", "forge-47.2.0", "neoforge-20.4.237", "quilt-0.23.1"
        int dash = loaderId.indexOf('-');
        if (dash <= 0) {
            return new PackTarget("", "", mcVersion);
        }
        String loader = loaderId.substring(0, dash).toLowerCase(java.util.Locale.ROOT);
        String version = loaderId.substring(dash + 1);
        return new PackTarget(loader, version, mcVersion);
    }

    /**
     * Writes {@code versions/<id>/<id>.json} for the pack's loader and returns
     * the instance id. Returns {@code null} when the pack needs no loader.
     */
    public static String createInstance(PackTarget target, Consumer<String> status, Runnable checkCancelled)
            throws IOException {
        if (target == null || !target.hasLoader()) {
            return null;
        }
        if (!target.isSupported()) {
            throw new IOException("unsupported loader: " + target.loader);
        }
        if (checkCancelled != null) {
            checkCancelled.run();
        }
        if (target.needsInstaller()) {
            return installWithLoaderInstaller(target, status, checkCancelled);
        }
        String baseUrl = "fabric".equals(target.loader) ? FABRIC_META : QUILT_META;
        String url = baseUrl + target.mcVersion + "/" + target.loaderVersion + "/profile/json";
        status.accept("Fetching " + target.loader + " " + target.loaderVersion
                + " profile for Minecraft " + target.mcVersion + "...");

        JsonObject profile = JsonParser.parseString(FpsBoosterService.httpGetString(url)).getAsJsonObject();
        String id = profile.has("id") && !profile.get("id").isJsonNull()
                ? profile.get("id").getAsString()
                : target.loader + "-loader-" + target.loaderVersion + "-" + target.mcVersion;

        // The local version list keys everything off the folder name, so the id in
        // the file has to match it exactly.
        profile.addProperty("id", id);
        if (!hasText(profile, "type")) {
            profile.addProperty("type", "release");
        }
        // The version's family decides its folder when separate game folders are on.
        // Writing it here keeps the folder that is filled now the same one the game
        // uses later, even when the parent version is not installed yet.
        if (!hasText(profile, "family")) {
            profile.addProperty("family", familyFor(id, string(profile, "inheritsFrom")));
        }
        String now = OffsetDateTime.now().format(TIMESTAMP);
        if (!hasText(profile, "releaseTime")) {
            profile.addProperty("releaseTime", now);
        }
        if (!hasText(profile, "time")) {
            profile.addProperty("time", now);
        }

        File versionsDir = new File(MinecraftUtil.getWorkingDirectory(false), "versions");
        File instanceDir = new File(versionsDir, id);
        if (!instanceDir.isDirectory() && !instanceDir.mkdirs()) {
            throw new IOException("Could not create " + instanceDir);
        }
        FileUtil.writeFile(new File(instanceDir, id + ".json"), profile.toString());
        log.info("Created modpack instance {} for {} {}", id, target.loader, target.loaderVersion);

        // Picks the new folder up and refreshes the version list in the UI.
        VersionManager manager = XploitLauncher.getInstance().getVersionManager();
        manager.startRefresh(true);
        return id;
    }

    /**
     * Game folder for an instance this class just created. With separate game
     * folders on this is {@code home/<family>} (or {@code home/<id>} in version
     * mode). It deliberately never falls back to the shared base folder: doing so
     * would scatter a pack over whatever else lives in the base folder, so an
     * instance whose folder cannot be worked out is reported as an error instead.
     */
    public static File resolveInstanceDir(String instanceId) throws IOException {
        if (instanceId == null || instanceId.isEmpty()) {
            throw new IOException("The pack did not create an instance, so it has no instance folder");
        }
        XploitLauncher launcher = XploitLauncher.getInstance();
        if (launcher == null) {
            throw new IOException("The launcher is not initialised yet");
        }
        File base = MinecraftUtil.getWorkingDirectory(false);
        Configuration.SeparateDirs separateDirs = launcher.getSettings().getSeparateDirs();
        if (separateDirs == Configuration.SeparateDirs.NONE) {
            // Configured on purpose: every version shares the base folder.
            log.info("Separate game folders are off, so instance {} uses the base folder {}", instanceId, base);
            return base;
        }

        File jsonFile = new File(new File(new File(base, "versions"), instanceId), instanceId + ".json");
        if (!jsonFile.isFile()) {
            throw new IOException("Instance " + instanceId + " has no version file at " + jsonFile
                    + ", so its game folder cannot be resolved (refusing to use " + base + ")");
        }
        JsonObject profile;
        try {
            profile = JsonParser.parseString(new String(Files.readAllBytes(jsonFile.toPath()), StandardCharsets.UTF_8))
                    .getAsJsonObject();
        } catch (Exception ex) {
            throw new IOException("Could not read " + jsonFile + ": " + ex.getMessage(), ex);
        }

        String versionId = hasText(profile, "id") ? string(profile, "id") : instanceId;
        String dirName = separateDirs == Configuration.SeparateDirs.VERSION
                ? instanceId
                : string(profile, "family");
        if (dirName.isEmpty()) {
            dirName = familyFor(versionId, string(profile, "inheritsFrom"));
        }
        if (dirName.isEmpty() || "unknown".equals(dirName)) {
            throw new IOException("Instance " + instanceId + " has no family in " + jsonFile
                    + ", so its game folder cannot be resolved (refusing to use " + base + ")");
        }

        File dir = new File(base, "home/" + dirName);
        if (!dir.isDirectory() && !dir.mkdirs()) {
            throw new IOException("Could not create the instance folder " + dir);
        }
        return dir;
    }

    /**
     * Builds a Forge/NeoForge instance with the loader's own installer.
     *
     * <p>Those loaders publish no ready profile: their version file and libraries
     * come out of a processor pipeline that patches the vanilla client jar.
     * Re-implementing that pipeline here would only be a copy of their installer,
     * so the official one is downloaded and run headless with
     * {@code --installClient} - the same work the installer does when a player runs
     * it by hand, minus the window.</p>
     */
    private static String installWithLoaderInstaller(PackTarget target, Consumer<String> status,
                                                     Runnable checkCancelled) throws IOException {
        File base = MinecraftUtil.getWorkingDirectory(false);
        File versionsDir = new File(base, "versions");
        String expectedId = expectedInstanceId(target);
        Set<String> before = listDirectories(versionsDir);

        // The installer writes its version file last, so an existing one means the
        // loader is complete and the whole processor run can be skipped.
        File existing = new File(new File(versionsDir, expectedId), expectedId + ".json");
        if (existing.isFile()) {
            report(status, target.loader + " " + target.loaderVersion + " is already installed as " + expectedId);
            stampFamily(expectedId, existing);
            XploitLauncher launcher = XploitLauncher.getInstance();
            if (launcher != null && launcher.getVersionManager() != null) {
                launcher.getVersionManager().startRefresh(true);
            }
            return expectedId;
        }

        // The installer stops with "you need to run the launcher first" unless the
        // target already has a launcher profile file.
        File profiles = new File(base, "launcher_profiles.json");
        if (!profiles.isFile()) {
            FileUtil.writeFile(profiles, "{\"profiles\":{}}");
        }

        Path installer = Files.createTempFile("xploit-" + target.loader + "-", "-installer.jar");
        try {
            downloadInstaller(target, installer.toFile(), status, checkCancelled);
            report(status, "Running the " + target.loader + " installer for Minecraft " + target.mcVersion
                    + " - it fetches the loader's libraries and patches the client jar, this takes a while...");
            runLoaderInstaller(installer, base, target, status, checkCancelled);
        } finally {
            try {
                Files.deleteIfExists(installer);
            } catch (IOException ex) {
                log.debug("Could not delete {}: {}", installer, ex.getMessage());
            }
        }

        String id = findInstalledId(versionsDir, before, expectedId);
        if (id == null) {
            throw new IOException("The " + target.loader + " " + target.loaderVersion
                    + " installer did not write a version file into " + versionsDir);
        }
        stampFamily(id, new File(new File(versionsDir, id), id + ".json"));
        log.info("Installed {} {} as instance {}", target.loader, target.loaderVersion, id);

        // Picks the new folder up and refreshes the version list in the UI.
        XploitLauncher launcher = XploitLauncher.getInstance();
        if (launcher != null && launcher.getVersionManager() != null) {
            launcher.getVersionManager().startRefresh(true);
        }
        return id;
    }

    private static void runLoaderInstaller(Path installer, File base, PackTarget target,
                                           Consumer<String> status, Runnable checkCancelled) throws IOException {
        ProcessBuilder builder = new ProcessBuilder(javaExecutable(), "-jar", installer.toAbsolutePath().toString(),
                "--installClient", base.getAbsolutePath());
        builder.directory(base);
        builder.redirectErrorStream(true);
        Process process = builder.start();
        StringBuilder tail = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (checkCancelled != null) {
                    try {
                        checkCancelled.run();
                    } catch (RuntimeException cancelled) {
                        process.destroy();
                        throw cancelled;
                    }
                }
                tail.append(line).append('\n');
                if (tail.length() > 8000) {
                    tail.delete(0, tail.length() - 8000);
                }
                String trimmed = line.trim();
                // The patching lines are thousands of one-liners; keep them out of
                // the status bar so it still moves instead of flickering.
                if (!trimmed.isEmpty() && !trimmed.startsWith("Patching ") && !trimmed.startsWith("Extracting ")) {
                    report(status, target.loader + " installer: " + shorten(trimmed, 110));
                }
            }
        }

        int exit;
        try {
            exit = process.waitFor();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            process.destroy();
            throw new IOException("Interrupted while running the " + target.loader + " installer", ex);
        }
        if (exit != 0) {
            throw new IOException("The " + target.loader + " " + target.loaderVersion + " installer failed (exit "
                    + exit + "): " + tailOf(tail.toString(), 6));
        }
        // The installer exits 0 even when it gives up, so its own error line counts.
        if (tail.indexOf("There was an error during installation") >= 0) {
            throw new IOException("The " + target.loader + " " + target.loaderVersion
                    + " installer reported an error: " + tailOf(tail.toString(), 6));
        }
    }

    /** Id the loader's installer is expected to use; falls back to a scan if it differs. */
    private static String expectedInstanceId(PackTarget target) {
        if ("neoforge".equals(target.loader)) {
            return "neoforge-" + target.loaderVersion;
        }
        return target.mcVersion + "-forge-" + target.loaderVersion;
    }

    private static List<String> installerUrls(PackTarget target) {
        List<String> urls = new ArrayList<>();
        if ("neoforge".equals(target.loader)) {
            urls.add(NEOFORGE_MAVEN + target.loaderVersion + "/neoforge-" + target.loaderVersion + "-installer.jar");
            return urls;
        }
        String artifact = target.mcVersion + "-" + target.loaderVersion;
        String path = artifact + "/forge-" + artifact + "-installer.jar";
        urls.add(FORGE_MAVEN + path);
        urls.add(FORGE_MIRROR + path);
        return urls;
    }

    /**
     * The installer jar is a single point of failure for the whole pack install, so
     * it gets a longer timeout, retries against the mirrored maven and a second
     * connect attempt instead of failing the install on one slow handshake.
     */
    private static void downloadInstaller(PackTarget target, File dest, Consumer<String> status,
                                          Runnable checkCancelled) throws IOException {
        List<String> urls = installerUrls(target);
        IOException last = null;
        for (int attempt = 1; attempt <= INSTALLER_ATTEMPTS; attempt++) {
            for (String url : urls) {
                report(status, "Downloading the " + target.loader + " " + target.loaderVersion + " installer"
                        + (attempt > 1 ? " (attempt " + attempt + "/" + INSTALLER_ATTEMPTS + ")" : "") + "...");
                try {
                    download(url, dest, checkCancelled);
                    if (dest.length() > 0) {
                        return;
                    }
                    last = new IOException("the download was empty");
                } catch (IOException ex) {
                    last = ex;
                    log.warn("Installer download from {} failed: {}", url, ex.toString());
                }
            }
            if (attempt < INSTALLER_ATTEMPTS) {
                if (checkCancelled != null) {
                    checkCancelled.run();
                }
                try {
                    Thread.sleep(2000L * attempt);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }
        throw new IOException("Could not download the " + target.loader + " " + target.loaderVersion
                + " installer: " + (last == null ? "unknown error" : last.getMessage()), last);
    }

    /** Streams a URL to a file, following redirects and honouring cancellation. */
    private static void download(String urlStr, File dest, Runnable checkCancelled) throws IOException {
        String current = urlStr;
        HttpURLConnection conn = null;
        for (int hop = 0; hop < 6; hop++) {
            conn = (HttpURLConnection) new URL(current).openConnection();
            conn.setRequestProperty("User-Agent", "XploitLauncher");
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(30000);
            conn.setReadTimeout(60000);
            int code = conn.getResponseCode();
            if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                String location = conn.getHeaderField("Location");
                conn.disconnect();
                if (location == null || location.isEmpty()) {
                    throw new IOException("HTTP " + code + " redirect with no Location from " + current);
                }
                current = new URL(new URL(current), location).toString();
                continue;
            }
            if (code < 200 || code >= 300) {
                throw new IOException("HTTP " + code + " from " + current);
            }
            break;
        }
        if (conn == null) {
            throw new IOException("Too many redirects for " + urlStr);
        }
        File part = new File(dest.getPath() + ".part");
        try {
            try (InputStream in = conn.getInputStream(); OutputStream out = new FileOutputStream(part)) {
                byte[] buffer = new byte[65536];
                int read;
                while ((read = in.read(buffer)) != -1) {
                    if (checkCancelled != null) {
                        checkCancelled.run();
                    }
                    out.write(buffer, 0, read);
                }
            }
            if (part.length() < 1024) {
                throw new IOException("the download was too small to be an installer");
            }
            Files.move(part.toPath(), dest.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(part.toPath());
        }
    }

    private static String findInstalledId(File versionsDir, Set<String> before, String expectedId) {
        File expected = new File(new File(versionsDir, expectedId), expectedId + ".json");
        if (expected.isFile()) {
            return expectedId;
        }
        String found = null;
        for (String name : listDirectories(versionsDir)) {
            if (before.contains(name) || !name.toLowerCase(Locale.ROOT).contains("forge")) {
                continue;
            }
            if (new File(new File(versionsDir, name), name + ".json").isFile()) {
                found = name;
            }
        }
        return found;
    }

    /** Writes the family the folder rules use, since installers do not set it. */
    private static void stampFamily(String id, File jsonFile) throws IOException {
        JsonObject profile;
        try {
            profile = JsonParser.parseString(new String(Files.readAllBytes(jsonFile.toPath()), StandardCharsets.UTF_8))
                    .getAsJsonObject();
        } catch (Exception ex) {
            throw new IOException("Could not read " + jsonFile + ": " + ex.getMessage(), ex);
        }
        if (hasText(profile, "family")) {
            return;
        }
        profile.addProperty("family", familyFor(id, string(profile, "inheritsFrom")));
        FileUtil.writeFile(jsonFile, profile.toString());
    }

    private static Set<String> listDirectories(File dir) {
        Set<String> names = new LinkedHashSet<>();
        File[] files = dir.listFiles();
        if (files != null) {
            for (File file : files) {
                if (file.isDirectory()) {
                    names.add(file.getName());
                }
            }
        }
        return names;
    }

    private static String javaExecutable() {
        File bin = new File(System.getProperty("java.home", ""), "bin");
        boolean windows = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
        File exe = new File(bin, windows ? "java.exe" : "java");
        return exe.isFile() ? exe.getAbsolutePath() : "java";
    }

    private static void report(Consumer<String> status, String message) {
        log.info(message);
        if (status != null) {
            status.accept(message);
        }
    }

    private static String shorten(String text, int max) {
        return text.length() <= max ? text : text.substring(0, max - 1) + "\u2026";
    }

    private static String tailOf(String text, int lines) {
        String[] all = text.split("\\R");
        StringBuilder tail = new StringBuilder();
        for (int i = Math.max(0, all.length - lines); i < all.length; i++) {
            if (!all[i].trim().isEmpty()) {
                tail.append(all[i].trim()).append(i + 1 < all.length ? " | " : "");
            }
        }
        return shorten(tail.toString(), 400);
    }

    /**
     * Same rule {@code CompleteVersion.resolveFamily} applies while resolving the
     * version, so the folder used here is the one the launcher picks at launch.
     */
    public static String familyFor(String versionId, String inheritsFrom) {
        String parentFamily = CompleteVersion.getFamilyOf(inheritsFrom);
        if (parentFamily == null || parentFamily.isEmpty()) {
            parentFamily = inheritsFrom == null || inheritsFrom.isEmpty() ? "unknown" : inheritsFrom;
        }
        if (parentFamily.startsWith(CompleteVersion.FABRIC_PREFIX)
                || parentFamily.startsWith(CompleteVersion.FORGE_PREFIX)) {
            return parentFamily;
        }
        String lower = versionId == null ? "" : versionId.toLowerCase(Locale.ROOT);
        if (lower.contains("forge")) {
            return CompleteVersion.FORGE_PREFIX + parentFamily;
        }
        if (lower.contains("fabric")) {
            return CompleteVersion.FABRIC_PREFIX + parentFamily;
        }
        return parentFamily;
    }

    private static String string(JsonObject object, String key) {
        if (object == null || !object.has(key) || object.get(key).isJsonNull()) {
            return "";
        }
        JsonElement value = object.get(key);
        return value.isJsonPrimitive() ? value.getAsString() : "";
    }

    private static boolean hasText(JsonObject object, String key) {
        return !string(object, key).isEmpty();
    }
}
