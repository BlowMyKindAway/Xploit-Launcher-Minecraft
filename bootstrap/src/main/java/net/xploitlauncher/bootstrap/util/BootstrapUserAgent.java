package net.xploitlauncher.bootstrap.util;

import net.xploitlauncher.bootstrap.BuildConfig;
import net.xploitlauncher.util.ua.UserAgent;

import java.net.URLConnection;
import java.util.Arrays;

public class BootstrapUserAgent {
    public static String USER_AGENT = UserAgent.of(
            "LL-Bootstrap",
            BuildConfig.VERSION,
            Arrays.asList(
                    System.getProperty("os.name"),
                    System.getProperty("os.name") + " " + System.getProperty("os.version"),
                    System.getProperty("os.arch"),
                    "Java/" + System.getProperty("java.version")
            )
    );

    public static void set(URLConnection c) {
        c.setRequestProperty("User-Agent", USER_AGENT);
    }
}
