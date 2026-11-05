package net.xploitlauncher.bootstrap.ipc;

import net.xploitlauncher.bootstrap.Bootstrap;
import net.xploitlauncher.bootstrap.launcher.LocalLauncher;

public class BootstrapIPCProvider {
    public static BootstrapIPC createIPC(String bootstrapVersion, String[] launcherArgs, Bootstrap bootstrap, LocalLauncher localLauncher) {
        return new BridgedBootstrapIPC(bootstrapVersion, launcherArgs);
    }
}
