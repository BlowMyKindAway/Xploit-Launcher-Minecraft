package net.xploitlauncher.mods;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import lombok.extern.slf4j.Slf4j;
import net.minecraft.launcher.updater.VersionSyncInfo;
import net.minecraft.launcher.versions.CompleteVersion;
import net.xploitlauncher.XploitLauncher;
import net.xploitlauncher.configuration.Configuration;
import net.xploitlauncher.util.MinecraftUtil;
import org.apache.commons.lang3.StringUtils;

import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Slf4j
public class FpsBoosterService {
    public static final String SETTINGS_AUTO_KEY = "mods.fps_booster.auto";
    private static final String MODRINTH_API = "https://api.modrinth.com/v2";
    private static final String USER_AGENT = "XploitLauncher/1.169.4 (discord.gg/AVFfV8fXAN)";
    private static final String MANIFEST_FILE = ".xploit-fps-manifest.json";
    private static final Pattern MC_VERSION_PATTERN = Pattern.compile("(\\d+\\.\\d+(?:\\.\\d+)?)");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public static class TargetInfo {
        public final String loader;    // fabric, forge, neoforge, quilt, vanilla
        public final String mcVersion; // e.g. 1.21.4

        public TargetInfo(String loader, String mcVersion) {
            this.loader = loader;
            this.mcVersion = mcVersion;
        }

        public boolean isModded() {
            return !"vanilla".equals(loader) && mcVersion != null && !mcVersion.isEmpty();
        }
    }

    public static boolean isAutoEnabled() {
        String val = XploitLauncher.getInstance().getSettings().get(SETTINGS_AUTO_KEY);
        return val == null || Boolean.parseBoolean(val);
    }

    public static void setAutoEnabled(boolean enabled) {
        XploitLauncher.getInstance().getSettings().set(SETTINGS_AUTO_KEY, String.valueOf(enabled), true);
    }

    public static TargetInfo detectTarget(VersionSyncInfo syncInfo) {
        if (syncInfo == null) {
            return new TargetInfo("vanilla", "");
        }
        String id = syncInfo.getID();
        String jarVer = null;
        CompleteVersion local = syncInfo.getLocalCompleteVersion();
        if (local != null && local.getJar() != null && !local.getJar().isEmpty()) {
            jarVer = local.getJar();
        }
        return parseTarget(id, jarVer);
    }

    public static TargetInfo parseTarget(String versionId, String fallbackJarVersion) {
        String lower = versionId == null ? "" : versionId.toLowerCase(Locale.ROOT);
        String loader = "vanilla";
        if (lower.contains("neoforge")) {
            loader = "neoforge";
        } else if (lower.contains("fabric")) {
            loader = "fabric";
        } else if (lower.contains("quilt")) {
            loader = "quilt";
        } else if (lower.contains("forge")) {
            loader = "forge";
        }

        String mcVer = "";
        if (versionId != null) {
            Matcher m = MC_VERSION_PATTERN.matcher(versionId);
            if (m.find()) {
                mcVer = m.group(1);
            }
        }
        if (mcVer.isEmpty() && fallbackJarVersion != null) {
            Matcher m = MC_VERSION_PATTERN.matcher(fallbackJarVersion);
            if (m.find()) {
                mcVer = m.group(1);
            }
        }
        return new TargetInfo(loader, mcVer);
    }

    /**
     * Game folder of an instance, or {@code null} when it cannot be worked out
     * (no version selected, or the version is not installed yet). Callers that
     * can install into several folders should use this instead of guessing.
     */
    public static File resolveGameDirOrNull(VersionSyncInfo syncInfo) {
        Configuration cfg = XploitLauncher.getInstance().getSettings();
        File base = MinecraftUtil.getWorkingDirectory(false);
        if (syncInfo != null && syncInfo.getLocalCompleteVersion() != null) {
            CompleteVersion complete = syncInfo.getLocalCompleteVersion();
            Configuration.SeparateDirs separateDirs = cfg.getSeparateDirs();
            String dirName = null;
            if (separateDirs == Configuration.SeparateDirs.FAMILY) {
                dirName = complete.getFamily();
            } else if (separateDirs == Configuration.SeparateDirs.VERSION) {
                dirName = complete.getID();
            }
            if (dirName != null && !StringUtils.isEmpty(dirName)) {
                return new File(base, "home/" + dirName);
            }
        }
        return null;
    }

