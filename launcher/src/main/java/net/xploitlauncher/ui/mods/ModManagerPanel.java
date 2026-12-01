package net.xploitlauncher.ui.mods;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import lombok.extern.slf4j.Slf4j;
import net.minecraft.launcher.updater.VersionSyncInfo;
import net.xploitlauncher.XploitLauncher;
import net.xploitlauncher.configuration.Configuration;
import net.xploitlauncher.mods.FpsBoosterService;
import net.xploitlauncher.mods.ModpackInstaller;
import net.xploitlauncher.mods.ModUpdateService;
import net.xploitlauncher.ui.alert.Alert;
import net.xploitlauncher.ui.center.CenterPanel;
import net.xploitlauncher.ui.images.Images;
import net.xploitlauncher.ui.scenes.DefaultScene;
import net.xploitlauncher.util.MinecraftUtil;
import net.xploitlauncher.util.OS;
import net.xploitlauncher.util.SwingUtil;
import net.xploitlauncher.util.async.AsyncThread;

import javax.imageio.ImageIO;
import javax.imageio.spi.IIORegistry;
import javax.imageio.spi.ImageReaderSpi;
import javax.swing.*;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;

@Slf4j
public class ModManagerPanel extends CenterPanel {
    private static final String MODRINTH_API = "https://api.modrinth.com/v2";
    // api.curse.tools answers /v1/cf/... with a redirect to /v1/... over plain http,
    // so use the canonical base directly.
    private static final String CURSEFORGE_API = "https://api.curse.tools/v1";

    private final DefaultScene scene;
    private final JLabel statusLabel;
    private final JLabel targetBadge;

    // Browser tab components
    private final JTextField searchField;
    private final JComboBox<String> sourceCombo;
    private final JComboBox<String> typeCombo;
    private final JComboBox<String> loaderCombo;
    private final JComboBox<String> sortCombo;
    private final JTextField mcVersionField;
    private final DefaultListModel<ProjectHit> searchModel;
    private final JList<ProjectHit> searchList;
    private final JButton searchBtn;
    private final JButton installBtn;
    private final JButton loadMoreBtn;

    private static final int PAGE_SIZE = 20;
    // Paging state: the offset for each source plus the filters the list was built with.
    private int modrinthOffset = 0;
    private int curseForgeOffset = 0;
    private boolean moreModrinth = true;
    private boolean moreCurseForge = true;
    private String lastQuery = "";
    private String lastType = "mod";
    private String lastMcVer = "";
    private String lastLoader = "";
    private String lastSort = "downloads";
    private final Map<String, ImageIcon> iconCache = new ConcurrentHashMap<>();
    private final java.util.Set<String> failedIcons = ConcurrentHashMap.newKeySet();
    private final ImageIcon placeholderIcon = createPlaceholderIcon();

    private static volatile boolean imageReadersReady = false;
    private boolean initialSearchDone = false;

    // Folder manager & FPS Booster components
    private final JComboBox<String> folderCombo;
    private final DefaultListModel<FileEntry> folderModel;
    private final JList<FileEntry> folderList;
    private final JCheckBox autoFpsCheck;
    private final JButton syncFpsBtn;
    private final JButton checkUpdatesBtn;

    // Installs run one at a time, so a single progress bar is enough.
    private final JProgressBar installProgress;
    private final JButton cancelInstallBtn;
    private volatile boolean installCancelled;

    public ModManagerPanel(DefaultScene scene) {
        super(settingsTheme, new Insets(8, 12, 10, 12));
        this.scene = scene;
        setLayout(new BorderLayout(0, SwingUtil.magnify(8)));

        // Header bar
        JPanel header = new JPanel(new BorderLayout(8, 0));
        header.setOpaque(false);

        JPanel titleGroup = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        titleGroup.setOpaque(false);
        JLabel title = new JLabel("Modpack & Content Manager");
        title.setFont(title.getFont().deriveFont(Font.BOLD, 15f));
        title.setForeground(new Color(240, 242, 246));

        targetBadge = new JLabel();
        targetBadge.setFont(targetBadge.getFont().deriveFont(11.5f));
        targetBadge.setForeground(new Color(110, 231, 183));
        titleGroup.add(title);
        titleGroup.add(targetBadge);

        JButton closeBtn = new JButton(Images.getIcon24("home"));
        closeBtn.setFocusable(false);
        closeBtn.setToolTipText("Back to Home");
        closeBtn.addActionListener(e -> scene.setSidePanel(null));

        header.add(titleGroup, BorderLayout.WEST);
        header.add(closeBtn, BorderLayout.EAST);
        add(header, BorderLayout.NORTH);

        JTabbedPane tabs = new JTabbedPane();
        tabs.setOpaque(false);

        // --- TAB 1: Modrinth & CurseForge Browser ---
        JPanel modrinthTab = new JPanel(new BorderLayout(0, SwingUtil.magnify(6)));
        modrinthTab.setOpaque(false);

        JPanel searchBar = new JPanel(new GridBagLayout());
        searchBar.setOpaque(false);
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(2, 2, 2, 4);
        gbc.fill = GridBagConstraints.HORIZONTAL;

        searchField = new JTextField();
        searchField.setToolTipText("Search Modrinth & CurseForge (e.g. Sodium, Iris, Cobblemon...)");
        searchField.addActionListener(e -> performSearch());

        sourceCombo = new JComboBox<>(new String[]{"Both", "Modrinth", "CurseForge"});
        sourceCombo.setToolTipText("Source platform");
        sourceCombo.addActionListener(e -> { if (initialSearchDone) performSearch(); });

        typeCombo = new JComboBox<>(new String[]{"mod", "modpack", "shader", "resourcepack"});
        typeCombo.addActionListener(e -> { if (initialSearchDone) performSearch(); });

        loaderCombo = new JComboBox<>(new String[]{"Auto", "All", "Fabric", "Forge", "NeoForge", "Quilt"});
        loaderCombo.setToolTipText("Modloader filter (Auto = match selected MC profile)");
        loaderCombo.addActionListener(e -> { if (initialSearchDone) performSearch(); });

        sortCombo = new JComboBox<>(new String[]{"downloads", "relevance", "updated", "newest"});
        sortCombo.setToolTipText("Sort order");
        sortCombo.addActionListener(e -> { if (initialSearchDone) performSearch(); });

        mcVersionField = new JTextField(5);
        mcVersionField.setToolTipText("MC version filter (auto-synced with selected profile)");
        mcVersionField.addActionListener(e -> performSearch());

        searchBtn = new JButton("Search");
        searchBtn.setFocusable(false);
        searchBtn.addActionListener(e -> performSearch());

        // Row 0: Search input + Search button
        gbc.gridy = 0;
        gbc.gridx = 0; gbc.gridwidth = 5; gbc.weightx = 1.0; searchBar.add(searchField, gbc);
        gbc.gridx = 5; gbc.gridwidth = 1; gbc.weightx = 0.0; searchBar.add(searchBtn, gbc);

        // Row 1: Source | Type | Loader | Sort | MC Version
        gbc.gridy = 1; gbc.gridwidth = 1;
        gbc.gridx = 0; gbc.weightx = 0.22; searchBar.add(sourceCombo, gbc);
        gbc.gridx = 1; gbc.weightx = 0.22; searchBar.add(typeCombo, gbc);
        gbc.gridx = 2; gbc.weightx = 0.22; searchBar.add(loaderCombo, gbc);
        gbc.gridx = 3; gbc.weightx = 0.20; searchBar.add(sortCombo, gbc);
        gbc.gridx = 4; gbc.gridwidth = 2; gbc.weightx = 0.14; searchBar.add(mcVersionField, gbc);

        searchModel = new DefaultListModel<>();
        searchList = new JList<>(searchModel);
        searchList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        searchList.setCellRenderer(new ProjectCellRenderer(iconCache, placeholderIcon));

        JScrollPane searchScroll = new JScrollPane(searchList);
        searchScroll.setPreferredSize(new Dimension(560, 310));

        JPanel modrinthActions = new JPanel(new BorderLayout(6, 0));
        modrinthActions.setOpaque(false);

        autoFpsCheck = new JCheckBox("Auto-install & recover FPS mods", FpsBoosterService.isAutoEnabled());
        autoFpsCheck.setOpaque(false);
        autoFpsCheck.addActionListener(e -> FpsBoosterService.setAutoEnabled(autoFpsCheck.isSelected()));

        JPanel rightBtns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        rightBtns.setOpaque(false);

        syncFpsBtn = new JButton("Sync / Recover FPS Mods");
        syncFpsBtn.setFocusable(false);
        syncFpsBtn.addActionListener(e -> syncFpsModsNow());

        installBtn = new JButton("Install Selected");
        installBtn.setFocusable(false);
        installBtn.setFont(installBtn.getFont().deriveFont(Font.BOLD));
        installBtn.addActionListener(e -> installSelectedModrinth());

        loadMoreBtn = new JButton("Load More");
        loadMoreBtn.setFocusable(false);
        loadMoreBtn.setEnabled(false);
        loadMoreBtn.setToolTipText("Fetch the next page of results");
        loadMoreBtn.addActionListener(e -> loadMoreResults());

        rightBtns.add(syncFpsBtn);
        rightBtns.add(loadMoreBtn);
        rightBtns.add(installBtn);

        modrinthActions.add(autoFpsCheck, BorderLayout.WEST);
        modrinthActions.add(rightBtns, BorderLayout.EAST);

        modrinthTab.add(searchBar, BorderLayout.NORTH);
        modrinthTab.add(searchScroll, BorderLayout.CENTER);
        modrinthTab.add(modrinthActions, BorderLayout.SOUTH);

        // --- TAB 2: Folder & Local/URL Manager ---
        JPanel folderTab = new JPanel(new BorderLayout(0, SwingUtil.magnify(6)));
        folderTab.setOpaque(false);

        JPanel folderBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
        folderBar.setOpaque(false);
        folderCombo = new JComboBox<>(new String[]{"mods", "config", "shaderpacks", "resourcepacks"});
        folderCombo.addActionListener(e -> refreshFolderList());

        JButton refreshFilesBtn = new JButton("Refresh");
        refreshFilesBtn.setFocusable(false);
        refreshFilesBtn.addActionListener(e -> refreshFolderList());

        JButton openFolderBtn = new JButton("Open Folder");
        openFolderBtn.setFocusable(false);
        openFolderBtn.addActionListener(e -> OS.openFolder(getTargetFolder((String) folderCombo.getSelectedItem())));

        checkUpdatesBtn = new JButton("Check Mod Updates");
        checkUpdatesBtn.setFocusable(false);
        checkUpdatesBtn.setToolTipText("Match installed jars against Modrinth and update them safely");
        checkUpdatesBtn.addActionListener(e -> checkModUpdates());

        folderBar.add(new JLabel("Folder:"));
        folderBar.add(folderCombo);
        folderBar.add(refreshFilesBtn);
        folderBar.add(openFolderBtn);
        folderBar.add(checkUpdatesBtn);

        folderModel = new DefaultListModel<>();
        folderList = new JList<>(folderModel);
        folderList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);

