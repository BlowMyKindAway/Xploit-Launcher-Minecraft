package net.xploitlauncher.minecraft.launcher;

import net.xploitlauncher.minecraft.crash.CrashManager;

public interface MinecraftListener {
    void onMinecraftPrepare();

    void onMinecraftAbort();

    void onMinecraftLaunch();

    void onMinecraftClose();

    void onMinecraftError(Throwable throwable);

    void onMinecraftKnownError(MinecraftException exception);

    void onCrashManagerInit(CrashManager manager);
}