    /**
     * Game folder of an instance, falling back to the shared base folder. The
     * fallback is logged so a file that lands in the base folder is never a
     * surprise.
     */
    public static File resolveGameDir(VersionSyncInfo syncInfo) {
        File dir = resolveGameDirOrNull(syncInfo);
        if (dir != null) {
            return dir;
        }
        File base = MinecraftUtil.getWorkingDirectory(false);
        log.info("No instance folder for {} - using the shared base folder {}",
                syncInfo == null ? "the selected version" : syncInfo.getID(), base);
        return base;
    }

    public static List<String> getSlugsForLoader(String loader) {
        switch (loader) {
            case "fabric":
                return Arrays.asList("fabric-api", "sodium", "lithium", "ferrite-core", "entityculling");
            case "quilt":
                return Arrays.asList("qsl", "sodium", "lithium", "ferrite-core", "entityculling");
            case "forge":
            case "neoforge":
                return Arrays.asList("embeddium", "ferrite-core", "entityculling", "modernfix");
            default:
                return Collections.emptyList();
        }
    }

    public static int ensureFpsModsIfEnabled(VersionSyncInfo syncInfo, Consumer<String> statusCallback) {
        if (!isAutoEnabled() || syncInfo == null) {
            return 0;
        }
        TargetInfo target = detectTarget(syncInfo);
        if (!target.isModded()) {
            return 0;
        }
        File gameDir = resolveGameDir(syncInfo);
        return ensureFpsMods(target, gameDir, statusCallback);
    }

    public static int ensureFpsMods(TargetInfo target, File gameDir, Consumer<String> statusCallback) {
        if (target == null || !target.isModded()) {
            return 0;
        }
        List<String> slugs = getSlugsForLoader(target.loader);
        if (slugs.isEmpty()) {
            return 0;
        }

        File modsDir = new File(gameDir, "mods");
        if (!modsDir.exists() && !modsDir.mkdirs()) {
            log.warn("Could not create mods directory: {}", modsDir);
            return 0;
        }

        File manifestFile = new File(modsDir, MANIFEST_FILE);
        JsonObject manifest = loadManifest(manifestFile);
        String targetKey = target.loader + ":" + target.mcVersion;
        JsonObject targetEntries = manifest.has(targetKey) && manifest.get(targetKey).isJsonObject()
                ? manifest.getAsJsonObject(targetKey)
                : new JsonObject();

        int installedOrRecovered = 0;
        for (String slug : slugs) {
            if (isModPresent(modsDir, targetEntries, slug)) {
                continue;
            }
            if (statusCallback != null) {
                statusCallback.accept("Checking/recovering " + slug + " (" + target.loader + " " + target.mcVersion + ")...");
            }
            try {
                String filename = downloadCompatibleMod(slug, target.loader, target.mcVersion, modsDir);
                if (filename != null) {
                    targetEntries.addProperty(slug, filename);
                    installedOrRecovered++;
                    log.info("Auto-installed/recovered FPS mod {} -> {}", slug, filename);
                }
            } catch (Exception ex) {
                log.debug("Skipping FPS mod {} for {} {}: {}", slug, target.loader, target.mcVersion, ex.getMessage());
            }
        }

        manifest.add(targetKey, targetEntries);
        saveManifest(manifestFile, manifest);
        return installedOrRecovered;
    }

    private static boolean isModPresent(File modsDir, JsonObject targetEntries, String slug) {
        if (targetEntries.has(slug)) {
            String recorded = targetEntries.get(slug).getAsString();
            if (new File(modsDir, recorded).isFile() || new File(modsDir, recorded + ".disabled").isFile()) {
                return true;
            }
        }
        return false;
    }

