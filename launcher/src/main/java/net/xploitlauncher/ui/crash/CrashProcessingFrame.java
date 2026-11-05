package net.xploitlauncher.ui.crash;

import net.xploitlauncher.XploitLauncher;
import net.xploitlauncher.configuration.Configuration;
import net.xploitlauncher.minecraft.crash.Crash;
import net.xploitlauncher.minecraft.crash.CrashManager;
import net.xploitlauncher.minecraft.crash.CrashManagerListener;
import net.xploitlauncher.ui.frames.BActionFrame;
import net.xploitlauncher.ui.images.Images;
import net.xploitlauncher.ui.progress.ProgressBar;
import net.xploitlauncher.util.SwingUtil;

import java.awt.*;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;

public class CrashProcessingFrame extends BActionFrame implements CrashManagerListener {
    private CrashFrame frame;

    private CrashManager manager;

    public CrashProcessingFrame() {

        setMinimumSize(SwingUtil.magnify(new Dimension(500, 150)));
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                if (manager != null) {
                    manager.cancel();
                }
            }
        });
        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentHidden(ComponentEvent e) {
                if (manager != null && XploitLauncher.getInstance().getSettings().getActionOnLaunch() ==
                        Configuration.ActionOnLaunch.EXIT) {
                    XploitLauncher.kill();
                }
            }
        });

        setTitlePath("crash.loading.title");
        getHead().setText("crash.loading.head");

        ProgressBar progress = new ProgressBar();
        progress.setPreferredSize(new Dimension(1, SwingUtil.magnify(32)));
        progress.setIndeterminate(true);
        getBody().setCenter(progress);
        getBody().setWest(Images.getIcon32("lightbulb-o"));
    }

    public CrashFrame getCrashFrame() {
        return frame;
    }

    @Override
    public void onCrashManagerProcessing(CrashManager manager) {
        this.manager = manager;
        showAtCenter();
    }

    @Override
    public void onCrashManagerComplete(CrashManager manager, Crash crash) {
        this.manager = null;
        final CrashFrame localFrame = new CrashFrame();
        localFrame.addWindowListener(new WindowAdapter() {
            @Override
            public void windowDeactivated(WindowEvent e) {
                localFrame.removeWindowListener(this);
                frame = null;
            }
        });
        frame = localFrame;
        localFrame.setCrash(crash);
        setVisible(false);
    }

    @Override
    public void onCrashManagerCancelled(CrashManager manager) {
        this.manager = null;
        setVisible(false);
    }

    @Override
    public void onCrashManagerFailed(CrashManager manager, Exception e) {
        this.manager = null;
        setVisible(false);
    }

    @Override
    public void updateLocale() {
        super.updateLocale();
        final CrashFrame localFrame = frame;
        if (localFrame != null) {
            localFrame.updateLocale();
        }
    }
}
