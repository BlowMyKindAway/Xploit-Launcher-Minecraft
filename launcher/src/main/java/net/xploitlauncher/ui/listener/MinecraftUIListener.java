package net.xploitlauncher.ui.listener;

import net.xploitlauncher.XploitLauncher;
import net.xploitlauncher.configuration.BuildConfig;
import net.xploitlauncher.configuration.Configuration;
import net.xploitlauncher.configuration.LangConfiguration;
import net.xploitlauncher.minecraft.crash.Crash;
import net.xploitlauncher.minecraft.crash.CrashManager;
import net.xploitlauncher.minecraft.crash.CrashManagerListener;
import net.xploitlauncher.minecraft.crash.SwingCrashManagerListener;
import net.xploitlauncher.minecraft.launcher.MinecraftException;
import net.xploitlauncher.minecraft.launcher.MinecraftListener;
import net.xploitlauncher.ui.alert.Alert;
import net.xploitlauncher.ui.crash.CrashProcessingFrame;
import net.xploitlauncher.ui.loc.LocalizableComponent;
import net.xploitlauncher.ui.swing.DelayedComponent;
import net.xploitlauncher.ui.swing.DelayedComponentLoader;
import net.xploitlauncher.util.SwingUtil;

public class MinecraftUIListener implements MinecraftListener, CrashManagerListener, LocalizableComponent {
    private final DelayedComponent<CrashProcessingFrame> crashFrame;

    private final XploitLauncher t;
    private final LangConfiguration lang;

    public MinecraftUIListener(XploitLauncher tlauncher) {
        t = tlauncher;
        lang = t.getLang();
        crashFrame = new DelayedComponent<>(new DelayedComponentLoader<CrashProcessingFrame>() {
            @Override
            public CrashProcessingFrame loadComponent() {
                return new CrashProcessingFrame();
            }

            @Override
            public void onComponentLoaded(CrashProcessingFrame loaded) {
                XploitLauncher.getInstance().getFrame().updateLocales();
            }
        });
    }

    public DelayedComponent<CrashProcessingFrame> getCrashProcessingFrame() {
        return crashFrame;
    }

    public void onMinecraftPrepare() {
    }

    public void onMinecraftAbort() {
    }

    public void onMinecraftLaunch() {
        if (!t.getSettings().getActionOnLaunch().equals(Configuration.ActionOnLaunch.NOTHING)) {
            SwingUtil.later(() -> t.getFrame().setVisible(false));
        }
        String version = t.getMinecraftLauncher().getVersion();
        net.xploitlauncher.minecraft.Server server = t.getMinecraftLauncher().getServer();
        net.xploitlauncher.discord.DiscordRPC.setPlaying(version, server != null ? server.getFullAddress() : null);
    }

    public void onMinecraftClose() {
        if (t.getMinecraftLauncher().isLaunchAssist()) {
            SwingUtil.later(() -> {
                t.getFrame().setVisible(true);
                t.getFrame().getNotices().selectRandom();
            });
        }
        net.xploitlauncher.discord.DiscordRPC.setInLauncher();
    }

    public void onMinecraftError(Throwable throwable) {
        Alert.showLocError("launcher.error.title", "launcher.error.unknown", throwable);
    }

    public void onMinecraftKnownError(MinecraftException exception) {
        Alert.showError(lang.get("launcher.error.title"), lang.get("launcher.error." + exception.getLangPath(), (Object[]) exception.getLangVars()), exception.getCause());
    }

    @Override
    public void onCrashManagerInit(CrashManager manager) {
        manager.addListener(new SwingCrashManagerListener(this));
        manager.addListener(new SwingCrashManagerListener(crashFrame.get()));
    }

    @Override
    public void onCrashManagerProcessing(CrashManager manager) {
    }

    @Override
    public void onCrashManagerComplete(CrashManager manager, Crash crash) {
    }

    @Override
    public void onCrashManagerCancelled(CrashManager manager) {
    }

    @Override
    public void onCrashManagerFailed(CrashManager manager, Exception e) {
        Alert.showLocError("crash.error", BuildConfig.SUPPORT_EMAIL);
    }

    @Override
    public void updateLocale() {
        SwingUtil.later(() -> {
            if (crashFrame.isLoaded()) {
                crashFrame.get().updateLocale();
            }
        });
    }
}
