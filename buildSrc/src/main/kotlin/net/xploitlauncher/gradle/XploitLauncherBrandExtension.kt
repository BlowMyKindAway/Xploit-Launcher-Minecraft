package net.xploitlauncher.gradle

import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property

interface XploitLauncherBrandExtension {
    val brand: Property<String>
    val displayName: Property<String>
    val version: Property<String>

    val supportEmail: Property<String>
}
