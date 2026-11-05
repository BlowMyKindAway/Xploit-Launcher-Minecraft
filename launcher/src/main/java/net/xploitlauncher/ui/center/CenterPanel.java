package net.xploitlauncher.ui.center;

import lombok.Getter;
import net.xploitlauncher.XploitLauncher;
import net.xploitlauncher.configuration.Configuration;
import net.xploitlauncher.configuration.LangConfiguration;
import net.xploitlauncher.ui.block.Blockable;
import net.xploitlauncher.ui.block.BlockablePanel;
import net.xploitlauncher.ui.block.Blocker;
import net.xploitlauncher.ui.loc.Localizable;
import net.xploitlauncher.ui.loc.LocalizableLabel;
import net.xploitlauncher.ui.swing.Del;
import net.xploitlauncher.ui.swing.MagnifiedInsets;
import net.xploitlauncher.ui.swing.extended.ExtendedPanel;
import net.xploitlauncher.ui.swing.extended.UnblockablePanel;
import net.xploitlauncher.ui.swing.extended.VPanel;
import net.xploitlauncher.ui.theme.Theme;
import net.xploitlauncher.util.SwingUtil;
import net.xploitlauncher.util.U;

import javax.swing.*;
import java.awt.*;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;

public class CenterPanel extends VPanel implements Blockable {
    public static final CenterPanelTheme defaultTheme = new DefaultCenterPanelTheme();
    public static final CenterPanelTheme tipTheme = new TipPanelTheme();
    public static final CenterPanelTheme settingsTheme = new SettingsPanelTheme();
    public static final Insets defaultInsets = new MagnifiedInsets(5, 24, 18, 24);
    public static final Insets squareInsets = new MagnifiedInsets(15, 15, 15, 15);
    public static final Insets smallSquareInsets = new MagnifiedInsets(7, 7, 7, 7);
    public static final Insets smallSquareNoTopInsets = new MagnifiedInsets(5, 15, 5, 15);
    public static final Insets noInsets = new MagnifiedInsets(0, 0, 0, 0);
    protected static final int ARC_SIZE = 24;
    @Getter
    private final Insets insets;
    @Getter
    private final CenterPanelTheme theme;
    protected final ExtendedPanel messagePanel;
    protected final LocalizableLabel messageLabel;
    public final XploitLauncher tlauncher;
    public final Configuration global;
    public final LangConfiguration lang;

    public CenterPanel() {
        this(null, null);
    }

    public CenterPanel(Insets insets) {
        this(null, insets);
    }

    public CenterPanel(CenterPanelTheme theme) {
        this(theme, null);
    }

    public CenterPanel(CenterPanelTheme theme, Insets insets) {
        tlauncher = XploitLauncher.getInstance();
        global = tlauncher.getSettings();
        lang = tlauncher.getLang();
        this.theme = theme == null ? defaultTheme : theme;
        this.insets = insets == null ? defaultInsets : MagnifiedInsets.get(insets);
        setLayout(new BoxLayout(this, BoxLayout.PAGE_AXIS));
        messageLabel = new LocalizableLabel("  ");
        messageLabel.setVerticalAlignment(0);
        messageLabel.setHorizontalTextPosition(0);
        messageLabel.setAlignmentX(0.5F);
        messagePanel = new ExtendedPanel();
        messagePanel.setLayout(new BoxLayout(messagePanel, BoxLayout.Y_AXIS));
        messagePanel.setAlignmentX(0.5F);
        messagePanel.setInsets(new Insets(3, 0, 3, 0));
        messagePanel.add(messageLabel);
        themeChanged();
    }

    @Override
    public void updateUI() {
        themeChanged();
        super.updateUI();
    }

    private void themeChanged() {
        if (theme == null) {
            return;
        }
        setBackground(theme.getPanelBackground());
        messageLabel.setFont(getFont().deriveFont(Font.BOLD));
    }

    public void paintComponent(Graphics g0) {
        Graphics2D g = (Graphics2D) g0.create();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);

            int w = getWidth();
            int h = getHeight();
            int arc = Math.max(theme.getArc(), SwingUtil.magnify(24));

