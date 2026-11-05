package net.xploitlauncher.ui.frames;

import lombok.extern.slf4j.Slf4j;
import net.xploitlauncher.XploitLauncher;
import net.xploitlauncher.configuration.BuildConfig;
import net.xploitlauncher.managers.ProfileManager;
import net.xploitlauncher.ui.alert.Alert;
import net.xploitlauncher.ui.editor.EditorFileField;
import net.xploitlauncher.ui.explorer.FileExplorer;
import net.xploitlauncher.ui.loc.LocalizableButton;
import net.xploitlauncher.ui.loc.LocalizableLabel;
import net.xploitlauncher.ui.swing.extended.ExtendedPanel;
import net.xploitlauncher.util.FileUtil;
import net.xploitlauncher.util.MinecraftUtil;
import net.xploitlauncher.util.OS;
import net.xploitlauncher.util.SwingUtil;

import java.awt.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;

@Slf4j
public class NewFolderFrame extends VActionFrame {
    private final XploitLauncher t;

    public NewFolderFrame(final XploitLauncher t, File file) {
        super(SwingUtil.magnify(500));

        this.t = t;

        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setTitlePath("newfolder.title");
        getHead().setText("newfolder.head");
        getBodyText().setText("newfolder.body");

        FileExplorer dirExplorer;
        try {
            dirExplorer = FileExplorer.newExplorer();
            dirExplorer.setFileSelectionMode(FileExplorer.DIRECTORIES_ONLY);
            dirExplorer.setFileHidingEnabled(false);
        } catch (Exception e) {
            dirExplorer = null;
        }

        GridBagConstraints c;

        final EditorFileField fileField = new EditorFileField("newfolder.select.prompt", "newfolder.select.browse", dirExplorer, false, false);
        fileField.setSettingsValue(file.getAbsolutePath());
        ExtendedPanel fileFieldShell = new ExtendedPanel();
        fileFieldShell.setLayout(new GridBagLayout());
        c = new GridBagConstraints();
        c.fill = GridBagConstraints.HORIZONTAL;
        c.weightx = 1.0;
        c.gridx = 0;
        c.gridy = 0;
        fileFieldShell.add(new LocalizableLabel("newfolder.select.title"), c);
        ++c.gridy;
        fileFieldShell.add(fileField, c);
        getBody().add(fileFieldShell);

        getFooter().setLayout(new GridBagLayout());

        c = new GridBagConstraints();
        c.gridx = -1;
        c.gridx++;
        c.weightx = 0.0;
        c.fill = GridBagConstraints.VERTICAL;
        LocalizableButton cancelButton = new LocalizableButton("newfolder.button.cancel");
        cancelButton.addActionListener(e -> dispose());
        getFooter().add(cancelButton, c);

        c.gridx++;
        c.weightx = 1.0;
        c.fill = GridBagConstraints.HORIZONTAL;
        getFooter().add(new ExtendedPanel(), c);

        c.gridx++;
        c.weightx = 0.0;
        c.fill = GridBagConstraints.VERTICAL;
        final LocalizableButton okButton = new LocalizableButton("newfolder.button.ok");
        okButton.setPreferredSize(SwingUtil.magnify(new Dimension(150, 40)));
        okButton.addActionListener(e -> changeFolder(fileField.isValueValid() ? fileField.getSelectedFile() : null));
        getFooter().add(okButton, c);

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowActivated(WindowEvent e) {
                okButton.requestFocus();
            }
        });

        pack();
    }

    private void changeFolder(File folder) {
        if (folder == null) {
            Alert.showLocError("newfolder.select.error");
            return;
        }

        File currentFolder = MinecraftUtil.getWorkingDirectory();
        if (folder.getAbsolutePath().startsWith(currentFolder.getAbsolutePath())) {
            Alert.showLocError("newfolder.select.error.title", "newfolder.select.error.inside", null);
            return;
        }

        t.getSettings().set("minecraft.gamedir", folder.getAbsolutePath());
        log.info("User selected new game folder using NewFolderFrame: {}", folder);
        dispose();
    }

    public static boolean shouldWeMoveFrom(File currentDir) {
        if (currentDir == null) {
            return true;
        }

        if (!currentDir.isDirectory()) {
            try {
                FileUtil.createFolder(currentDir);
            } catch (Exception e) {
                log.warn("Not accessible: {}", currentDir);
                currentDir.delete();
                return true;
            }
            return false;
        }

        if (!(currentDir.canRead() && currentDir.canWrite() && currentDir.canExecute())) {
            log.warn("Is either not readable/writable/executable: {}", currentDir);
            return true;
        }

        File[] list = currentDir.listFiles();

        if (list == null) {
            log.warn("Couldn't list files (returned null) in {}", currentDir);
            return true;
        }

        if (list.length == 0) {
            return false;
        }

        File profileFile = new File(currentDir, ProfileManager.DEFAULT_PROFILE_FILENAME);
        if (profileFile.isFile()) {
            log.warn("Contains profile file: {}", profileFile);
            return false;
        }
        return true;
    }

    public static File selectDestination() {
        ArrayList<File> suggestions = new ArrayList<>();

        if (OS.WINDOWS.isCurrent()) {
            suggestions.addAll(Arrays.asList(
                    new File("D:\\Games\\Minecraft"),
                    new File("C:\\Games\\Minecraft")
            ));
        }

        suggestions.addAll(Collections.singletonList(
                MinecraftUtil.getSystemRelatedDirectory("minecraft")
        ));

        suggestions.addAll(Arrays.asList(
                MinecraftUtil.getSystemRelatedDirectory("Minecraft", false),
                MinecraftUtil.getSystemRelatedDirectory("tlauncher/" + BuildConfig.SHORT_BRAND)
        ));

        for (File suggestion : suggestions) {
            if (!shouldWeMoveFrom(suggestion)) {
                return suggestion;
            }
        }

        return null;
    }
}
