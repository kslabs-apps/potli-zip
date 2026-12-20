package com.ks.zipextractor.desktop

import com.ks.utility.appupdate.DesktopInstaller
import com.ks.utility.appupdate.UpdatePlatform
import com.ks.utility.appupdate.ui.DesktopUpdateInstall
import com.ks.utility.appupdate.ui.SharedAppUpdates
import com.ks.zipextractor.settings.SettingsStore
import com.ks.zipextractor.update.appUpdater
import java.awt.EventQueue
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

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

/** How long the app waits for its own clean-up before it ends anyway. */
const val CLOSE_BEFORE_QUIT_MS = 2_000L

/**
 * What the app does just before ks-utility's installer ends the process ([close]: the archives and
 * passwords). The installer ends the app only after this returns, and the swap script gives up after two
 * minutes (Karya Code's CD-016), so this never throws and never waits longer than [limitMs]: not when
 * [close] fails, and not when the interface thread is busy (a native dialog) and never gets to it.
 * Windows calls it on the installing thread, macOS on a thread of its own; neither is the interface thread,
 * but if it were, [close] runs at once instead of waiting for itself.
 */
fun closeBeforeQuit(
    limitMs: Long = CLOSE_BEFORE_QUIT_MS,
    onInterfaceThread: Boolean = EventQueue.isDispatchThread(),
    toInterfaceThread: (Runnable) -> Unit = EventQueue::invokeLater,
    close: () -> Unit,
) {
    if (onInterfaceThread) {
        runCatching(close)
        return
    }
    val done = CountDownLatch(1)
    val posted = runCatching { toInterfaceThread { try { close() } catch (_: Throwable) { } finally { done.countDown() } } }
    if (posted.isSuccess) runCatching { done.await(limitMs, TimeUnit.MILLISECONDS) }
}
