package net.xploitlauncher.ui;

import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import net.xploitlauncher.XploitLauncher;
import net.xploitlauncher.configuration.BuildConfig;
import net.xploitlauncher.configuration.Configuration;
import net.xploitlauncher.configuration.LangConfiguration;
import net.xploitlauncher.configuration.SimpleConfiguration;
import net.xploitlauncher.portals.Portals;
import net.xploitlauncher.ui.alert.Alert;
import net.xploitlauncher.ui.block.Blocker;
import net.xploitlauncher.ui.frames.FeedbackFrame;
import net.xploitlauncher.ui.loc.Localizable;
import net.xploitlauncher.ui.loc.LocalizableMenuItem;
import net.xploitlauncher.ui.notice.NoticeManager;
import net.xploitlauncher.ui.swing.extended.ExtendedComponentAdapter;
import net.xploitlauncher.ui.theme.SystemTheme;
import net.xploitlauncher.ui.theme.Theme;
import net.xploitlauncher.util.IntegerArray;
import net.xploitlauncher.util.OS;
import net.xploitlauncher.util.SwingUtil;
import net.xploitlauncher.util.U;
import net.xploitlauncher.util.async.AsyncThread;
import net.xploitlauncher.util.shared.FlatLafConfiguration;

import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.io.File;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

@Slf4j
public class XploitLauncherFrame extends JFrame {
    public static final Dimension minSize = new Dimension(700, 600);
    public static final Dimension maxSize = new Dimension(1920, 1080);
    public static final float minFontSize = 12, maxFontSize = 18;
    @Getter
    private static float fontSize = 12f;
    public static double magnifyDimensions = 1.;
    private final XploitLauncherFrame instance = this;
    private final XploitLauncher xploitLauncher;
    private final Configuration settings;
    private final LangConfiguration lang;
    private final int[] windowSize;
    public final MainPane mp;
    private String brand;
    @Getter
    private final NoticeManager notices;

    public static void setFontSize(float size) {
        fontSize = size;
        magnifyDimensions = (fontSize * 16.f / 12.f) / 16.f;
    }

    public XploitLauncherFrame(XploitLauncher t) {
        xploitLauncher = t;
        settings = t.getSettings();
        lang = t.getLang();
        windowSize = settings.getLauncherWindowSize();
        SwingUtil.initFontSize((int) getFontSize());
        SwingUtil.setFavicons(this);
        setupUI();
        updateUILocale();
        setWindowSize();
        setWindowTitle();
        setDefaultCloseOperation(WindowConstants.HIDE_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowIconified(WindowEvent e) {
                mp.background.pauseBackground();
            }

            @Override
            public void windowDeiconified(WindowEvent e) {
                mp.background.startBackground();
            }

            public void windowActivated(WindowEvent e) {
                mp.background.startBackground();
            }

            public void windowDeactivated(WindowEvent e) {
                mp.background.pauseBackground();
            }

            @Override
            public void windowClosing(WindowEvent e) {
                if (settings.getBoolean("feedback") || xploitLauncher.getBootConfig().getFeedback() == null) {
                    instance.setVisible(false);
                    XploitLauncher.kill();
                    return;
                }

                String url;
                if (xploitLauncher.getBootConfig().getFeedback().containsKey(xploitLauncher.getSettings().getLocale().toString())) {
                    url = xploitLauncher.getBootConfig().getFeedback().get(xploitLauncher.getSettings().getLocale().toString());
                } else if (xploitLauncher.getBootConfig().getFeedback().containsKey("global")) {
                    url = xploitLauncher.getBootConfig().getFeedback().get("global");
                } else {
                    instance.setVisible(false);
                    XploitLauncher.kill();
                    return;
                }
                settings.set("feedback", true);
                new FeedbackFrame(XploitLauncherFrame.this, url);
            }
        });
        addComponentListener(new ExtendedComponentAdapter(this) {
            @Override
            public void onComponentResized() {
                if (mp != null && mp.defaultScene != null) {
                    boolean lock = getExtendedState() != 0;
                    IntegerArray arr = new IntegerArray(getWidth(), getHeight());
                    if (mp.defaultScene.settingsForm.isLoaded()) {
                        Blocker.setBlocked(mp.defaultScene.settingsForm.get().launcherResolution, "extended", lock);
                        if (!lock) {
                            mp.defaultScene.settingsForm.get().launcherResolution.setValue(arr);
                        }
                    }
                    if (!lock) {
                        settings.set("gui.size", arr);
                    }
                }
            }

            @Override
            public void componentShown(ComponentEvent e) {
                instance.validate();
                instance.repaint();
                instance.toFront();
                mp.background.startBackground();
            }

            @Override
            public void componentHidden(ComponentEvent e) {
                mp.background.pauseBackground();
            }
        });
        addWindowStateListener(e -> {
            int newState = XploitLauncherFrame.getExtendedStateFor(e.getNewState());
            if (newState != -1) {
                settings.set("gui.window", newState);
            }
        });
        notices = new NoticeManager(this, t.getBootConfig());
        mp = new MainPane(this);
        add(mp);
        log.trace("Packing main frame...");
        pack();
        log.trace("Resizing main pane...");
        mp.onResize();
        mp.background.loadBackground();
        if (XploitLauncher.getInstance().isDebug()) {
            TitleUpdater titleUpdater = new TitleUpdater();
            titleUpdater.self = AsyncThread.DELAYER.scheduleWithFixedDelay(
                    titleUpdater, 1, 1, TimeUnit.SECONDS
            );
        } else {
            setWindowTitle();
        }

