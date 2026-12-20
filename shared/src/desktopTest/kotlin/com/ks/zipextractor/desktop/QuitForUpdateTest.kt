package com.ks.zipextractor.desktop

import com.ks.utility.appupdate.DesktopInstaller
import java.io.File
import java.util.concurrent.CountDownLatch
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** After the installer has done its part the app must really end (Karya Code's CD-016): nothing here may hold it. */
class QuitForUpdateTest {
    private val folder = createTempDirectory("zipextractor-quit").toFile()

    private class Recorder(os: String, beforeQuit: () -> Unit) {
        val events = mutableListOf<String>()
        var delayed: Pair<Long, () -> Unit>? = null
        val installer = DesktopInstaller(
            appName = "Potli Zip", beforeQuit = { events += "beforeQuit"; beforeQuit() }, osName = os,
            run = { _, _ -> }, exit = { events += "exit" }, later = { ms, action -> delayed = ms to action },
        )
    }

    // issue: ZE-009
    @Test fun theCleanUpRunsOnTheInterfaceThreadAndThenTheAppEnds() {
        val ran = mutableListOf<String>()
        val r = Recorder("Mac OS X") { closeBeforeQuit(toInterfaceThread = { it.run() }) { ran += "closed" } }
        r.installer.open(File(folder, "potli-zip-v1.3.0-macos-arm64.dmg"))
        val (ms, quit) = r.delayed!!
        assertEquals(6_000L, ms, "macOS: after the note was read")
        assertEquals(listOf(), r.events, "not before")
        quit()
        assertEquals(listOf("closed"), ran)
        assertEquals(listOf("beforeQuit", "exit"), r.events)
    }

    // issue: ZE-009
    @Test fun aCleanUpThatFailsOrNeverGetsItsTurnStillEndsTheApp() {
        for (clean in listOf<() -> Unit>(
            { closeBeforeQuit(toInterfaceThread = { it.run() }) { error("the archive is gone") } },
            { closeBeforeQuit(toInterfaceThread = { error("no interface thread") }) { } },
            { closeBeforeQuit(limitMs = 50, toInterfaceThread = { /* a native dialog: never run */ }) { } },
            { closeBeforeQuit(onInterfaceThread = true) { error("on the interface thread") } },
        )) {
            val r = Recorder("Mac OS X", clean)
            r.installer.open(File(folder, "potli-zip-v1.3.0-macos-arm64.dmg"))
            val started = System.nanoTime()
            r.delayed!!.second()
            assertEquals(listOf("beforeQuit", "exit"), r.events)
            assertTrue((System.nanoTime() - started) / 1_000_000 < 1_500, "it waited too long")
        }
    }

    // issue: ZE-009
    @Test fun onWindowsTheAppEndsAtOnce() {
        val r = Recorder("Windows 11") { closeBeforeQuit(toInterfaceThread = { it.run() }) { } }
        r.installer.open(File(folder, "potli-zip-v1.3.0-windows-x64.msi"))
        assertEquals(listOf("beforeQuit", "exit"), r.events, "no waiting: the installer's script waits for the app")
        assertEquals(null, r.delayed)
    }

    @Test fun theRealInterfaceThreadIsUsedAndWaitedFor() {
        val ran = CountDownLatch(1)
        var thread = ""
        closeBeforeQuit(limitMs = 5_000) { thread = Thread.currentThread().name; ran.countDown() }
        assertEquals(0, ran.count, "the clean-up was done when it returned")
        assertTrue(thread.startsWith("AWT-EventQueue"), thread)
    }

    @kotlin.test.AfterTest fun clean() { folder.deleteRecursively() }
}
