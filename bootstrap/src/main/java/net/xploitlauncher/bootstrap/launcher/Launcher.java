package net.xploitlauncher.bootstrap.launcher;

import com.google.gson.JsonSyntaxException;
import net.xploitlauncher.bootstrap.json.ToStringBuildable;
import net.xploitlauncher.bootstrap.meta.LauncherMeta;

import java.io.IOException;

public abstract class Launcher extends ToStringBuildable {

    protected Launcher() {
    }

    public abstract LauncherMeta getMeta() throws IOException, JsonSyntaxException;
}
