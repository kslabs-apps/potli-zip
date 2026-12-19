package com.ks.zipextractor.desktop

import com.ks.utility.appupdate.DesktopInstaller
import com.ks.utility.appupdate.UpdatePlatform
import com.ks.utility.appupdate.ui.DesktopUpdateInstall
import com.ks.utility.appupdate.ui.SharedAppUpdates
import com.ks.zipextractor.settings.SettingsStore
import com.ks.zipextractor.update.appUpdater
import java.io.File

fun desktopAppVersion(): String = System.getProperty("zipextractor.version")?.takeIf { it.isNotBlank() } ?: "0.0.0"

/** The shared updater; null on a system it has no files for. [beforeQuit] closes the archives before the installer starts. */
fun desktopUpdater(settings: SettingsStore, isBusy: () -> Boolean, beforeQuit: () -> Unit): SharedAppUpdates? {
    val platform = UpdatePlatform.current() ?: return null
    val version = desktopAppVersion()
    val install = DesktopUpdateInstall(
        bundleId = "com.ks.zipextractor", currentVersion = version, dir = File(DesktopVariant.cacheDir(), "update"),
        installer = DesktopInstaller(DesktopVariant.appName, beforeQuit),
    )
    return appUpdater(version, DesktopVariant.isDev, platform, settings, install, isBusy)
}
