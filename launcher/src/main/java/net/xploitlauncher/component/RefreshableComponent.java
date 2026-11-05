package net.xploitlauncher.component;

import net.xploitlauncher.managers.ComponentManager;
import net.xploitlauncher.util.async.AsyncThread;

public abstract class RefreshableComponent extends LauncherComponent {
    public RefreshableComponent(ComponentManager manager) {
        super(manager);
    }

    public boolean refreshComponent() {
        return refresh();
    }

    public void asyncRefresh() {
        AsyncThread.execute(this::refresh);
    }

    protected abstract boolean refresh();
}