    private static String downloadCompatibleMod(String slug, String loader, String mcVersion, File modsDir) throws IOException {
        String loadersParam = URLEncoder.encode("[\"" + loader + "\"]", "UTF-8");
        String versionsParam = URLEncoder.encode("[\"" + mcVersion + "\"]", "UTF-8");
        String url = MODRINTH_API + "/project/" + slug + "/version?loaders=" + loadersParam + "&game_versions=" + versionsParam;

        String json = httpGetString(url);
        JsonArray versions = JsonParser.parseString(json).getAsJsonArray();
        if (versions.size() == 0) {
            return null;
        }

        JsonObject latest = versions.get(0).getAsJsonObject();
        JsonArray files = latest.getAsJsonArray("files");
        if (files == null || files.size() == 0) {
            return null;
        }

        JsonObject primary = files.get(0).getAsJsonObject();
        for (JsonElement el : files) {
            JsonObject f = el.getAsJsonObject();
            if (f.has("primary") && f.get("primary").getAsBoolean()) {
                primary = f;
                break;
            }
        }

        String downloadUrl = primary.get("url").getAsString();
        String filename = primary.get("filename").getAsString();
        File dest = new File(modsDir, filename);
        if (!dest.isFile() && !new File(modsDir, filename + ".disabled").isFile()) {
            downloadFile(downloadUrl, dest);
        }
        return filename;
    }

