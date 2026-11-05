package net.xploitlauncher.ui.swing;

import net.xploitlauncher.ui.XploitLauncherFrame;

import java.awt.*;

public class MagnifiedInsets extends Insets {
    /**
     * Creates and initializes a new <code>Insets</code> object with the
     * specified top, left, bottom, and right insets.
     *
     * @param top    the inset from the top.
     * @param left   the inset from the left.
     * @param bottom the inset from the bottom.
     * @param right  the inset from the right.
     */
    public MagnifiedInsets(int top, int left, int bottom, int right) {
        super((int) (top * XploitLauncherFrame.magnifyDimensions),
                (int) (left * XploitLauncherFrame.magnifyDimensions),
                (int) (bottom * XploitLauncherFrame.magnifyDimensions),
                (int) (right * XploitLauncherFrame.magnifyDimensions)
        );
    }

    public static MagnifiedInsets get(Insets insets) {
        if (insets == null)
            throw new NullPointerException();

        if (insets instanceof MagnifiedInsets)
            return (MagnifiedInsets) insets;

        return new MagnifiedInsets(insets.top, insets.left, insets.bottom, insets.right);
    }
}
