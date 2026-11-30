package net.xploitlauncher.ui.login.buttons;

import net.xploitlauncher.ui.block.Unblockable;
import net.xploitlauncher.ui.images.Images;
import net.xploitlauncher.ui.loc.LocalizableButton;
import net.xploitlauncher.ui.login.LoginForm;
import net.xploitlauncher.ui.scenes.DefaultScene;

public class ModManagerButton extends LocalizableButton implements Unblockable {
    private static final long serialVersionUID = 1L;

    ModManagerButton(LoginForm loginForm) {
        setToolTipText("Mods & Modpacks (Modrinth)");
        setIcon(Images.getIcon24("download"));
        addActionListener(e -> loginForm.scene.toggleSidePanel(DefaultScene.SidePanel.MODS));
    }
}
