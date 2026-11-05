package net.xploitlauncher.ui.listener;

import net.xploitlauncher.XploitLauncher;
import net.xploitlauncher.minecraft.launcher.MinecraftExtendedListener;
import net.xploitlauncher.minecraft.launcher.MinecraftListener;
import net.xploitlauncher.minecraft.launcher.SwingMinecraftExtendedListener;
import net.xploitlauncher.minecraft.launcher.SwingMinecraftListener;
import net.xploitlauncher.ui.loc.LocalizableComponent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class UIListeners implements LocalizableComponent {
    private final MinecraftUIListener minecraftUIListener;
    private final List<MinecraftListener> minecraftListeners = new ArrayList<>();
    private final VersionManagerUIListener versionManagerUIListener;

    public UIListeners(XploitLauncher tlauncher) {
        this.minecraftListeners.add(minecraftUIListener = new MinecraftUIListener(tlauncher));
        this.versionManagerUIListener = new VersionManagerUIListener(tlauncher);
    }

    public MinecraftUIListener getMinecraftUIListener() {
        return minecraftUIListener;
    }

    public List<MinecraftListener> getMinecraftListeners() {
        return Collections.unmodifiableList(minecraftListeners);
    }

    public void registerMinecraftLauncherListener(MinecraftListener listener) {
        this.minecraftListeners.add(new SwingMinecraftListener(listener));
    }

    public void registerMinecraftLauncherListener(MinecraftExtendedListener listener) {
        this.minecraftListeners.add(new SwingMinecraftExtendedListener(listener));
    }

    public VersionManagerUIListener getVersionManagerUIListener() {
        return versionManagerUIListener;
    }

    @Override
    public void updateLocale() {
        for (MinecraftListener l : minecraftListeners) {
            if (l instanceof LocalizableComponent) {
                ((LocalizableComponent) l).updateLocale();
            }
        }
    }
}