        JPanel folderActions = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
        folderActions.setOpaque(false);

        JButton toggleBtn = new JButton("Enable / Disable");
        toggleBtn.setFocusable(false);
        toggleBtn.addActionListener(e -> toggleSelectedFile());

        JButton deleteBtn = new JButton("Delete");
        deleteBtn.setFocusable(false);
        deleteBtn.addActionListener(e -> deleteSelectedFile());

        JButton localInstallBtn = new JButton("Install Local (.jar/.zip/.mrpack)");
        localInstallBtn.setFocusable(false);
        localInstallBtn.addActionListener(e -> installLocalFile());

        JButton urlInstallBtn = new JButton("Install from URL");
        urlInstallBtn.setFocusable(false);
        urlInstallBtn.addActionListener(e -> installFromUrl());

        folderActions.add(toggleBtn);
        folderActions.add(deleteBtn);
        folderActions.add(localInstallBtn);
        folderActions.add(urlInstallBtn);

        folderTab.add(folderBar, BorderLayout.NORTH);
        folderTab.add(new JScrollPane(folderList), BorderLayout.CENTER);
        folderTab.add(folderActions, BorderLayout.SOUTH);

        tabs.addTab("Modrinth & CurseForge", modrinthTab);
        tabs.addTab("Folders & Local / URL", folderTab);
        tabs.addChangeListener(e -> {
            syncTargetFromLoginForm();
            if (tabs.getSelectedIndex() == 1) {
                refreshFolderList();
            }
        });

        add(tabs, BorderLayout.CENTER);

        statusLabel = new JLabel("Ready");
        statusLabel.setForeground(new Color(156, 163, 175));
        statusLabel.setFont(statusLabel.getFont().deriveFont(11.5f));

        installProgress = new JProgressBar(0, 100);
        installProgress.setPreferredSize(new Dimension(SwingUtil.magnify(190), SwingUtil.magnify(15)));
        installProgress.setStringPainted(true);
        installProgress.setVisible(false);

        cancelInstallBtn = new JButton("Cancel");
        cancelInstallBtn.setFocusable(false);
        cancelInstallBtn.setVisible(false);
        cancelInstallBtn.setToolTipText("Stop the install after the current file");
        cancelInstallBtn.addActionListener(e -> {
            installCancelled = true;
            cancelInstallBtn.setEnabled(false);
            setStatus("Cancelling install...");
        });

        JPanel statusBar = new JPanel(new BorderLayout(8, 0));
        statusBar.setOpaque(false);
        statusBar.add(statusLabel, BorderLayout.CENTER);

        JPanel progressGroup = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        progressGroup.setOpaque(false);
        progressGroup.add(installProgress);
        progressGroup.add(cancelInstallBtn);
        statusBar.add(progressGroup, BorderLayout.EAST);

        add(statusBar, BorderLayout.SOUTH);

