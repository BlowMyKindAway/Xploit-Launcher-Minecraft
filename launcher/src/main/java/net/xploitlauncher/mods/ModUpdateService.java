package net.xploitlauncher.mods;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import lombok.extern.slf4j.Slf4j;

import java.io.File;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Checks installed mod jars against Modrinth. The local jar's SHA-1 is looked up
 * with /v2/version_files/update, so mods that came from CurseForge or a manual
 * download are simply skipped instead of being guessed at from the file name.
 */
@Slf4j
public class ModUpdateService {
    private static final String API = "https://api.modrinth.com/v2";

    public static class InstalledMod {
        public final File file;
        public final String sha1;
        public final boolean disabled;

        InstalledMod(File file, String sha1, boolean disabled) {
            this.file = file;
            this.sha1 = sha1;
            this.disabled = disabled;
        }
    }

    public static class UpdateInfo {
        public final File file;
        public final boolean disabled;
        public final String projectId;
        public final String title;
        public final String currentVersion;
        public final String newVersion;
        public final String fileName;
        public final String downloadUrl;
        public final String sha1;
        public final String sha512;

        UpdateInfo(File file, boolean disabled, String projectId, String title, String currentVersion,
                   String newVersion, String fileName, String downloadUrl, String sha1, String sha512) {
            this.file = file;
            this.disabled = disabled;
            this.projectId = projectId;
            this.title = title;
            this.currentVersion = currentVersion;
            this.newVersion = newVersion;
            this.fileName = fileName;
            this.downloadUrl = downloadUrl;
            this.sha1 = sha1;
            this.sha512 = sha512;
        }

        @Override
        public String toString() {
            return title + "   " + currentVersion + "  ->  " + newVersion
                    + (disabled ? "   (disabled)" : "");
        }
    }

    /** Every .jar in the folder, including disabled (.jar.disabled) ones. */
    public static List<InstalledMod> scan(File modsDir) {
        List<InstalledMod> mods = new ArrayList<>();
        File[] files = modsDir.listFiles();
        if (files == null) {
            return mods;
        }
        for (File file : files) {
            String name = file.getName();
            if (!file.isFile() || name.startsWith(".")) {
                continue;
            }
            boolean disabled = name.endsWith(".disabled");
            String jarName = disabled ? name.substring(0, name.length() - ".disabled".length()) : name;
            if (!jarName.endsWith(".jar")) {
                continue;
            }
            try {
                mods.add(new InstalledMod(file, FpsBoosterService.sha1(file), disabled));
            } catch (IOException ex) {
                log.debug("Could not hash {}: {}", name, ex.getMessage());
            }
        }
        return mods;
    }

    public static List<UpdateInfo> check(File modsDir, String loader, String mcVersion) throws IOException {
        List<InstalledMod> installed = scan(modsDir);
        if (installed.isEmpty()) {
            return Collections.emptyList();
        }

        Set<String> uniqueHashes = new LinkedHashSet<>();
        for (InstalledMod mod : installed) {
            uniqueHashes.add(mod.sha1);
        }
        JsonArray hashArray = new JsonArray();
        for (String hash : uniqueHashes) {
            hashArray.add(hash);
        }

        // Latest build that matches this instance.
        JsonObject latestBody = new JsonObject();
        latestBody.add("hashes", hashArray);
        latestBody.addProperty("algorithm", "sha1");
        if (loader != null && !loader.isEmpty() && !"vanilla".equals(loader)) {
            JsonArray loaders = new JsonArray();
            loaders.add(loader);
            latestBody.add("loaders", loaders);
        }
        if (mcVersion != null && !mcVersion.isEmpty()) {
            JsonArray versions = new JsonArray();
            versions.add(mcVersion);
            latestBody.add("game_versions", versions);
        }
        Map<String, JsonObject> latestByHash = parseVersionMap(
                FpsBoosterService.httpPostJson(API + "/version_files/update", latestBody.toString()));
        if (latestByHash.isEmpty()) {
            return Collections.emptyList();
        }

        // Current build of each installed hash, only to show a readable "old -> new".
        JsonObject currentBody = new JsonObject();
        currentBody.add("hashes", hashArray);
        currentBody.addProperty("algorithm", "sha1");
        Map<String, JsonObject> currentByHash;
        try {
            currentByHash = parseVersionMap(FpsBoosterService.httpPostJson(API + "/version_files", currentBody.toString()));
        } catch (IOException ex) {
            log.debug("Current-version lookup failed: {}", ex.getMessage());
            currentByHash = Collections.emptyMap();
        }

        Map<String, String> titles = fetchTitles(latestByHash);

        List<UpdateInfo> updates = new ArrayList<>();
        for (InstalledMod mod : installed) {
            JsonObject latest = latestByHash.get(mod.sha1);
            if (latest == null) {
                continue;
            }
            JsonObject newFile = primaryFile(latest);
            if (newFile == null) {
                continue;
            }
            String newSha1 = hashOf(newFile, "sha1");
            if (newSha1.isEmpty() || newSha1.equalsIgnoreCase(mod.sha1)) {
                continue;
            }
            String projectId = latest.has("project_id") ? latest.get("project_id").getAsString() : "";
            String currentVersion = "(unknown)";
            JsonObject current = currentByHash.get(mod.sha1);
            if (current != null && current.has("version_number")) {
                currentVersion = current.get("version_number").getAsString();
            }
            String newVersion = latest.has("version_number") ? latest.get("version_number").getAsString() : "latest";
            String fileName = newFile.has("filename") ? newFile.get("filename").getAsString() : mod.file.getName();
            String url = newFile.has("url") ? newFile.get("url").getAsString() : "";
            if (url.isEmpty()) {
                continue;
            }
            updates.add(new UpdateInfo(mod.file, mod.disabled, projectId,
                    titles.getOrDefault(projectId, mod.file.getName()),
                    currentVersion, newVersion, fileName, url, newSha1, hashOf(newFile, "sha512")));
        }
        return updates;
    }

