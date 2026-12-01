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

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * Turns a modpack's declared loader + Minecraft version into a real launcher
 * instance. Without this a pack install just drops jars into whatever instance
 * happened to be selected, so the pack can never be started.
 *
 * <p>Fabric and Quilt publish a ready profile JSON on their meta APIs, which is
 * exactly the version file this launcher reads from {@code versions/<id>/<id>.json}.
 * Forge/NeoForge packs need the loader's installer (transformers), so they are
 * reported as unsupported instead of being faked with a broken profile.</p>
 */
@Slf4j
public final class ModpackInstaller {
    private static final String FABRIC_META = "https://meta.fabricmc.net/v2/versions/loader/";
    private static final String QUILT_META = "https://meta.quiltmc.org/v3/versions/loader/";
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

        /** Fabric/Quilt can be created here; Forge/NeoForge need their installer. */
        public boolean isSupported() {
            return ("fabric".equals(loader) || "quilt".equals(loader))
                    && !loaderVersion.isEmpty()
                    && !mcVersion.isEmpty();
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
