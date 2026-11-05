package net.xploitlauncher.ui.notice;

import net.xploitlauncher.XploitLauncher;
import net.xploitlauncher.ui.MainPane;
import net.xploitlauncher.ui.alert.Alert;
import net.xploitlauncher.ui.loc.Localizable;
import net.xploitlauncher.ui.loc.LocalizableMenuItem;
import net.xploitlauncher.ui.scenes.PseudoScene;
import net.xploitlauncher.ui.swing.DelayedComponent;

import javax.swing.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class OpenSceneAction extends NoticeAction {
    private final String sceneName;
    private final Map<String, String> translations;

    OpenSceneAction(String sceneName, Map<String, String> translations) {
        super("open_scene");
        this.sceneName = sceneName;
        this.translations = translations;
    }

    @Override
    Runnable getRunnable() {
        return this::openScene;
    }

    @Override
    List<? extends JMenuItem> getMenuItemList() {
        List<JMenuItem> list = new ArrayList<>();

        JMenuItem item = new LocalizableMenuItem(translations.getOrDefault(Localizable.get().getLocale().toString(), "en_US"));
        item.addActionListener(e -> openScene());
        list.add(item);

        return list;
    }

    private void openScene() {
        MainPane mp = XploitLauncher.getInstance().getFrame().mp;
        DelayedComponent<? extends PseudoScene> scene = mp.scenes.get(sceneName);
        if (scene == null) {
            Alert.showError("Scene not found", null);
            return;
        }
        mp.setScene(scene);
    }
}
