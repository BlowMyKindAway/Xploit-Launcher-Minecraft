package net.xploitlauncher.bootstrap.ui;

import net.xploitlauncher.bootstrap.task.Task;

public interface IInterface {
    void bindToTask(Task<?> task);

    void dispose();
}
