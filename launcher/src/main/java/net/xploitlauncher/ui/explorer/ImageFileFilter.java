package net.xploitlauncher.ui.explorer;

import net.xploitlauncher.ui.loc.Localizable;
import net.xploitlauncher.util.FileUtil;

import javax.swing.filechooser.FileFilter;
import java.io.File;
import java.util.regex.Pattern;

public class ImageFileFilter extends FileFilter {
    public static final Pattern extensionPattern = Pattern.compile("^(?:jp(?:e|)g|png)$", Pattern.CASE_INSENSITIVE);

    public boolean accept(File f) {
        String extension = FileUtil.getExtension(f);
        return extension == null || extensionPattern.matcher(extension).matches();
    }

    public String getDescription() {
        return Localizable.get("explorer.type.image");
    }
}
