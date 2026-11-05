package net.xploitlauncher.ui.logger;

import net.xploitlauncher.configuration.Configuration;
import net.xploitlauncher.logger.LoggerBuffer;
import net.xploitlauncher.logger.LoggerInterface;
import net.xploitlauncher.ui.loc.LocalizableComponent;

public class SwingLogger implements LoggerInterface, LocalizableComponent {
    private final LoggerFrame frame;

    public SwingLogger(Configuration config) {
        this.frame = new LoggerFrame(config);
    }

    public void drainFrom(LoggerBuffer buffer) {
        String content = buffer.drain();
        frame.append(content);
    }

    public void show() {
        frame.showFrame();
    }

    public void dispose() {
        frame.disposeFrame();
    }

    public void setFolderAction(Runnable action) {
        frame.setFolderAction(action);
    }

    public void setSaveAction(Runnable action) {
        frame.setSaveAction(action);
    }

    public void setKillAction(Runnable action) {
        frame.setKillAction(action);
    }

    @Override
    public void print(String message) {
        frame.append(message);
    }

    @Override
    public void updateLocale() {
        frame.updateLocale();
    }
}
