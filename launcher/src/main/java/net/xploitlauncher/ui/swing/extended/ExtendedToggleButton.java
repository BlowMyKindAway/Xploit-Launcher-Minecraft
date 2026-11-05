package net.xploitlauncher.ui.swing.extended;

import net.xploitlauncher.ui.XploitLauncherFrame;
import net.xploitlauncher.ui.theme.Theme;

import javax.swing.*;

public class ExtendedToggleButton extends JToggleButton {

    public ExtendedToggleButton() {
        init();
    }

    public ExtendedToggleButton(Icon icon) {
        super(icon);
        init();
    }

    private void init() {
        setFont(getFont().deriveFont(XploitLauncherFrame.getFontSize()));
        setOpaque(false);
    }

    @Override
    public void updateUI() {
        Theme.setup(this);
        super.updateUI();
    }
}
