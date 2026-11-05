package net.xploitlauncher.bootstrap.launcher;

import net.xploitlauncher.bootstrap.task.Task;

import java.nio.file.Path;

public abstract class LocalCastingLauncher extends Launcher {
    public abstract Task<LocalLauncher> toLocalLauncher(Path file, Path libFolder);
}
