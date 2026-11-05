package net.xploitlauncher.ui.background;

import lombok.extern.slf4j.Slf4j;
import net.xploitlauncher.XploitLauncher;
import net.xploitlauncher.ui.MainPane;
import net.xploitlauncher.ui.background.fx.FxAudioPlayer;
import net.xploitlauncher.ui.background.fx.MediaFxBackground;
import net.xploitlauncher.ui.images.Images;
import net.xploitlauncher.ui.images.ResourceNotFoundException;
import net.xploitlauncher.ui.swing.extended.ExtendedLayeredPane;
import net.xploitlauncher.util.Lazy;
import net.xploitlauncher.util.shared.JavaVersion;

import javax.swing.*;
import java.net.URL;

@Slf4j
public final class BackgroundManager extends ExtendedLayeredPane {
    private final static int BACKGROUND_INDEX = 1, COVER_INDEX = Integer.MAX_VALUE;
    final Worker worker;
    final Cover cover;

    private final Lazy<ImageBackground> imageBackground;
    public final Lazy<OldAnimatedBackground> oldBackground;
    private final FXWrapper<MediaFxBackground> mediaFxBackground;

    private IBackground background;

    public BackgroundManager(MainPane pane) {
        super(pane);

        worker = new Worker(this);

        cover = new Cover();
        add(cover, COVER_INDEX);

        imageBackground = Lazy.of(ImageBackground::new);
        oldBackground = Lazy.of(OldAnimatedBackground::new);
        FXWrapper<MediaFxBackground> _mediaFxBackground = null;
        try {
            if (JavaVersion.getCurrent().getMajor() >= 11) {
                _mediaFxBackground = new FXWrapper<>(MediaFxBackground.class);
            } else {
                log.info("MediaFxBackground is not be available because it requires Java 11+");
            }
        } catch (Throwable t) {
            log.info("MediaFxBackground will not be available: {}", t.toString());
            log.debug("Detailed exception", t);
        }
        mediaFxBackground = _mediaFxBackground;
    }

    public boolean isMediaFxAvailable() {
        return mediaFxBackground != null;
    }

    void setBackground(IBackground background) {
        if (this.background == background) {
            return;
        }

        if (this.background != null) {
            this.background.pauseBackground();
            remove((JComponent) this.background);
        }

        if (background != null) {
            add((JComponent) background, BACKGROUND_INDEX);
            background.startBackground();
        }

        this.background = background;
        onResize();
    }

    public void startBackground() {
        if (background != null) {
            background.startBackground();
        }
    }

    public void pauseBackground() {
        if (background != null) {
            background.pauseBackground();
        }
    }

    public void loadBackground() {
        String path = XploitLauncher.getInstance().getSettings().get("gui.background");
        if (path == null) {
            java.io.File localSunset = new java.io.File("minecraft-sunset.mp4");
            if (!localSunset.isFile()) {
                java.io.File tlauncherDir = new java.io.File(net.xploitlauncher.util.MinecraftUtil.getSystemRelatedDirectory(".tlauncher"), "backgrounds");
                java.io.File extracted = new java.io.File(tlauncherDir, "minecraft-sunset.mp4");
                if (extracted.isFile()) {
                    localSunset = extracted;
                } else {
                    try (java.io.InputStream in = getClass().getResourceAsStream("/net/xploitlauncher/ui/background/minecraft-sunset.mp4")) {
                        if (in != null) {
                            tlauncherDir.mkdirs();
                            java.nio.file.Files.copy(in, extracted.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                            localSunset = extracted;
                        }
                    } catch (Exception ignored) {
                    }
                }
            }
            if (!localSunset.isFile()) {
                java.io.File downloadedSunset = new java.io.File(System.getProperty("user.home"), "Downloads/minecraft-sunset.3840x2160.mp4");
                if (downloadedSunset.isFile()) {
                    localSunset = downloadedSunset;
                }
            }
            if (localSunset.isFile()) {
                path = localSunset.getAbsolutePath();
            }
        }
        if (path != null && mediaFxBackground != null && (path.endsWith(".mp4") || path.endsWith(".flv"))) {
            worker.setBackground(mediaFxBackground, path);
        } else {
            if (nostalgic) {
                OldAnimatedBackground nostalgicBackground = oldBackground.get();
                nostalgicBackground.getAudioPlayer().value().ifPresent(FxAudioPlayer::play);
                worker.setBackground(nostalgicBackground, path);
            } else {
                worker.setBackground(imageBackground.get(), path);
            }
        }
    }

    private boolean nostalgic;

    public void setNostalgic(boolean state) {
        this.nostalgic = state;
        this.loadBackground();
    }
}
