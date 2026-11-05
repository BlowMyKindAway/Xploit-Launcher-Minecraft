package net.xploitlauncher.ui.editor;

import net.xploitlauncher.ui.block.Blockable;

public interface EditorField extends Blockable {
    String getSettingsValue();

    void setSettingsValue(String var1);

    boolean isValueValid();
}