    private static JsonObject loadManifest(File file) {
        if (file.isFile()) {
            try (Reader r = new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8)) {
                JsonElement el = JsonParser.parseReader(r);
                if (el != null && el.isJsonObject()) {
                    return el.getAsJsonObject();
                }
            } catch (Exception ignored) {
            }
        }
        return new JsonObject();
    }

    private static void saveManifest(File file, JsonObject manifest) {
        try (Writer w = new OutputStreamWriter(new FileOutputStream(file), StandardCharsets.UTF_8)) {
            GSON.toJson(manifest, w);
        } catch (Exception e) {
            log.warn("Could not save FPS mod manifest", e);
        }
    }

    public static HttpURLConnection openWithRedirects(String urlStr, int connectTimeout, int readTimeout) throws IOException {
        String current = urlStr;
        for (int i = 0; i < 6; i++) {
            HttpURLConnection conn = (HttpURLConnection) new URL(current).openConnection();
            conn.setRequestProperty("User-Agent", USER_AGENT);
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(connectTimeout);
            conn.setReadTimeout(readTimeout);
            int code = conn.getResponseCode();
            if (code == HttpURLConnection.HTTP_MOVED_PERM
                    || code == HttpURLConnection.HTTP_MOVED_TEMP
                    || code == HttpURLConnection.HTTP_SEE_OTHER
                    || code == 307 || code == 308) {
                String loc = conn.getHeaderField("Location");
                conn.disconnect();
                if (loc == null || loc.isEmpty()) {
                    throw new IOException("HTTP " + code + " redirect with no Location from " + current);
                }
                current = new URL(new URL(current), loc).toString();
                continue;
            }
            return conn;
        }
        throw new IOException("Too many redirects for " + urlStr);
    }

    public static String httpGetString(String urlStr) throws IOException {
        HttpURLConnection conn = openWithRedirects(urlStr, 8000, 12000);
        int code = conn.getResponseCode();
        if (code < 200 || code >= 300) {
            throw new IOException("HTTP " + code + " from " + urlStr);
        }
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line);
            }
            return sb.toString();
        }
    }

    public static String httpPostJson(String urlStr, String jsonBody) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setRequestMethod("POST");
        conn.setRequestProperty("User-Agent", USER_AGENT);
        conn.setRequestProperty("Content-Type", "application/json");
        conn.setRequestProperty("Accept", "application/json");
        conn.setConnectTimeout(8000);
        conn.setReadTimeout(20000);
        conn.setDoOutput(true);
        try (OutputStream out = conn.getOutputStream()) {
            out.write(jsonBody.getBytes(StandardCharsets.UTF_8));
        }
        int code = conn.getResponseCode();
        if (code < 200 || code >= 300) {
            throw new HttpStatusException(code, "HTTP " + code + " from " + urlStr);
        }
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line);
            }
            return sb.toString();
        }
    }

    public static String sha1(File file) throws IOException {
        return digest(file, "SHA-1");
    }

    public static byte[] httpGetBytes(String urlStr, int maxBytes) throws IOException {
        HttpURLConnection conn = openWithRedirects(urlStr, 6000, 15000);
        int code = conn.getResponseCode();
        if (code < 200 || code >= 300) {
            throw new IOException("HTTP " + code + " from " + urlStr);
        }
        try (InputStream in = conn.getInputStream(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[8192];
            int total = 0;
            int r;
            while ((r = in.read(buf)) != -1) {
                total += r;
                if (total > maxBytes) {
                    throw new IOException("Response too large: " + urlStr);
                }
                out.write(buf, 0, r);
            }
            return out.toByteArray();
        }
    }

    public static void downloadFile(String urlStr, File dest) throws IOException {
        downloadFile(urlStr, dest, null, null);
    }

    /**
     * Downloads to a temporary file, checks the expected hashes (when the source
     * publishes them) and only then moves the file into place, so a corrupted or
     * truncated transfer can never land in the mods folder.
     */
    public static class HttpStatusException extends IOException {
        public final int statusCode;

        public HttpStatusException(int statusCode, String message) {
            super(message);
            this.statusCode = statusCode;
        }
    }

    public static void downloadFile(String urlStr, File dest, String expectedSha1, String expectedSha512) throws IOException {
        HttpURLConnection conn = openWithRedirects(urlStr, 10000, 30000);
        int code = conn.getResponseCode();
        if (code < 200 || code >= 300) {
            throw new HttpStatusException(code, "HTTP " + code + " downloading " + dest.getName());
        }
        String contentType = conn.getContentType();
        if (contentType != null && contentType.toLowerCase(Locale.ROOT).startsWith("text/")) {
            // A HTML error page saved as .jar would silently break the mods folder.
            throw new IOException("Server returned " + contentType + " instead of a file for " + dest.getName());
        }
        File parent = dest.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw new IOException("Could not create directory " + parent);
        }
        // Download to a temp file first so a failed transfer never leaves a broken mod behind.
        File part = new File(dest.getPath() + ".part");
        try {
            try (InputStream in = conn.getInputStream()) {
                Files.copy(in, part.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
            if (part.length() < 512) {
                throw new IOException("Download of " + dest.getName() + " was empty");
            }
            verifyHash(part, "SHA-1", expectedSha1, dest.getName());
            verifyHash(part, "SHA-512", expectedSha512, dest.getName());
            Files.move(part.toPath(), dest.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException ex) {
            Files.deleteIfExists(part.toPath());
            throw ex;
        }
    }

    private static void verifyHash(File file, String algorithm, String expected, String label) throws IOException {
        if (expected == null || expected.trim().isEmpty()) {
            return;
        }
        String actual = digest(file, algorithm);
        if (!actual.equalsIgnoreCase(expected.trim())) {
            throw new IOException("Checksum mismatch for " + label + " (" + algorithm
                    + " expected " + expected + ", got " + actual + ")");
        }
    }

    private static String digest(File file, String algorithm) throws IOException {
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance(algorithm);
        } catch (NoSuchAlgorithmException ex) {
            throw new IOException("Digest algorithm unavailable: " + algorithm, ex);
        }
        try (InputStream in = new FileInputStream(file)) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) {
                digest.update(buffer, 0, read);
            }
        }
        StringBuilder hex = new StringBuilder();
        for (byte b : digest.digest()) {
            hex.append(String.format(Locale.ROOT, "%02x", b));
        }
        return hex.toString();
    }
}
