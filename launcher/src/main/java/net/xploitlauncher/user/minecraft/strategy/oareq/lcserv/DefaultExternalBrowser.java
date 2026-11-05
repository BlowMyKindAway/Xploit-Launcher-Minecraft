package net.xploitlauncher.user.minecraft.strategy.oareq.lcserv;

import net.xploitlauncher.util.OS;

public class DefaultExternalBrowser implements ExternalBrowser {
    @Override
    public void openUrl(String url) {
        OS.openLink(url);
    }
}