        SwingUtilities.invokeLater(() -> {
            try {
                setVisible(true);
            } catch (RuntimeException rE) {
                log.warn("Hidden exception on setVisible(true)", rE);
            }
            int windowState = getExtendedStateFor(settings.getInteger("gui.window"));
            if (windowState == 0) {
                setLocationRelativeTo(null);
            } else {
                setExtendedState(windowState);
            }
        });

        AutoCloseable lafListener = Portals.getPortal().subscribeForColorSchemeChanges((colorScheme) -> updateLaf());
        addContainerListener(new ContainerAdapter() {
            @Override
            public void componentRemoved(ContainerEvent e) {
                try {
                    lafListener.close();
                } catch (Exception ignored) {
                }
            }
        });
    }

    public XploitLauncher getLauncher() {
        return xploitLauncher;
    }

    public Configuration getConfiguration() {
        return settings;
    }

    public void updateLocales() {
        try {
            xploitLauncher.reloadLocale();
        } catch (Exception var2) {
            log.warn("Cannot reload settings", var2);
            return;
        }

        LocalizableMenuItem.updateLocales();
        updateUILocale();
        notices.updateLocale();
        Localizable.updateContainer(this);
        setWindowTitle();
    }

    public void updateBrand() {
        StringBuilder brandBuilder = new StringBuilder();

        if (!XploitLauncher.getInstance().isDebug()) {
            brandBuilder.append(U.getMinorVersion(XploitLauncher.getVersion())).append(" ");
        }

        brandBuilder.append("[").append(BuildConfig.FULL_BRAND).append("]");

        if (XploitLauncher.getInstance().isDebug()) {
            brandBuilder.append(" [DEBUG]");
        }

        brand = brandBuilder.toString();
    }

    public void setWindowTitle() {
        setTitle("XploitLauncher");
    }

    private void setWindowSize() {
        int width = Math.min(windowSize[0], maxSize.width);
        int height = Math.min(windowSize[1], maxSize.height);
        Dimension curSize = new Dimension(width, height);
        setMinimumSize(SwingUtil.magnify(minSize));
        setPreferredSize(curSize);
    }

    private void setupUI() {
        if (OS.WINDOWS.isCurrent()) {
            UIManager.put("FileChooser.useSystemExtensionHiding", false); // https://bugs.java.com/bugdatabase/view_bug.do?bug_id=8179014
        }

        UIManager.put("FileChooser.newFolderErrorSeparator", ": ");
        UIManager.put("FileChooser.readOnly", Boolean.FALSE);
        UIManager.put("TabbedPane.contentOpaque", Boolean.FALSE);
        UIManager.put("TabbedPane.contentBorderInsets", new Insets(0, 0, 0, 0));
        UIManager.put("TabbedPane.tabInsets", new Insets(0, 8, 6, 8));

        String themeFile = settings.get("gui.theme");
        String name = null;
        InputStream in;

        try {
            if (themeFile != null && new File(themeFile).isFile()) {
                name = themeFile;
                in = Files.newInputStream(Paths.get(themeFile));
            } else {
                name = "modern";
                in = Theme.class.getResourceAsStream("theme.properties");
            }

            Theme.loadTheme(name, in);
        } catch (Exception e) {
            Alert.showError("Could not load theme: " + name, e);
        }
    }

    @SuppressWarnings("MismatchedQueryAndUpdateOfCollection")
    private SimpleConfiguration uiConfig;

    private void updateUILocale() {
        if (uiConfig == null) {
            try {
                uiConfig = new SimpleConfiguration(getClass().getResource("/lang/_ui.properties"));
            } catch (Exception var4) {
                return;
            }
        }

        for (String key : uiConfig.getKeys()) {
            String value = uiConfig.get(key);
            if (value != null) {
                UIManager.put(key, lang.get(value));
            }
        }

    }

    public void setSize(int width, int height) {
        if (getWidth() != width || getHeight() != height) {
            if (getExtendedState() == 0) {
                boolean show = isVisible();
                if (show) {
                    setVisible(false);
                }

                super.setSize(width, height);
                if (show) {
                    setVisible(true);
                    setLocationRelativeTo(null);
                }

            }
        }
    }

    public void setSize(Dimension d) {
        setSize(d.width, d.height);
    }

    public void updateLaf() {
        FlatLafConfiguration config = FlatLafConfiguration.parseFromMap(XploitLauncher.getInstance().getSettings());
        FlatLaf.initialize(config, true);
        SystemTheme.getSystemTheme().updateUI();
        FlatLaf.updateLafInWindows();
    }

    private static int getExtendedStateFor(int state) {
        switch (state) {
            case 0:
            case 2:
            case 4:
            case 6:
                return state;
            case 1:
            case 3:
            case 5:
            default:
                return -1;
        }
    }

    private class TitleUpdater implements Runnable {
        private ScheduledFuture<?> self;

        public void run() {
            SwingUtil.later(() -> {
                if (isDisplayable()) {
                    setWindowTitle();
                } else if (self != null) {
                    self.cancel(true);
                    self = null;
                }
            });
        }
    }
}