    /** Downloads the new build (hash verified) and only then removes the old jar. */
    public static File apply(UpdateInfo info) throws IOException {
        File modsDir = info.file.getParentFile();
        File staging = new File(modsDir, "." + info.fileName + ".download");
        try {
            FpsBoosterService.downloadFile(info.downloadUrl, staging, info.sha1, info.sha512);
            File dest = new File(modsDir, info.disabled ? info.fileName + ".disabled" : info.fileName);
            Files.move(staging.toPath(), dest.toPath(), StandardCopyOption.REPLACE_EXISTING);
            if (!info.file.equals(dest) && info.file.exists() && !info.file.delete()) {
                log.warn("Updated {} but could not remove the old {}", dest.getName(), info.file.getName());
            }
            return dest;
        } finally {
            Files.deleteIfExists(staging.toPath());
        }
    }

    private static Map<String, JsonObject> parseVersionMap(String json) {
        Map<String, JsonObject> map = new LinkedHashMap<>();
        JsonElement root = JsonParser.parseString(json);
        if (root == null || !root.isJsonObject()) {
            return map;
        }
        for (Map.Entry<String, JsonElement> entry : root.getAsJsonObject().entrySet()) {
            if (entry.getValue() != null && entry.getValue().isJsonObject()) {
                map.put(entry.getKey().toLowerCase(), entry.getValue().getAsJsonObject());
            }
        }
        return map;
    }

    private static JsonObject primaryFile(JsonObject version) {
        JsonArray files = version.has("files") ? version.getAsJsonArray("files") : null;
        if (files == null || files.size() == 0) {
            return null;
        }
        for (JsonElement element : files) {
            if (!element.isJsonObject()) {
                continue;
            }
            JsonObject file = element.getAsJsonObject();
            if (file.has("primary") && file.get("primary").getAsBoolean()) {
                return file;
            }
        }
        return files.get(0).getAsJsonObject();
    }

    private static String hashOf(JsonObject file, String kind) {
        if (file == null || !file.has("hashes") || !file.get("hashes").isJsonObject()) {
            return "";
        }
        JsonObject hashes = file.getAsJsonObject("hashes");
        return hashes.has(kind) && !hashes.get(kind).isJsonNull() ? hashes.get(kind).getAsString() : "";
    }

    private static Map<String, String> fetchTitles(Map<String, JsonObject> versionsByHash) {
        Map<String, String> titles = new LinkedHashMap<>();
        Set<String> projectIds = new LinkedHashSet<>();
        for (JsonObject version : versionsByHash.values()) {
            if (version.has("project_id")) {
                projectIds.add(version.get("project_id").getAsString());
            }
        }
        if (projectIds.isEmpty()) {
            return titles;
        }
        JsonArray idsJson = new JsonArray();
        for (String id : projectIds) {
            idsJson.add(id);
        }
        try {
            String url = API + "/projects?ids="
                    + URLEncoder.encode(idsJson.toString(), StandardCharsets.UTF_8.name());
            JsonElement root = JsonParser.parseString(FpsBoosterService.httpGetString(url));
            if (root != null && root.isJsonArray()) {
                for (JsonElement element : root.getAsJsonArray()) {
                    if (element.isJsonObject()) {
                        JsonObject project = element.getAsJsonObject();
                        if (project.has("id") && project.has("title")) {
                            titles.put(project.get("id").getAsString(), project.get("title").getAsString());
                        }
                    }
                }
            }
        } catch (Exception ex) {
            log.debug("Project title lookup failed: {}", ex.getMessage());
        }
        return titles;
    }
}
