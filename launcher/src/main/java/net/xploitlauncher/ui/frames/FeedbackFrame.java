package net.xploitlauncher.ui.frames;

import net.xploitlauncher.XploitLauncher;
import net.xploitlauncher.stats.Stats;
import net.xploitlauncher.ui.XploitLauncherFrame;
import net.xploitlauncher.ui.images.Images;
import net.xploitlauncher.ui.loc.LocalizableButton;
import net.xploitlauncher.util.OS;
import net.xploitlauncher.util.SwingUtil;

import javax.swing.*;
import java.awt.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;

public class FeedbackFrame extends VActionFrame {

    public FeedbackFrame(final XploitLauncherFrame frame, final String url) {
        super(SwingUtil.magnify(600));

        setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosed(WindowEvent e) {
                frame.dispose();
                XploitLauncher.kill();
            }
        });

        getHead().setIcon(Images.getIcon32("warning"));
        getHead().setText("feedback.title");

        getBodyText().setText("feedback.body");

        getFooter().setLayout(new BorderLayout());

        LocalizableButton okayButton = new LocalizableButton("feedback.button.okay");
        okayButton.addActionListener(e -> {
            Stats.feedbackStarted();
            OS.openLink(url);
            dispose();
        });
        Images.getIcon24("plus-square").setup(okayButton);
        getFooter().add(okayButton, "Center");

        pack();
        showAtCenter();
    }
}