            // 1. Apple Glass Translucent Gradient Body
            LinearGradientPaint glassPaint = new LinearGradientPaint(
                0, 0, 0, h,
                new float[]{0.0f, 0.45f, 1.0f},
                new Color[]{
                    new Color(255, 255, 255, 175),
                    new Color(248, 250, 255, 135),
                    new Color(238, 242, 250, 110)
                }
            );
            g.setPaint(glassPaint);
            if (arc > 0) {
                g.fillRoundRect(0, 0, w, h, arc, arc);
            } else {
                g.fillRect(0, 0, w, h);
            }

            // 2. Apple Specular Edge / Rim Highlight (Frost Light Refraction)
            LinearGradientPaint borderPaint = new LinearGradientPaint(
                0, 0, 0, h,
                new float[]{0.0f, 0.5f, 1.0f},
                new Color[]{
                    new Color(255, 255, 255, 230),
                    new Color(255, 255, 255, 120),
                    new Color(255, 255, 255, 60)
                }
            );
            g.setPaint(borderPaint);
            g.setStroke(new BasicStroke(1.2f));
            if (arc > 0) {
                g.drawRoundRect(0, 0, w - 1, h - 1, arc, arc);
            } else {
                g.drawRect(0, 0, w - 1, h - 1);
            }

            // 3. Subtle inner specular gloss at top edge
            if (arc > 0) {
                g.setColor(new Color(255, 255, 255, 90));
                g.drawLine(arc / 2, 2, w - (arc / 2), 2);
            }
        } finally {
            g.dispose();
        }
        super.paintComponent(g0);
    }

    private void drawRect(Graphics2D g, double xy) {
        double ii = 2 * xy;
        double w = getWidth() - ii;
        double h = getHeight() - ii;
        Shape shape;
        if (theme.getArc() > 0) {
            double arc = theme.getArc() - ii;
            shape = new RoundRectangle2D.Double(xy, xy, w, h, arc, arc);
        } else {
            shape = new Rectangle2D.Double(xy, xy, w, h);
        }
        g.draw(shape);
    }

    protected Del del(int aligment) {
        return new Del(1, aligment, new Color(255, 255, 255, 60));
    }

    protected Del del(int aligment, int width, int height) {
        return new Del(1, aligment, width, height, new Color(255, 255, 255, 60));
    }

    public void defocus() {
        requestFocusInWindow();
    }

    public boolean setError(String message) {
        messageLabel.setForeground(theme.getFailure());
        messageLabel.setText(message != null && !message.isEmpty() ? message : " ");
        return false;
    }

    protected boolean setMessage(String message, Object... vars) {
        messageLabel.setForeground(theme.getFocus());
        messageLabel.setText(message != null && !message.isEmpty() ? message : " ", vars);
        return true;
    }

    protected boolean setMessage(String message) {
        return setMessage(message, Localizable.EMPTY_VARS);
    }

    public static BlockablePanel sepPan(final LayoutManager manager, Component... components) {
        BlockablePanel panel = new BlockablePanel(manager) {
            private static final long serialVersionUID = 1L;

            public Insets getInsets() {
                return CenterPanel.noInsets;
            }
        };
        panel.add(components);
        return panel;
    }

    public static BlockablePanel sepPan(Component... components) {
        return sepPan(new GridLayout(0, 1), components);
    }

    public static UnblockablePanel uSepPan(final LayoutManager manager, Component... components) {
        UnblockablePanel panel = new UnblockablePanel(manager) {
            private static final long serialVersionUID = 1L;

            public Insets getInsets() {
                return CenterPanel.noInsets;
            }
        };
        panel.add(components);
        return panel;
    }

    public static UnblockablePanel uSepPan(Component... components) {
        return uSepPan(new GridLayout(0, 1), components);
    }

    public void block(Object reason) {
        setEnabled(false);
        Blocker.blockComponents(this, reason);
    }

    public void unblock(Object reason) {
        setEnabled(true);
        Blocker.unblockComponents(this, reason);
    }
}
