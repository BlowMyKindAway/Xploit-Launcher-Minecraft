package net.xploitlauncher.gradle

import org.gradle.api.*
import org.gradle.api.attributes.*

interface XploitLauncherPackaging : Named {
    companion object {
        @JvmStatic
        val ATTRIBUTE: Attribute<XploitLauncherPackaging> = Attribute.of(
            "net.xploitlauncher.packaging",
            XploitLauncherPackaging::class.java
        )

        const val LAUNCHER_LIBRARY: String = "launcher-library"
        const val LAUNCHER_JAR: String = "launcher-jar"
        const val BOOTSTRAP_JAR: String = "bootstrap-jar"
    }
}