        syncTargetFromLoginForm();
        refreshFolderList();
        scene.loginForm.versions.addItemListener(e -> {
            if (e.getStateChange() == java.awt.event.ItemEvent.SELECTED) {
                syncTargetFromLoginForm();
            }
        });
    }

    @Override
    public void setVisible(boolean aFlag) {
        if (aFlag) {
            syncTargetFromLoginForm();
            refreshFolderList();
            if (!initialSearchDone) {
                initialSearchDone = true;
                performSearch();
            }
        }
        super.setVisible(aFlag);
    }

    private static final class InstallCancelledException extends RuntimeException {
        InstallCancelledException() {
            super("Install cancelled");
        }
    }

    /** Shows the progress bar; total <= 0 means "unknown length". */
    private void beginInstall(int total) {
        installCancelled = false;
        SwingUtilities.invokeLater(() -> {
            installProgress.setIndeterminate(total <= 0);
            installProgress.setMaximum(Math.max(total, 1));
            installProgress.setValue(0);
            installProgress.setString(total <= 0 ? "Working..." : "0/" + total);
            installProgress.setVisible(true);
            cancelInstallBtn.setVisible(true);
            cancelInstallBtn.setEnabled(true);
        });
    }

    private void updateInstallProgress(int done, int total, String status) {
        if (status != null) {
            setStatus(status);
        }
        if (total <= 0) {
            return;
        }
        int value = Math.min(done, total);
        SwingUtilities.invokeLater(() -> {
            installProgress.setIndeterminate(false);
            installProgress.setMaximum(total);
            installProgress.setValue(value);
            installProgress.setString(value + "/" + total);
        });
    }

    private void finishInstall() {
        SwingUtilities.invokeLater(() -> {
            installProgress.setVisible(false);
            installProgress.setIndeterminate(false);
            cancelInstallBtn.setVisible(false);
            cancelInstallBtn.setEnabled(true);
        });
    }

    private void checkInstallCancelled() {
        if (installCancelled) {
            throw new InstallCancelledException();
        }
    }

    private FpsBoosterService.TargetInfo getSelectedTarget() {
        VersionSyncInfo syncInfo = scene.loginForm.versions.getVersion();
        return FpsBoosterService.detectTarget(syncInfo);
    }

    private void syncTargetFromLoginForm() {
        FpsBoosterService.TargetInfo target = getSelectedTarget();
        if (target.mcVersion != null && !target.mcVersion.isEmpty()) {
            mcVersionField.setText(target.mcVersion);
            targetBadge.setText("[" + target.loader + " · " + target.mcVersion + "]");
        } else {
            targetBadge.setText("[vanilla]");
        }
        setStatus("Target: " + target.loader + " " + target.mcVersion + " — Dir: " + getGameDir().getAbsolutePath());
    }

    /** Folder to browse. Falls back to the shared base folder, which is fine for reading. */
    private File getGameDir() {
        return FpsBoosterService.resolveGameDir(scene.loginForm.versions.getVersion());
    }

    /**
     * Folder for anything that writes files into an instance. Unlike
     * {@link #getGameDir()} this never falls back to the shared base folder: when no
     * version is selected, or the selected one is not installed yet, the install is
     * refused instead of dropping mods next to unrelated instances.
     */
    private File requireGameDir(String action) throws IOException {
        VersionSyncInfo selected = scene.loginForm.versions.getVersion();
        File dir = FpsBoosterService.resolveGameDirOrNull(selected);
        if (dir != null) {
            return dir;
        }
        String reason = selected == null
                ? "no game version is selected"
                : "version " + selected.getID() + " is not installed yet";
        File base = MinecraftUtil.getWorkingDirectory(false);
        throw new IOException("Cannot " + action + ": " + reason
                + ". Pick an installed version first so the files do not end up in the shared folder "
                + base.getAbsolutePath());
    }

    private File getTargetFolder(String subFolder) {
        return getOrCreateFolder(getGameDir(), subFolder);
    }

    private File requireTargetFolder(String subFolder, String action) throws IOException {
        return getOrCreateFolder(requireGameDir(action), subFolder);
    }

    private static File getOrCreateFolder(File baseDir, String subFolder) {
        File dir = new File(baseDir, subFolder);
        if (!dir.exists()) {
            dir.mkdirs();
        }
        return dir;
    }

    private void setStatus(String text) {
        SwingUtilities.invokeLater(() -> statusLabel.setText(text));
    }

    private void syncFpsModsNow() {
        VersionSyncInfo syncInfo = scene.loginForm.versions.getVersion();
        FpsBoosterService.TargetInfo target = FpsBoosterService.detectTarget(syncInfo);
        if (!target.isModded()) {
            Alert.showWarning("FPS Booster", "Select a modded version (Fabric, Forge, NeoForge, or Quilt) first.");
            return;
        }
        File gameDir;
        try {
            gameDir = requireGameDir("install FPS mods");
        } catch (IOException ex) {
            setStatus("FPS mods not installed: " + ex.getMessage());
            Alert.showWarning("FPS Booster", ex.getMessage());
            return;
        }
        syncFpsBtn.setEnabled(false);
        setStatus("Checking & recovering FPS mods for " + target.loader + " " + target.mcVersion + "...");
        AsyncThread.execute(() -> {
            try {
                int count = FpsBoosterService.ensureFpsMods(target, gameDir, this::setStatus);
                setStatus(count > 0
                        ? "Installed/recovered " + count + " FPS booster mod(s) for " + target.loader + " " + target.mcVersion
                        : "All FPS booster mods already present for " + target.loader + " " + target.mcVersion);
                SwingUtilities.invokeLater(this::refreshFolderList);
            } finally {
                SwingUtilities.invokeLater(() -> syncFpsBtn.setEnabled(true));
            }
        });
    }

    private String resolveEffectiveLoader() {
        String sel = (String) loaderCombo.getSelectedItem();
        if (sel == null || "Auto".equals(sel)) {
            FpsBoosterService.TargetInfo target = getSelectedTarget();
            return target.isModded() ? target.loader : "";
        }
        if ("All".equals(sel)) {
            return "";
        }
        return sel.toLowerCase();
    }

    private void performSearch() {
        runSearch(false);
    }

    private void loadMoreResults() {
        runSearch(true);
    }

    private static boolean wantsModrinth(String source) {
        return "Both".equals(source) || "Modrinth".equals(source);
    }

    private static boolean wantsCurseForge(String source) {
        return "Both".equals(source) || "CurseForge".equals(source);
    }

    private void runSearch(boolean append) {
        if (!append) {
            if (mcVersionField.getText().trim().isEmpty()) {
                syncTargetFromLoginForm();
            }
            lastQuery = searchField.getText().trim();
            lastType = (String) typeCombo.getSelectedItem();
            lastMcVer = mcVersionField.getText().trim();
            lastLoader = resolveEffectiveLoader();
            lastSort = (String) sortCombo.getSelectedItem();
            modrinthOffset = 0;
            curseForgeOffset = 0;
            moreModrinth = true;
            moreCurseForge = true;
        }
        final String source = (String) sourceCombo.getSelectedItem();
        final String query = lastQuery;
        final String type = lastType;
        final String mcVer = lastMcVer;
        final String loader = lastLoader;
        final String sort = lastSort;
        final int nextModrinthOffset = modrinthOffset;
        final int nextCurseForgeOffset = curseForgeOffset;

        searchBtn.setEnabled(false);
        loadMoreBtn.setEnabled(false);
        setStatus(append ? "Loading more results..."
                : "Searching " + source + (loader.isEmpty() ? "" : " (" + loader + ")") + "...");

        AsyncThread.execute(() -> {
            List<ProjectHit> results = new ArrayList<>();
            StringBuilder errors = new StringBuilder();
            boolean hasMoreModrinth = moreModrinth;
            boolean hasMoreCurseForge = moreCurseForge;

            if (wantsModrinth(source) && hasMoreModrinth) {
                try {
                    List<ProjectHit> page = searchModrinth(query, type, mcVer, loader, sort, nextModrinthOffset);
                    results.addAll(page);
                    hasMoreModrinth = page.size() >= PAGE_SIZE;
                } catch (Exception ex) {
                    log.warn("Modrinth search failed", ex);
                    errors.append("Modrinth: ").append(ex.getMessage()).append(" ");
                    hasMoreModrinth = false;
                }
            }

            if (wantsCurseForge(source) && hasMoreCurseForge) {
                try {
                    List<ProjectHit> page = searchCurseForge(query, type, mcVer, loader, sort, nextCurseForgeOffset);
                    results.addAll(page);
                    hasMoreCurseForge = page.size() >= PAGE_SIZE;
                } catch (Exception ex) {
                    log.warn("CurseForge search failed", ex);
                    errors.append("CurseForge: ").append(ex.getMessage());
                    hasMoreCurseForge = false;
                }
            }

            if (!append && "Both".equals(source) && ("downloads".equals(sort) || "relevance".equals(sort))) {
                results.sort(Comparator.comparingLong((ProjectHit h) -> h.downloads).reversed());
            }

            String errText = errors.toString().trim();
            final boolean moreModrinthNext = hasMoreModrinth;
            final boolean moreCurseForgeNext = hasMoreCurseForge;
            SwingUtilities.invokeLater(() -> {
                if (!append) {
                    searchModel.clear();
                }
                int firstNew = searchModel.getSize();
                for (ProjectHit hit : results) {
                    searchModel.addElement(hit);
                    loadIconAsync(hit);
                }
                modrinthOffset = nextModrinthOffset + PAGE_SIZE;
                curseForgeOffset = nextCurseForgeOffset + PAGE_SIZE;
                moreModrinth = moreModrinthNext;
                moreCurseForge = moreCurseForgeNext;
                boolean canLoadMore = (wantsModrinth(source) && moreModrinth)
                        || (wantsCurseForge(source) && moreCurseForge);
                loadMoreBtn.setEnabled(canLoadMore);
                if (append && !results.isEmpty()) {
                    searchList.ensureIndexIsVisible(firstNew);
                }
                if (results.isEmpty() && !errText.isEmpty()) {
                    setStatus("Search failed: " + errText);
                } else if (append && results.isEmpty()) {
                    setStatus("No more results. " + searchModel.getSize() + " shown.");
                } else {
                    setStatus((append ? "Loaded " + results.size() + " more — " : "Found ")
                            + searchModel.getSize() + " result(s)"
                            + (loader.isEmpty() ? "" : " for " + loader)
                            + (mcVer.isEmpty() ? "" : " " + mcVer)
                            + (canLoadMore ? ". Load More for more." : "."));
                }
                searchBtn.setEnabled(true);
            });
        });
    }

    private List<ProjectHit> searchModrinth(String query, String type, String mcVer, String loader, String sort, int offset) throws IOException {
        List<String> facets = new ArrayList<>();
        facets.add("[\"project_type:" + type + "\"]");
        if (!mcVer.isEmpty()) {
            facets.add("[\"versions:" + mcVer + "\"]");
        }
        if (!loader.isEmpty() && ("mod".equals(type) || "modpack".equals(type))) {
            facets.add("[\"categories:" + loader + "\"]");
        }
        String facetParam = "[" + String.join(",", facets) + "]";
        String url = MODRINTH_API + "/search?limit=" + PAGE_SIZE + "&offset=" + offset + "&index=" + sort
                + "&query=" + URLEncoder.encode(query, "UTF-8")
                + "&facets=" + URLEncoder.encode(facetParam, "UTF-8");

        String json = FpsBoosterService.httpGetString(url);
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();
        JsonArray hits = root.getAsJsonArray("hits");

        List<ProjectHit> list = new ArrayList<>();
        for (JsonElement el : hits) {
            JsonObject obj = el.getAsJsonObject();
            String iconUrl = obj.has("icon_url") && !obj.get("icon_url").isJsonNull()
                    ? obj.get("icon_url").getAsString()
                    : "";
            List<String> cats = new ArrayList<>();
            if (obj.has("display_categories") && obj.get("display_categories").isJsonArray()) {
                for (JsonElement c : obj.getAsJsonArray("display_categories")) {
                    if (cats.size() < 4) {
                        cats.add(c.getAsString());
                    }
                }
            }
            list.add(new ProjectHit(
                    "Modrinth",
                    obj.get("project_id").getAsString(),
                    obj.get("title").getAsString(),
                    obj.has("author") ? obj.get("author").getAsString() : "unknown",
                    obj.has("description") ? obj.get("description").getAsString() : "",
                    obj.has("downloads") ? obj.get("downloads").getAsLong() : 0L,
                    type,
                    iconUrl,
                    cats
            ));
        }
        return list;
    }

    private List<ProjectHit> searchCurseForge(String query, String type, String mcVer, String loader, String sort, int index) throws IOException {
        int classId;
        switch (type) {
            case "modpack": classId = 4471; break;
            case "shader": classId = 6552; break;
            case "resourcepack": classId = 12; break;
            default: classId = 6; break;
        }
        int sortField;
        switch (sort) {
            case "relevance": sortField = 2; break;
            case "updated": sortField = 3; break;
            case "newest": sortField = 1; break;
            default: sortField = 6; break;
        }
        StringBuilder url = new StringBuilder(CURSEFORGE_API)
                .append("/mods/search?gameId=432&classId=").append(classId)
                .append("&sortField=").append(sortField)
                .append("&sortOrder=desc&pageSize=").append(PAGE_SIZE)
                .append("&index=").append(index);
        if (!query.isEmpty()) {
            url.append("&searchFilter=").append(URLEncoder.encode(query, "UTF-8"));
        }
        if (!mcVer.isEmpty()) {
            url.append("&gameVersion=").append(URLEncoder.encode(mcVer, "UTF-8"));
        }
        int loaderType = curseForgeLoaderId(loader);
        if (loaderType > 0 && ("mod".equals(type) || "modpack".equals(type))) {
            url.append("&modLoaderType=").append(loaderType);
        }

        String json = FpsBoosterService.httpGetString(url.toString());
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();
        JsonArray data = root.getAsJsonArray("data");
        List<ProjectHit> list = new ArrayList<>();
        if (data == null) {
            return list;
        }
        for (JsonElement el : data) {
            JsonObject obj = el.getAsJsonObject();
            String author = "unknown";
            if (obj.has("authors") && obj.get("authors").isJsonArray() && obj.getAsJsonArray("authors").size() > 0) {
                author = obj.getAsJsonArray("authors").get(0).getAsJsonObject().get("name").getAsString();
            }
            String iconUrl = "";
            if (obj.has("logo") && obj.get("logo").isJsonObject()) {
                JsonObject logo = obj.getAsJsonObject("logo");
                if (logo.has("thumbnailUrl") && !logo.get("thumbnailUrl").isJsonNull()) {
                    iconUrl = logo.get("thumbnailUrl").getAsString();
                } else if (logo.has("url") && !logo.get("url").isJsonNull()) {
                    iconUrl = logo.get("url").getAsString();
                }
            }
            List<String> cats = new ArrayList<>();
            if (obj.has("categories") && obj.get("categories").isJsonArray()) {
                for (JsonElement c : obj.getAsJsonArray("categories")) {
                    if (cats.size() < 4 && c.isJsonObject() && c.getAsJsonObject().has("name")) {
                        cats.add(c.getAsJsonObject().get("name").getAsString().toLowerCase());
                    }
                }
            }
            list.add(new ProjectHit(
                    "CurseForge",
                    String.valueOf(obj.get("id").getAsInt()),
                    obj.get("name").getAsString(),
                    author,
                    obj.has("summary") && !obj.get("summary").isJsonNull() ? obj.get("summary").getAsString() : "",
                    obj.has("downloadCount") ? obj.get("downloadCount").getAsLong() : 0L,
                    type,
                    iconUrl,
                    cats
            ));
        }
        return list;
    }

    private static int curseForgeLoaderId(String loader) {
        if (loader == null) return 0;
        switch (loader.toLowerCase()) {
            case "forge": return 1;
            case "fabric": return 4;
            case "quilt": return 5;
            case "neoforge": return 6;
            default: return 0;
        }
    }

    private void installSelectedModrinth() {
        ProjectHit hit = searchList.getSelectedValue();
        if (hit == null) {
            Alert.showWarning("Install", "Select a project from the list first.");
            return;
        }
        String mcVer = mcVersionField.getText().trim();
        String loader = resolveEffectiveLoader();
        boolean filterLoader = !loader.isEmpty() && ("mod".equals(hit.projectType) || "modpack".equals(hit.projectType));

        installBtn.setEnabled(false);
        setStatus("Fetching compatible version from " + hit.source + " for " + hit.title + "...");

        beginInstall(-1);
        AsyncThread.execute(() -> {
            try {
                if ("CurseForge".equals(hit.source)) {
                    installFromCurseForge(hit, mcVer, filterLoader ? loader : "");
                } else {
                    installFromModrinth(hit, mcVer, filterLoader ? loader : "");
                }
                SwingUtilities.invokeLater(this::refreshFolderList);
            } catch (InstallCancelledException cancelled) {
                setStatus("Install cancelled");
            } catch (Exception ex) {
                log.warn("Install failed", ex);
                setStatus("Install failed: " + ex.getMessage());
                SwingUtilities.invokeLater(() -> Alert.showError("Install Failed", ex.getMessage()));
            } finally {
                finishInstall();
                SwingUtilities.invokeLater(() -> installBtn.setEnabled(true));
            }
        });
    }

    private boolean confirmInexactMatch(String project, String requested, String offered) {
        return Alert.showQuestion("Install closest match?",
                "No exact build of \"" + project + "\" was found for " + requested + ".\n\n"
                        + "Closest available: " + offered + "\n\n"
                        + "A build for a different loader or Minecraft version can crash your instance. Install it anyway?");
    }

    private static String describeTarget(String mcVer, String loader) {
        if (mcVer.isEmpty() && loader.isEmpty()) {
            return "this instance";
        }
        if (mcVer.isEmpty()) {
            return "the " + loader + " loader";
        }
        return (loader.isEmpty() ? "" : loader + " on ") + "Minecraft " + mcVer;
    }

    private static String describeModrinthVersion(JsonObject version) {
        String number = version.has("version_number") ? version.get("version_number").getAsString() : "unknown version";
        return number + " (" + joinShort(version.getAsJsonArray("loaders"))
                + ", MC " + joinShort(version.getAsJsonArray("game_versions")) + ")";
    }

    private static String describeCurseForgeFile(JsonObject file) {
        String name = file.has("fileName") ? file.get("fileName").getAsString() : "unknown file";
        return name + " (" + joinShort(file.getAsJsonArray("gameVersions")) + ")";
    }

    private static String joinShort(JsonArray array) {
        if (array == null || array.size() == 0) {
            return "unknown";
        }
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < array.size() && i < 3; i++) {
            if (i > 0) {
                text.append(", ");
            }
            text.append(array.get(i).getAsString());
        }
        if (array.size() > 3) {
            text.append("…");
        }
        return text.toString();
    }

    private JsonObject pickModrinthVersion(String projectId, String projectTitle, String mcVer, String loader) throws IOException {
        // Exact match first, then relax the filters one by one so a project without a
        // build for the selected loader/version still installs something usable.
        String[][] attempts = new String[][]{
                {mcVer, loader},
                {"", loader},
                {mcVer, ""},
                {"", ""}
        };
        for (String[] attempt : attempts) {
            String version = attempt[0];
            String modLoader = attempt[1];
            StringBuilder url = new StringBuilder(MODRINTH_API + "/project/" + projectId + "/version?");
            if (!version.isEmpty()) {
                url.append("game_versions=").append(URLEncoder.encode("[\"" + version + "\"]", "UTF-8")).append("&");
            }
            if (!modLoader.isEmpty()) {
                url.append("loaders=").append(URLEncoder.encode("[\"" + modLoader + "\"]", "UTF-8")).append("&");
            }
            JsonArray versions;
            try {
                versions = JsonParser.parseString(FpsBoosterService.httpGetString(url.toString())).getAsJsonArray();
            } catch (IOException ex) {
                log.warn("Modrinth version lookup failed for {}: {}", projectTitle, ex.getMessage());
                continue;
            }
            if (versions.size() == 0) {
                continue;
            }
            JsonObject candidate = versions.get(0).getAsJsonObject();
            if (!version.equals(mcVer) || !modLoader.equals(loader)) {
                // A build for another loader or MC version can break the instance,
                // so it is only installed after an explicit confirmation.
                if (!confirmInexactMatch(projectTitle, describeTarget(mcVer, loader), describeModrinthVersion(candidate))) {
                    return null;
                }
                setStatus("Installing closest match for " + projectTitle + "...");
            }
            return candidate;
        }
        throw new IOException("No Modrinth build found for " + projectTitle
                + (mcVer.isEmpty() ? "" : " (MC " + mcVer + ")")
                + (loader.isEmpty() ? "" : " (" + loader + ")"));
    }

    private void installFromModrinth(ProjectHit hit, String mcVer, String loader) throws IOException {
        installFromModrinth(hit, mcVer, loader, true);
    }

    private void installFromModrinth(ProjectHit hit, String mcVer, String loader, boolean handleDependencies) throws IOException {
        JsonObject latest = pickModrinthVersion(hit.projectId, hit.title, mcVer, loader);
        if (latest == null) {
            setStatus("Install cancelled: no exact build for " + hit.title
                    + " (" + describeTarget(mcVer, loader) + ")");
            return;
        }
        JsonArray files = latest.getAsJsonArray("files");
        if (files.size() == 0) {
            throw new IOException("No downloadable files in latest version.");
        }
        JsonObject primaryFile = files.get(0).getAsJsonObject();
        for (JsonElement f : files) {
            JsonObject fo = f.getAsJsonObject();
            if (fo.has("primary") && fo.get("primary").getAsBoolean()) {
                primaryFile = fo;
                break;
            }
        }

        String downloadUrl = primaryFile.get("url").getAsString();
        String filename = primaryFile.get("filename").getAsString();
        String sha1 = hashOf(primaryFile, "sha1");
        String sha512 = hashOf(primaryFile, "sha512");

        boolean isModpack = "modpack".equals(hit.projectType) || filename.endsWith(".mrpack");
        if (!isModpack && handleDependencies) {
            installRequiredDependenciesModrinth(latest, hit, mcVer, loader);
        }

        if (isModpack) {
            File tmpPack = File.createTempFile("xploit-pack-", ".mrpack");
            try {
                setStatus("Downloading modpack " + filename + "...");
                FpsBoosterService.downloadFile(downloadUrl, tmpPack, sha1, sha512);
                installMrpack(tmpPack);
            } finally {
                tmpPack.delete();
            }
        } else {
            installContentFile(downloadUrl, filename, folderForProjectType(hit.projectType), sha1, sha512, hit.title);
        }
    }

    private JsonObject pickCurseForgeFile(String projectId, String projectTitle, String mcVer, String loader) throws IOException {
        int loaderId = curseForgeLoaderId(loader);
        String loaderParam = loaderId > 0 ? String.valueOf(loaderId) : "";
        String[][] attempts = new String[][]{
                {mcVer, loaderParam},
                {"", loaderParam},
                {mcVer, ""},
                {"", ""}
        };
        for (String[] attempt : attempts) {
            StringBuilder url = new StringBuilder(CURSEFORGE_API + "/mods/" + projectId + "/files?pageSize=10");
            if (!attempt[0].isEmpty()) {
                url.append("&gameVersion=").append(URLEncoder.encode(attempt[0], "UTF-8"));
            }
            if (!attempt[1].isEmpty()) {
                url.append("&modLoaderType=").append(attempt[1]);
            }
            JsonArray files;
            try {
                JsonObject root = JsonParser.parseString(FpsBoosterService.httpGetString(url.toString())).getAsJsonObject();
                files = root.getAsJsonArray("data");
            } catch (IOException ex) {
                log.warn("CurseForge file lookup failed for {}: {}", projectTitle, ex.getMessage());
                continue;
            }
            if (files == null || files.size() == 0) {
                continue;
            }
            JsonObject candidate = files.get(0).getAsJsonObject();
            if (!attempt[0].equals(mcVer) || !attempt[1].equals(loaderParam)) {
                if (!confirmInexactMatch(projectTitle, describeTarget(mcVer, loader), describeCurseForgeFile(candidate))) {
                    return null;
                }
                setStatus("Installing closest match for " + projectTitle + "...");
            }
            return candidate;
        }
        throw new IOException("No CurseForge file found for " + projectTitle
                + (mcVer.isEmpty() ? "" : " (MC " + mcVer + ")")
                + (loader.isEmpty() ? "" : " (" + loader + ")"));
    }

    private void installFromCurseForge(ProjectHit hit, String mcVer, String loader) throws IOException {
        installFromCurseForge(hit, mcVer, loader, true);
    }

    private void installFromCurseForge(ProjectHit hit, String mcVer, String loader, boolean handleDependencies) throws IOException {
        JsonObject fileObj = pickCurseForgeFile(hit.projectId, hit.title, mcVer, loader);
        if (fileObj == null) {
            setStatus("Install cancelled: no exact build for " + hit.title
                    + " (" + describeTarget(mcVer, loader) + ")");
            return;
        }
        long fileId = fileObj.get("id").getAsLong();
        String filename = fileObj.get("fileName").getAsString();
        String downloadUrl = fileObj.has("downloadUrl") && !fileObj.get("downloadUrl").isJsonNull()
                ? fileObj.get("downloadUrl").getAsString()
                : String.format("https://edge.forgecdn.net/files/%d/%d/%s",
                        fileId / 1000, fileId % 1000, URLEncoder.encode(filename, "UTF-8").replace("+", "%20"));

        String sha1 = hashOf(fileObj, "sha1");
        if (!"modpack".equals(hit.projectType) && handleDependencies) {
            installRequiredDependenciesCurseForge(fileObj, hit, mcVer, loader);
        }
        if ("modpack".equals(hit.projectType)) {
            File tmpPack = File.createTempFile("xploit-cfpack-", ".zip");
            try {
                setStatus("Downloading CurseForge modpack " + filename + "...");
                FpsBoosterService.downloadFile(downloadUrl, tmpPack, sha1, "");
                installCurseForgePack(tmpPack);
            } finally {
                tmpPack.delete();
            }
        } else {
            installContentFile(downloadUrl, filename, folderForProjectType(hit.projectType), sha1, "", hit.title);
        }
    }

    private void installCurseForgePack(File zipFile) throws IOException {
        JsonObject manifest = readZipJson(zipFile, "manifest.json");
        ModpackInstaller.PackTarget target = ModpackInstaller.readCurseForgeTarget(manifest);

        File gameDir;
        String instanceId = null;
        if (target.hasLoader()) {
            instanceId = createPackInstance(target);
            gameDir = ModpackInstaller.resolveInstanceDir(instanceId);
            setStatus("Installing " + target.describeLoader() + " pack into " + gameDir.getAbsolutePath());
        } else {
            gameDir = resolvePackDirWithoutInstance(manifest);
        }

        Path gamePath = gameDir.toPath().toAbsolutePath().normalize();
        try (ZipInputStream zis = new ZipInputStream(new FileInputStream(zipFile))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                checkInstallCancelled();
                String name = entry.getName();
                if (name.startsWith("overrides/") && !entry.isDirectory()) {
                    String rel = name.substring("overrides/".length());
                    Path outPath = gamePath.resolve(rel).normalize();
                    if (!outPath.startsWith(gamePath)) {
                        throw new IOException("Blocked unsafe zip entry: " + name);
                    }
                    Files.createDirectories(outPath.getParent());
                    Files.copy(zis, outPath, StandardCopyOption.REPLACE_EXISTING);
                }
                zis.closeEntry();
            }
        }

        List<String> failures = new ArrayList<>();
        if (manifest != null && manifest.has("files")) {
            JsonArray files = manifest.getAsJsonArray("files");
            File modsDir = new File(gameDir, "mods");
            modsDir.mkdirs();
            int total = files.size();
            for (int i = 0; i < total; i++) {
                checkInstallCancelled();
                JsonObject f = files.get(i).getAsJsonObject();
                long pid = f.get("projectID").getAsLong();
                long fid = f.get("fileID").getAsLong();
                updateInstallProgress(i, total, String.format("Downloading mod %d/%d", i + 1, total));
                try {
                    String fJson = FpsBoosterService.httpGetString(CURSEFORGE_API + "/mods/" + pid + "/files/" + fid);
                    JsonObject fData = JsonParser.parseString(fJson).getAsJsonObject().getAsJsonObject("data");
                    String fname = fData.get("fileName").getAsString();
                    String dl = fData.has("downloadUrl") && !fData.get("downloadUrl").isJsonNull()
                            ? fData.get("downloadUrl").getAsString()
                            : String.format("https://edge.forgecdn.net/files/%d/%d/%s",
                                    fid / 1000, fid % 1000, URLEncoder.encode(fname, "UTF-8").replace("+", "%20"));
                    downloadWithRetries(dl, new File(modsDir, fname), hashOf(fData, "sha1"), "");
                } catch (Exception ex) {
                    log.warn("CurseForge pack file failed: {}:{}", pid, fid, ex);
                    failures.add("project " + pid + " / file " + fid + " (" + ex.getMessage() + ")");
                }
            }
        }
        updateInstallProgress(filesDone(manifest), filesDone(manifest), null);
        reportPackResult("CurseForge modpack", gameDir, failures);
        selectInstance(instanceId);
    }

    private static int filesDone(JsonObject manifest) {
        if (manifest == null || !manifest.has("files") || !manifest.get("files").isJsonArray()) {
            return 0;
        }
        return manifest.getAsJsonArray("files").size();
    }

    /**
     * Downloads one mod/resourcepack/shader, verifies the hash the source published
     * and refuses to install a different version of a mod that is already present
     * without asking first.
     */
    private void installContentFile(String downloadUrl, String filename, String folderName,
                                    String sha1, String sha512, String projectTitle) throws IOException {
        File targetDir = requireTargetFolder(folderName, "install " + filename);
        if (!targetDir.exists() && !targetDir.mkdirs()) {
            throw new IOException("Could not create " + targetDir);
        }
        // Hidden staging name so a partial file never shows up as an installed mod.
        File staging = new File(targetDir, "." + filename + ".download");
        try {
            checkInstallCancelled();
            setStatus("Downloading " + filename + " to " + folderName + "/...");
            FpsBoosterService.downloadFile(downloadUrl, staging, sha1, sha512);

            boolean keepDisabled = false;
            List<File> replaced = new ArrayList<>();
            if ("mods".equals(folderName) && filename.endsWith(".jar")) {
                String modId = readModId(staging);
                if (modId != null) {
                    List<File> existing = findInstalledMods(targetDir, modId, filename);
                    if (!existing.isEmpty()) {
                        File old = existing.get(0);
                        if (!Alert.showQuestion("Mod already installed",
                                "\"" + projectTitle + "\" is already installed as " + old.getName()
                                        + ".\n\nReplace it with " + filename + "?")) {
                            setStatus("Install cancelled: " + projectTitle + " is already installed");
                            return;
                        }
                        keepDisabled = old.getName().endsWith(".disabled");
                        replaced.addAll(existing);
                    }
                }
            }

            // Move the verified file into place first: if this fails, the old build is
            // still there, so the user never ends up without a working mod.
            File dest = new File(targetDir, keepDisabled ? filename + ".disabled" : filename);
            Files.move(staging.toPath(), dest.toPath(), StandardCopyOption.REPLACE_EXISTING);

            List<String> notRemoved = new ArrayList<>();
            for (File duplicate : replaced) {
                if (duplicate.equals(dest)) {
                    continue;
                }
                if (!duplicate.delete()) {
                    notRemoved.add(duplicate.getName());
                }
            }
            if (notRemoved.isEmpty()) {
                setStatus("Installed " + dest.getName() + " into " + folderName + "/");
            } else {
                log.warn("Installed {} but could not remove old build(s): {}", dest.getName(), notRemoved);
                setStatus("Installed " + dest.getName() + ", but could not remove "
                        + String.join(", ", notRemoved) + " - delete it manually");
            }
        } finally {
            Files.deleteIfExists(staging.toPath());
        }
    }

    private static void downloadWithRetries(String url, File dest, String sha1, String sha512) throws IOException {
        IOException last = null;
        for (int attempt = 1; attempt <= 3; attempt++) {
            try {
                FpsBoosterService.downloadFile(url, dest, sha1, sha512);
                return;
            } catch (IOException ex) {
                if (!isTransient(ex)) {
                    // 404/400/checksum mismatch: retrying the same URL cannot help.
                    throw ex;
                }
                last = ex;
                log.warn("Download attempt {}/3 failed for {}: {}", attempt, dest.getName(), ex.getMessage());
                if (attempt < 3) {
                    try {
                        Thread.sleep(500L * attempt);
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
            }
        }
        throw last == null ? new IOException("Download failed for " + dest.getName()) : last;
    }

    private static boolean isTransient(IOException ex) {
        if (ex instanceof FpsBoosterService.HttpStatusException) {
            int code = ((FpsBoosterService.HttpStatusException) ex).statusCode;
            return code == 408 || code == 429 || code >= 500;
        }
        // Timeouts, dropped connections and truncated streams are worth another try.
        return true;
    }

    private void reportPackResult(String label, File gameDir, List<String> failures) {
        if (failures.isEmpty()) {
            setStatus(label + " installed successfully into " + gameDir.getAbsolutePath());
            return;
        }
        int shown = Math.min(failures.size(), 12);
        StringBuilder details = new StringBuilder();
        for (int i = 0; i < shown; i++) {
            details.append("\n- ").append(failures.get(i));
        }
        if (failures.size() > shown) {
            details.append("\n... and ").append(failures.size() - shown).append(" more");
        }
        String message = failures.size() + " file(s) could not be downloaded:" + details
                + "\n\nRun the install again to retry the missing files.";
        setStatus(label + " installed with " + failures.size() + " missing file(s)");
        SwingUtilities.invokeLater(() -> Alert.showWarning("Modpack incomplete", message));
    }

    /**
     * Modrinth lists required dependencies per version. Already installed ones are
     * matched by mod id (the project slug) so nothing is installed twice, and the
     * rest only go in after the user confirms.
     */
    private void installRequiredDependenciesModrinth(JsonObject version, ProjectHit hit,
                                                     String mcVer, String loader) throws IOException {
        installRequiredDependencies(hit,
                resolveMissingModrinthDependencies(version, hit),
                dep -> installFromModrinth(dep, mcVer, loader, false));
    }

    /** CurseForge marks required dependencies with relationType 3. */
    private void installRequiredDependenciesCurseForge(JsonObject file, ProjectHit hit,
                                                       String mcVer, String loader) throws IOException {
        installRequiredDependencies(hit,
                resolveMissingCurseForgeDependencies(file, hit),
                dep -> installFromCurseForge(dep, mcVer, loader, false));
    }

    @FunctionalInterface
    private interface DependencyInstaller {
        void install(ProjectHit dep) throws Exception;
    }

    private void installRequiredDependencies(ProjectHit hit, List<ProjectHit> missing,
                                             DependencyInstaller installer) {
        if (missing.isEmpty()) {
            return;
        }
        if (!confirmDependencies(hit.title, missing)) {
            setStatus("Installing " + hit.title + " without its " + missing.size() + " required dependency(ies)");
            return;
        }
        int total = missing.size();
        int index = 0;
        for (ProjectHit dep : missing) {
            checkInstallCancelled();
            index++;
            updateInstallProgress(index - 1, total,
                    "Installing dependency " + index + "/" + total + ": " + dep.title);
            try {
                installer.install(dep);
            } catch (InstallCancelledException cancelled) {
                throw cancelled;
            } catch (Exception ex) {
                log.warn("Could not install dependency {}", dep.title, ex);
                final String message = dep.title + " could not be installed:\n" + ex.getMessage();
                SwingUtilities.invokeLater(() -> Alert.showWarning("Dependency skipped", message));
            }
        }
    }

    private List<ProjectHit> resolveMissingModrinthDependencies(JsonObject version, ProjectHit hit) {
        JsonArray deps = version.has("dependencies") ? version.getAsJsonArray("dependencies") : null;
        if (deps == null || deps.size() == 0) {
            return new ArrayList<>();
        }
        List<String> ids = new ArrayList<>();
        for (JsonElement element : deps) {
            if (!element.isJsonObject()) {
                continue;
            }
            JsonObject dep = element.getAsJsonObject();
            String type = dep.has("dependency_type") ? dep.get("dependency_type").getAsString() : "";
            if (!"required".equals(type) || !dep.has("project_id")) {
                continue;
            }
            String id = dep.get("project_id").getAsString();
            if (id.equals(hit.projectId) || ids.contains(id)) {
                continue;
            }
            ids.add(id);
        }
        if (ids.isEmpty()) {
            return new ArrayList<>();
        }

        Map<String, String[]> projects = fetchModrinthProjects(ids);
        Set<String> installed = installedModIds();
        List<ProjectHit> missing = new ArrayList<>();
        for (String id : ids) {
            String[] info = projects.get(id);
            if (info == null) {
                continue;
            }
            if (installed.contains(info[1].toLowerCase(Locale.ROOT))
                    || installed.contains(info[0].toLowerCase(Locale.ROOT))) {
                continue;
            }
            missing.add(new ProjectHit("Modrinth", id, info[0], "dependency",
                    "Required dependency", 0L, "mod", "", new ArrayList<>()));
        }
        return missing;
    }

    private List<ProjectHit> resolveMissingCurseForgeDependencies(JsonObject file, ProjectHit hit) {
        if (!file.has("dependencies") || !file.get("dependencies").isJsonArray()) {
            return new ArrayList<>();
        }
        Set<String> installed = installedModIds();
        List<ProjectHit> missing = new ArrayList<>();
        for (JsonElement element : file.getAsJsonArray("dependencies")) {
            if (!element.isJsonObject()) {
                continue;
            }
            JsonObject dep = element.getAsJsonObject();
            int relation = dep.has("relationType") ? dep.get("relationType").getAsInt() : 0;
            if (relation != 3 || !dep.has("modId")) {
                continue;
            }
            String modId = String.valueOf(dep.get("modId").getAsLong());
            if (modId.equals(hit.projectId)) {
                continue;
            }
            try {
                JsonObject project = JsonParser.parseString(
                                FpsBoosterService.httpGetString(CURSEFORGE_API + "/mods/" + modId))
                        .getAsJsonObject().getAsJsonObject("data");
                String name = project.has("name") ? project.get("name").getAsString() : modId;
                String slug = project.has("slug") ? project.get("slug").getAsString() : name;
                String flatName = name.toLowerCase(Locale.ROOT).replace(" ", "");
                if (installed.contains(slug.toLowerCase(Locale.ROOT)) || installed.contains(flatName)) {
                    continue;
                }
                missing.add(new ProjectHit("CurseForge", modId, name, "dependency",
                        "Required dependency", 0L, "mod", "", new ArrayList<>()));
            } catch (Exception ex) {
                log.warn("Could not resolve CurseForge dependency {}", modId, ex);
            }
        }
        return missing;
    }

    private boolean confirmDependencies(String projectTitle, List<ProjectHit> dependencies) {
        StringBuilder list = new StringBuilder();
        int shown = Math.min(dependencies.size(), 10);
        for (int i = 0; i < shown; i++) {
            ProjectHit dep = dependencies.get(i);
            list.append("\n- ").append(dep.title).append("  (").append(dep.source).append(")");
        }
        if (dependencies.size() > shown) {
            list.append("\n- ... and ").append(dependencies.size() - shown).append(" more");
        }
        return Alert.showQuestion("Install required dependencies?",
                "\"" + projectTitle + "\" needs " + dependencies.size()
                        + " more mod(s) to work:" + list
                        + "\n\nInstall them as well? Choose No to install only "
                        + projectTitle + " (it will probably not load).");
    }

    private static Map<String, String[]> fetchModrinthProjects(List<String> projectIds) {
        Map<String, String[]> projects = new HashMap<>();
        JsonArray ids = new JsonArray();
        for (String id : projectIds) {
            ids.add(id);
        }
        try {
            String url = MODRINTH_API + "/projects?ids=" + URLEncoder.encode(ids.toString(), "UTF-8");
            JsonArray data = JsonParser.parseString(FpsBoosterService.httpGetString(url)).getAsJsonArray();
            for (JsonElement element : data) {
                JsonObject project = element.getAsJsonObject();
                if (!project.has("id")) {
                    continue;
                }
                String slug = project.has("slug") ? project.get("slug").getAsString()
                        : project.get("id").getAsString();
                String title = project.has("title") ? project.get("title").getAsString() : slug;
                projects.put(project.get("id").getAsString(), new String[]{title, slug});
            }
        } catch (Exception ex) {
            log.warn("Could not resolve Modrinth dependencies: {}", ex.getMessage());
        }
        return projects;
    }

    private Set<String> installedModIds() {
        Set<String> ids = new LinkedHashSet<>();
        File[] files = getTargetFolder("mods").listFiles();
        if (files == null) {
            return ids;
        }
        for (File file : files) {
            String name = file.getName();
            if (name.startsWith(".")) {
                continue;
            }
            if (!name.endsWith(".jar") && !name.endsWith(".jar.disabled")) {
                continue;
            }
            String modId = readModId(file);
            if (modId != null) {
                ids.add(modId.toLowerCase(Locale.ROOT));
            }
        }
        return ids;
    }

    private static String hashOf(JsonObject file, String kind) {
        if (file == null || !file.has("hashes") || file.get("hashes").isJsonNull()) {
            return "";
        }
        JsonElement hashes = file.get("hashes");
        if (hashes.isJsonObject()) {
            JsonObject object = hashes.getAsJsonObject();
            return object.has(kind) && !object.get(kind).isJsonNull() ? object.get(kind).getAsString() : "";
        }
        if (hashes.isJsonArray()) {
            // CurseForge: algo 1 = SHA-1, 2 = MD5 (only SHA-1 is verified here).
            int wanted = "sha1".equals(kind) ? 1 : -1;
            if (wanted < 0) {
                return "";
            }
            for (JsonElement element : hashes.getAsJsonArray()) {
                if (!element.isJsonObject()) {
                    continue;
                }
                JsonObject entry = element.getAsJsonObject();
                if (entry.has("algo") && entry.get("algo").getAsInt() == wanted && entry.has("value")) {
                    return entry.get("value").getAsString();
                }
            }
        }
        return "";
    }

    private static String readModId(File jar) {
        try (ZipFile zip = new ZipFile(jar)) {
            ZipEntry fabric = zip.getEntry("fabric.mod.json");
            if (fabric != null) {
                JsonObject json = JsonParser.parseString(readEntry(zip, fabric)).getAsJsonObject();
                if (json.has("id")) {
                    return json.get("id").getAsString();
                }
            }
            ZipEntry quilt = zip.getEntry("quilt.mod.json");
            if (quilt != null) {
                JsonObject root = JsonParser.parseString(readEntry(zip, quilt)).getAsJsonObject();
                if (root.has("quilt_loader") && root.getAsJsonObject("quilt_loader").has("id")) {
                    return root.getAsJsonObject("quilt_loader").get("id").getAsString();
                }
            }
            for (String tomlName : new String[]{"META-INF/mods.toml", "META-INF/neoforge.mods.toml"}) {
                ZipEntry toml = zip.getEntry(tomlName);
                if (toml != null) {
                    String modId = firstModId(readEntry(zip, toml));
                    if (modId != null) {
                        return modId;
                    }
                }
            }
        } catch (Exception ex) {
            log.debug("Could not read mod id from {}: {}", jar.getName(), ex.getMessage());
        }
        return null;
    }

    private static String readEntry(ZipFile zip, ZipEntry entry) throws IOException {
        try (InputStream in = zip.getInputStream(entry); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    private static String firstModId(String toml) {
        Matcher matcher = Pattern.compile("(?m)^\\s*modId\\s*=\\s*[\"']([^\"']+)[\"']").matcher(toml);
        return matcher.find() ? matcher.group(1) : null;
    }

    private static List<File> findInstalledMods(File dir, String modId, String newFileName) {
        List<File> found = new ArrayList<>();
        File[] files = dir.listFiles();
        if (files == null) {
            return found;
        }
        for (File file : files) {
            String name = file.getName();
            boolean isModJar = name.endsWith(".jar") || name.endsWith(".jar.disabled");
            if (!isModJar || name.startsWith(".")) {
                continue;
            }
            if (name.equals(newFileName) || name.equals(newFileName + ".disabled")) {
                // Same file name: the new build simply replaces it.
                continue;
            }
            if (modId.equals(readModId(file))) {
                found.add(file);
            }
        }
        return found;
    }

    private String folderForProjectType(String type) {
        switch (type) {
            case "shader":
                return "shaderpacks";
            case "resourcepack":
                return "resourcepacks";
            default:
                return "mods";
        }
    }

    private void installMrpack(File mrpackFile) throws IOException {
        JsonObject index = readZipJson(mrpackFile, "modrinth.index.json");
        if (index == null) {
            throw new IOException("Not a Modrinth modpack: modrinth.index.json is missing");
        }

        // The loader and game version come from the pack, not from whichever
        // instance happened to be selected: build a real instance for them.
        ModpackInstaller.PackTarget target = ModpackInstaller.readModrinthTarget(index);
        File gameDir;
        String instanceId = null;
        if (target.hasLoader()) {
            instanceId = createPackInstance(target);
            gameDir = ModpackInstaller.resolveInstanceDir(instanceId);
            setStatus("Installing " + target.describeLoader() + " pack into " + gameDir.getAbsolutePath());
        } else {
            gameDir = resolvePackDirWithoutInstance(index);
        }

        Path gamePath = gameDir.toPath().toAbsolutePath().normalize();

        // Overrides have to land in the instance folder, which only exists once the
        // loader profile has been written, so the archive is read a second time.
        try (ZipInputStream zis = new ZipInputStream(new FileInputStream(mrpackFile))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                checkInstallCancelled();
                String name = entry.getName();
                if ((name.startsWith("overrides/") || name.startsWith("client-overrides/")) && !entry.isDirectory()) {
                    String rel = name.substring(name.indexOf('/') + 1);
                    Path outPath = gamePath.resolve(rel).normalize();
                    if (!outPath.startsWith(gamePath)) {
                        throw new IOException("Blocked unsafe zip entry: " + name);
                    }
                    Files.createDirectories(outPath.getParent());
                    Files.copy(zis, outPath, StandardCopyOption.REPLACE_EXISTING);
                }
                zis.closeEntry();
            }
        }

        JsonArray files = index.has("files") ? index.getAsJsonArray("files") : new JsonArray();
        int total = files.size();
        List<String> failures = new ArrayList<>();
        for (int i = 0; i < total; i++) {
            checkInstallCancelled();
            JsonObject f = files.get(i).getAsJsonObject();
            String relPath = f.get("path").getAsString();
            updateInstallProgress(i, total, String.format("Downloading pack file %d/%d: %s", i + 1, total, relPath));
            JsonArray downloads = f.getAsJsonArray("downloads");
            if (downloads == null || downloads.size() == 0) {
                failures.add(relPath + " (no download url)");
                continue;
            }
            Path outPath = gamePath.resolve(relPath).normalize();
            if (!outPath.startsWith(gamePath)) {
                throw new IOException("Blocked unsafe modpack path: " + relPath);
            }
            Files.createDirectories(outPath.getParent());
            try {
                downloadWithRetries(downloads.get(0).getAsString(), outPath.toFile(),
                        hashOf(f, "sha1"), hashOf(f, "sha512"));
            } catch (IOException ex) {
                log.warn("Modpack file failed: {}", relPath, ex);
                failures.add(relPath + " (" + ex.getMessage() + ")");
            }
        }
        updateInstallProgress(total, total, null);
        reportPackResult("Modpack", gameDir, failures);
        selectInstance(instanceId);
    }

    /**
     * A pack without a loader creates no instance of its own, so its files go into
     * the folder of the version the user has selected. Like every other install it
     * refuses to fall back to the shared base folder, and the status bar says which
     * folder is used.
     */
    private File resolvePackDirWithoutInstance(JsonObject packJson) throws IOException {
        VersionSyncInfo selected = scene.loginForm.versions.getVersion();
        String name = packJson != null && packJson.has("name") && !packJson.get("name").isJsonNull()
                ? packJson.get("name").getAsString()
                : "This pack";
        File dir = FpsBoosterService.resolveGameDirOrNull(selected);
        if (dir == null) {
            String reason = selected == null
                    ? "no game version is selected"
                    : "version " + selected.getID() + " is not installed yet";
            throw new IOException("Cannot install " + name + ": " + reason
                    + ". Pick an installed version first so the pack does not land in the shared folder "
                    + MinecraftUtil.getWorkingDirectory(false).getAbsolutePath());
        }
        log.info("{} declares no loader; installing its files into {}", name, dir);
        setStatus(name + " declares no loader - installing into " + dir.getAbsolutePath());
        return dir;
    }

    private String createPackInstance(ModpackInstaller.PackTarget target) throws IOException {
        if (!target.isSupported()) {
            throw new IOException("This pack needs " + target.describeLoader()
                    + ". Install that loader version from the version list, then run the pack install again.");
        }
        String instanceId = ModpackInstaller.createInstance(target, this::setStatus, this::checkInstallCancelled);
        setStatus("Created instance " + instanceId + " for " + target.describeLoader());
        offerSeparateInstances(instanceId);
        return instanceId;
    }

    /**
     * A pack is the moment a shared game folder starts to hurt: its mods and
     * configs would mix with every other version. Asked before the pack's files
     * are written, so answering yes puts them straight into the instance folder.
     */
    private void offerSeparateInstances(String instanceId) {
        Configuration.SeparateDirs separateDirs = XploitLauncher.getInstance().getSettings().getSeparateDirs();
        if (separateDirs != null && separateDirs != Configuration.SeparateDirs.NONE) {
            return;
        }
        File base = MinecraftUtil.getWorkingDirectory(false);
        boolean enable = Alert.showQuestion("Separate game folders",
                "Instance " + instanceId + " is ready, but separate game folders are off, so this pack's mods\n"
                        + "and configs would be written into the shared folder " + base.getAbsolutePath() + ".\n\n"
                        + "Turn on one game folder per version family now? (Recommended)\n\n"
                        + "Versions then use home/<family> folders. Files already in " + base.getName()
                        + " stay where they are; only new installs and the game use the separate folders.");
        if (!enable) {
            setStatus("Pack will share " + base.getAbsolutePath() + " (separate game folders are off)");
            return;
        }
        XploitLauncher.getInstance().getSettings().setSeparateDirs(Configuration.SeparateDirs.FAMILY);
        setStatus("Separate game folders enabled - this pack gets its own instance folder");
    }

    private static JsonObject readZipJson(File zipFile, String entryName) throws IOException {
        try (ZipInputStream zis = new ZipInputStream(new FileInputStream(zipFile))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                if (entryName.equals(entry.getName())) {
                    ByteArrayOutputStream baos = new ByteArrayOutputStream();
                    byte[] buf = new byte[8192];
                    int r;
                    while ((r = zis.read(buf)) != -1) {
                        baos.write(buf, 0, r);
                    }
                    return JsonParser.parseString(new String(baos.toByteArray(), StandardCharsets.UTF_8)).getAsJsonObject();
                }
                zis.closeEntry();
            }
        }
        return null;
    }

    /** Selects a freshly created instance in the login screen version list. */
    private void selectInstance(String instanceId) {
        if (instanceId == null) {
            return;
        }
        SwingUtilities.invokeLater(() -> {
            JComboBox<?> combo = scene.loginForm.versions;
            for (int i = 0; i < combo.getItemCount(); i++) {
                Object item = combo.getItemAt(i);
                if (item instanceof VersionSyncInfo && instanceId.equals(((VersionSyncInfo) item).getID())) {
                    combo.setSelectedItem(item);
                    return;
                }
            }
            setStatus("Instance " + instanceId + " created — pick it in the version list");
        });
    }

    private void refreshFolderList() {
        String selected = (String) folderCombo.getSelectedItem();
        if (selected == null) {
            selected = "mods";
        }
        File dir = getTargetFolder(selected);
        File[] files = dir.listFiles();
        folderModel.clear();
        if (files != null) {
            for (File f : files) {
                if (f.isFile() && !f.getName().startsWith(".")) {
                    folderModel.addElement(new FileEntry(f));
                }
            }
        }
    }

    private void checkModUpdates() {
        // Updates are written next to the jars found here, so an unresolved
        // instance must not fall back to the shared base folder's mods.
        final File modsDir;
        try {
            modsDir = requireTargetFolder("mods", "check mod updates");
        } catch (IOException ex) {
            setStatus("Update check skipped: " + ex.getMessage());
            Alert.showWarning("Mod updates", ex.getMessage());
            return;
        }
        final String loader = resolveEffectiveLoader();
        final String mcVer = mcVersionField.getText().trim();

        checkUpdatesBtn.setEnabled(false);
        setStatus("Checking installed mods against Modrinth...");

        AsyncThread.execute(() -> {
            try {
                List<ModUpdateService.UpdateInfo> updates = ModUpdateService.check(modsDir, loader, mcVer);
                SwingUtilities.invokeLater(() -> {
                    checkUpdatesBtn.setEnabled(true);
                    if (updates.isEmpty()) {
                        setStatus("No updates found for Modrinth mods in this instance.");
                        Alert.showMessage("Mod updates",
                                "No updates found.\n\nOnly mods whose jar is known to Modrinth can be checked;"
                                        + " CurseForge or manually downloaded jars are skipped.");
                        return;
                    }
                    showUpdateDialog(updates);
                });
            } catch (Exception ex) {
                log.warn("Mod update check failed", ex);
                SwingUtilities.invokeLater(() -> {
                    checkUpdatesBtn.setEnabled(true);
                    setStatus("Update check failed: " + ex.getMessage());
                });
            }
        });
    }

    private void showUpdateDialog(List<ModUpdateService.UpdateInfo> updates) {
        JList<ModUpdateService.UpdateInfo> list = new JList<>(
                updates.toArray(new ModUpdateService.UpdateInfo[0]));
        list.setSelectionInterval(0, updates.size() - 1);
        list.setVisibleRowCount(Math.min(updates.size(), 12));

        JScrollPane scroll = new JScrollPane(list);
        scroll.setPreferredSize(new Dimension(560, Math.min(updates.size(), 12) * 22 + 12));

        JPanel wrapper = new JPanel(new BorderLayout(0, 6));
        wrapper.add(new JLabel(updates.size() + " update(s) available: " + describeTarget(
                mcVersionField.getText().trim(), resolveEffectiveLoader())), BorderLayout.NORTH);
        wrapper.add(scroll, BorderLayout.CENTER);

        int choice = JOptionPane.showConfirmDialog(this, wrapper, "Mod updates",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (choice != JOptionPane.OK_OPTION) {
            setStatus("Update cancelled");
            return;
        }
        List<ModUpdateService.UpdateInfo> selected = list.getSelectedValuesList();
        if (selected.isEmpty()) {
            setStatus("No update selected");
            return;
        }
        applyModUpdates(selected);
    }

    private void applyModUpdates(List<ModUpdateService.UpdateInfo> updates) {
        checkUpdatesBtn.setEnabled(false);
        AsyncThread.execute(() -> {
            List<String> failures = new ArrayList<>();
            int updated = 0;
            for (ModUpdateService.UpdateInfo info : updates) {
                setStatus("Updating " + info.title + " " + info.currentVersion + " -> " + info.newVersion + "...");
                try {
                    ModUpdateService.apply(info);
                    updated++;
                } catch (IOException ex) {
                    log.warn("Could not update {}", info.title, ex);
                    failures.add(info.title + " (" + ex.getMessage() + ")");
                }
            }
            final int updatedCount = updated;
            SwingUtilities.invokeLater(() -> {
                checkUpdatesBtn.setEnabled(true);
                refreshFolderList();
                setStatus("Updated " + updatedCount + " mod(s)"
                        + (failures.isEmpty() ? "" : ", " + failures.size() + " failed"));
                if (!failures.isEmpty()) {
                    Alert.showWarning("Update incomplete", failures.size()
                            + " mod(s) could not be updated:\n\n- " + String.join("\n- ", failures));
                }
            });
        });
    }

    private void toggleSelectedFile() {
        FileEntry entry = folderList.getSelectedValue();
        if (entry == null) {
            return;
        }
        File file = entry.file;
        String name = file.getName();
        File target = name.endsWith(".disabled")
                ? new File(file.getParentFile(), name.substring(0, name.length() - ".disabled".length()))
                : new File(file.getParentFile(), name + ".disabled");
        if (file.renameTo(target)) {
            setStatus("Renamed to " + target.getName());
            refreshFolderList();
        } else {
            Alert.showError("Rename Failed", "Could not toggle " + name);
        }
    }

    private void deleteSelectedFile() {
        FileEntry entry = folderList.getSelectedValue();
        if (entry == null) {
            return;
        }
        if (Alert.showQuestion("Delete File", "Delete " + entry.file.getName() + "?")) {
            if (entry.file.delete()) {
                setStatus("Deleted " + entry.file.getName());
                refreshFolderList();
            } else {
                Alert.showError("Delete Failed", "Could not delete " + entry.file.getName());
            }
        }
    }

    private void installLocalFile() {
        JFileChooser chooser = new JFileChooser();
        chooser.setFileFilter(new FileNameExtensionFilter("Mod / Pack Files (.jar, .zip, .mrpack)", "jar", "zip", "mrpack"));
        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        File src = chooser.getSelectedFile();
        String folder = (String) folderCombo.getSelectedItem();
        beginInstall(-1);
        AsyncThread.execute(() -> {
            try {
                if (src.getName().endsWith(".mrpack")) {
                    installMrpack(src);
                } else {
                    File dest = new File(requireTargetFolder(folder, "copy " + src.getName()), src.getName());
                    Files.copy(src.toPath(), dest.toPath(), StandardCopyOption.REPLACE_EXISTING);
                    setStatus("Copied " + src.getName() + " to " + folder + "/");
                }
                SwingUtilities.invokeLater(this::refreshFolderList);
            } catch (InstallCancelledException cancelled) {
                setStatus("Install cancelled");
            } catch (Exception ex) {
                log.warn("Local install failed", ex);
                setStatus("Install failed: " + ex.getMessage());
            } finally {
                finishInstall();
            }
        });
    }

    private void installFromUrl() {
        String input = JOptionPane.showInputDialog(
                this,
                "Paste direct download URL (.jar, .zip, or .mrpack):",
                "Install from URL",
                JOptionPane.PLAIN_MESSAGE
        );
        if (input == null || input.trim().isEmpty()) {
            return;
        }
        String urlStr = input.trim();
        String folder = (String) folderCombo.getSelectedItem();
        beginInstall(-1);
        setStatus("Downloading from URL...");

        AsyncThread.execute(() -> {
            try {
                String cleanPath = urlStr.split("\\?")[0];
                String name = cleanPath.substring(cleanPath.lastIndexOf('/') + 1);
                if (name.isEmpty()) {
                    name = "downloaded-mod.jar";
                }
                if (name.endsWith(".mrpack")) {
                    File tmp = File.createTempFile("xploit-url-", ".mrpack");
                    try {
                        FpsBoosterService.downloadFile(urlStr, tmp);
                        installMrpack(tmp);
                    } finally {
                        tmp.delete();
                    }
                } else {
                    File dest = new File(requireTargetFolder(folder, "install " + name), name);
                    FpsBoosterService.downloadFile(urlStr, dest);
                    setStatus("Installed " + name + " into " + folder + "/");
                }
                SwingUtilities.invokeLater(this::refreshFolderList);
            } catch (InstallCancelledException cancelled) {
                setStatus("Install cancelled");
            } catch (Exception ex) {
                log.warn("URL install failed", ex);
                setStatus("URL install failed: " + ex.getMessage());
                SwingUtilities.invokeLater(() -> Alert.showError("URL Install Failed", ex.getMessage()));
            } finally {
                finishInstall();
            }
        });
    }

    private void loadIconAsync(ProjectHit hit) {
        String cacheKey = hit.iconUrl == null ? "" : hit.iconUrl;
        if (iconCache.containsKey(cacheKey) || failedIcons.contains(cacheKey)) {
            return;
        }
        AsyncThread.execute(() -> {
            for (String candidate : iconCandidates(hit)) {
                BufferedImage img = fetchIcon(candidate);
                if (img != null) {
                    iconCache.put(cacheKey, toRoundedIcon(img));
                    SwingUtilities.invokeLater(searchList::repaint);
                    return;
                }
            }
            // Remember the miss so repaints do not refetch the same icon forever.
            failedIcons.add(cacheKey);
        });
    }

    private static List<String> iconCandidates(ProjectHit hit) {
        List<String> urls = new ArrayList<>();
        if (hit.iconUrl != null && !hit.iconUrl.isEmpty()) {
            urls.add(hit.iconUrl);
        }
        // Modrinth's icon_url is a WebP whose decoder may be missing at runtime;
        // the project's plain PNG is always available as a fallback.
        if ("Modrinth".equals(hit.source)) {
            urls.add("https://cdn.modrinth.com/data/" + hit.projectId + "/icon.png");
        }
        return urls;
    }

    private static void prepareImageReaders() {
        if (imageReadersReady) {
            return;
        }
        synchronized (ModManagerPanel.class) {
            if (imageReadersReady) {
                return;
            }
            ImageIO.scanForPlugins();
            // The launcher loads its libraries in a child class loader, where ImageIO's
            // service lookup can miss the bundled WebP decoder (Modrinth serves WebP
            // icons). Register that decoder explicitly instead of relying on the scan.
            try {
                Object spi = Class.forName("com.twelvemonkeys.imageio.plugins.webp.WebPImageReaderSpi")
                        .getDeclaredConstructor().newInstance();
                IIORegistry.getDefaultInstance().registerServiceProvider((ImageReaderSpi) spi, ImageReaderSpi.class);
                log.debug("Registered bundled WebP ImageIO reader");
            } catch (Throwable ignored) {
                // No bundled decoder available; icons fall back to the project PNG.
            }
            imageReadersReady = true;
        }
    }

    private static BufferedImage fetchIcon(String url) {
        prepareImageReaders();
        try {
            byte[] bytes = FpsBoosterService.httpGetBytes(url, 3 * 1024 * 1024);
            return ImageIO.read(new ByteArrayInputStream(bytes));
        } catch (Exception ex) {
            log.debug("Icon not available: {}", url, ex);
            return null;
        }
    }

    private static ImageIcon toRoundedIcon(BufferedImage img) {
        int size = SwingUtil.magnify(44);
        BufferedImage rounded = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2 = rounded.createGraphics();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g2.setClip(new java.awt.geom.RoundRectangle2D.Float(0, 0, size, size, 10, 10));
        g2.drawImage(img, 0, 0, size, size, null);
        g2.dispose();
        return new ImageIcon(rounded);
    }

    private static ImageIcon createPlaceholderIcon() {
        int size = SwingUtil.magnify(44);
        BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(40, 44, 52));
        g.fillRoundRect(0, 0, size, size, 10, 10);
        g.dispose();
        return new ImageIcon(img);
    }

    private static class ProjectHit {
        final String source;
        final String projectId;
        final String title;
        final String author;
        final String description;
        final long downloads;
        final String projectType;
        final String iconUrl;
        final List<String> categories;

        ProjectHit(String source, String projectId, String title, String author, String description,
                   long downloads, String projectType, String iconUrl, List<String> categories) {
            this.source = source;
            this.projectId = projectId;
            this.title = title;
            this.author = author;
            this.description = description;
            this.downloads = downloads;
            this.projectType = projectType;
            this.iconUrl = iconUrl;
            this.categories = categories;
        }
    }

    private static class ProjectCellRenderer extends DefaultListCellRenderer {
        private final Map<String, ImageIcon> iconCache;
        private final ImageIcon placeholderIcon;

        ProjectCellRenderer(Map<String, ImageIcon> iconCache, ImageIcon placeholderIcon) {
            this.iconCache = iconCache;
            this.placeholderIcon = placeholderIcon;
        }

        @Override
        public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean isSelected, boolean cellHasFocus) {
            JLabel label = (JLabel) super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
            if (value instanceof ProjectHit) {
                ProjectHit hit = (ProjectHit) value;
                ImageIcon icon = (hit.iconUrl != null && !hit.iconUrl.isEmpty())
                        ? iconCache.getOrDefault(hit.iconUrl, placeholderIcon)
                        : placeholderIcon;
                label.setIcon(icon);
                label.setIconTextGap(SwingUtil.magnify(12));
                label.setVerticalAlignment(SwingConstants.CENTER);

                String desc = hit.description.length() > 72 ? hit.description.substring(0, 72) + "..." : hit.description;
                String dl = formatDownloads(hit.downloads);
                String srcColor = "CurseForge".equals(hit.source) ? "#f97316" : "#6ee7b7";
                StringBuilder tags = new StringBuilder();
                tags.append("<span style='background-color:#1f2937;color:").append(srcColor).append(";'>&nbsp;")
                    .append(hit.source).append("&nbsp;</span>&nbsp;");
                for (String cat : hit.categories) {
                    tags.append("<span style='background-color:#272b33;color:#cbd5e1;'>&nbsp;")
                        .append(escapeHtml(cat))
                        .append("&nbsp;</span>&nbsp;");
                }
                label.setText(String.format(
                        "<html><b>%s</b> <span style='color:#9ca3af'>by %s</span> &nbsp;<span style='color:#6ee7b7'>%s</span><br>"
                        + "<span style='color:#9ca3af'>%s</span><br>%s</html>",
                        escapeHtml(hit.title), escapeHtml(hit.author), dl, escapeHtml(desc), tags));
                label.setBorder(BorderFactory.createCompoundBorder(
                        BorderFactory.createMatteBorder(0, 0, 1, 0, new Color(255, 255, 255, 22)),
                        BorderFactory.createEmptyBorder(6, 8, 6, 8)
                ));
            }
            return label;
        }

        private static String formatDownloads(long count) {
            if (count >= 1_000_000L) {
                return String.format("%.1fM", count / 1_000_000.0);
            }
            if (count >= 1_000L) {
                return String.format("%.1fK", count / 1_000.0);
            }
            return String.valueOf(count);
        }

        private static String escapeHtml(String s) {
            return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
        }
    }

    private static class FileEntry {
        final File file;

        FileEntry(File file) {
            this.file = file;
        }

        @Override
        public String toString() {
            long kb = Math.max(1, file.length() / 1024);
            String state = file.getName().endsWith(".disabled") ? " [DISABLED]" : "";
            return file.getName() + " (" + kb + " KB)" + state;
        }
    }
}
