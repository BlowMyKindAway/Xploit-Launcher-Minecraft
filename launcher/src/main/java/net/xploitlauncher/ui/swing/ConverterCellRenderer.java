package net.xploitlauncher.ui.swing;

import net.xploitlauncher.ui.converter.StringConverter;

public interface ConverterCellRenderer<T> {
    StringConverter<T> getConverter();
}
