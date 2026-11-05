package net.xploitlauncher.ui.account;

import net.xploitlauncher.ui.loc.Localizable;
import net.xploitlauncher.ui.loc.LocalizableComponent;
import net.xploitlauncher.ui.swing.editor.EditorPane;
import net.xploitlauncher.ui.swing.extended.HtmlSubstitutor;
import net.xploitlauncher.util.git.TokenReplacingReader;

import java.awt.*;
import java.util.Objects;

public class AccountSuccess extends EditorPane implements LocalizableComponent, AccountMultipaneComp {
    private final PaneMode mode;

    public AccountSuccess(PaneMode mode) {
        this.mode = Objects.requireNonNull(mode, "mode");
        updateLocale();
    }

    @Override
    public void updateLocale() {
        setText(TokenReplacingReader.resolveVars(Localizable.get("account.manager.multipane.success.body"), new HtmlSubstitutor()));
    }

    @Override
    public Component multipaneComp() {
        return this;
    }

    @Override
    public String multipaneName() {
        return "success-" + mode.toString().toLowerCase(java.util.Locale.ROOT);
    }

    @Override
    public boolean multipaneLocksView() {
        return false;
    }

    @Override
    public void multipaneShown(boolean gotBack) {

    }
}
