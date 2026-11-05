package net.xploitlauncher.ui.swing.extended;

import net.xploitlauncher.XploitLauncher;

import javax.swing.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.concurrent.CountDownLatch;

public class ExtendedFrame extends JFrame {

    public void showAndWait() {
        CountDownLatch latch = new CountDownLatch(1);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosed(WindowEvent e) {
                removeWindowListener(this);
                latch.countDown();
            }
        });
        showAtCenter();
        try {
            latch.await();
        } catch (InterruptedException e) {
            throw new RuntimeException(e);
        }
    }

    public void showAtCenter() {
        JFrame frame = null;
        if (XploitLauncher.getInstance() != null) {
            frame = XploitLauncher.getInstance().getFrame();
        }
        setLocationRelativeTo(frame);
        setVisible(true);
        requestFocus();
    }
}
