package net.xploitlauncher.ui.notice;

import net.xploitlauncher.XploitLauncher;
import net.xploitlauncher.ui.alert.Alert;
import net.xploitlauncher.ui.loc.LocalizableMenuItem;
import net.xploitlauncher.ui.login.LoginForm;
import net.xploitlauncher.util.OS;
import net.minecraft.launcher.updater.VersionSyncInfo;

import javax.swing.*;
import java.util.ArrayList;
import java.util.List;

public class LauncherNoticeAction extends NoticeAction {
    private final String launcherName, downloadUrl;

    LauncherNoticeAction(String launcherName, String downloadUrl) {
        super("launcher");
        this.launcherName = launcherName;
        this.downloadUrl = downloadUrl;
    }

    @Override
    Runnable getRunnable() {
        return this::startLauncher;
    }

    @Override
    List<? extends JMenuItem> getMenuItemList() {
        List<LocalizableMenuItem> list = new ArrayList<>();
        LocalizableMenuItem launchItem = new LocalizableMenuItem(L10N_PREFIX + "start", launcherName);
        launchItem.addActionListener(e -> startLauncher());
        list.add(launchItem);
        if (downloadUrl != null) {
            LocalizableMenuItem downloadItem = new LocalizableMenuItem(L10N_PREFIX + "download");
            downloadItem.addActionListener(e -> OS.openLink(downloadUrl));
            list.add(downloadItem);
        }
        return list;
    }

    private void startLauncher() {
        VersionSyncInfo vs = XploitLauncher.getInstance().getVersionManager().getVersionSyncInfo(launcherName);
        if (vs == null) {
            if (downloadUrl == null) {
                Alert.showLocError(L10N_PREFIX + "start.error.not-found");
            } else {
                if (Alert.showLocQuestion(L10N_PREFIX + "start.error.not-found.download")) {
                    OS.openLink(downloadUrl);
                }
            }
            return;
        }
        LoginForm lf = XploitLauncher.getInstance().getFrame().mp.defaultScene.loginForm;
        lf.startLauncher(vs, null, 0);
    }
}
