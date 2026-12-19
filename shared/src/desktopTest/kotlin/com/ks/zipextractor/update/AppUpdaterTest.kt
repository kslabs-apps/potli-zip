package com.ks.zipextractor.update

import com.ks.zipextractor.settings.MemorySettingsStore
import com.ks.utility.appupdate.HttpAnswer
import com.ks.utility.appupdate.UpdateHttp
import com.ks.utility.appupdate.UpdateManifest
import com.ks.utility.appupdate.UpdatePlatform
import com.ks.utility.appupdate.VerifiedUpdate
import com.ks.utility.appupdate.ui.HandedTo
import com.ks.utility.appupdate.ui.UpdateInstall
import com.ks.utility.appupdate.ui.UpdateStep
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import java.io.File
import java.io.IOException
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** This app's use of the shared updater; the updater itself is tested in ks-utility. */
class AppUpdaterTest {
    private val dir = createTempDirectory("zipextractor-update").toFile()
    private val settings = MemorySettingsStore()
    private val asked = mutableListOf<String>()
    private var online = true

    @AfterTest fun clean() { dir.deleteRecursively() }

    private val http = object : UpdateHttp {
        override fun get(url: String, headers: Map<String, String>, maxBytes: Int): HttpAnswer {
            asked += url
            if (!online) throw IOException("offline")
            val file = """{"version":"1.3.0","tag":"v1.3.0","asset":"ks-zipextractor-v1.3.0-macos-arm64.dmg","sha256":"${"0".repeat(64)}"}"""
            return HttpAnswer(200, """{"schema":1,"apps":{"potli-zip":{"app":{"macos":$file},"summary":["Faster"],"notesUrl":"https://github.com/kslabs-apps/potli-zip/releases/tag/v1.3.0"}}}""".toByteArray())
        }
        override fun download(url: String, to: File, progress: (Long, Long) -> Unit) = throw IOException("offline")
    }
    private val system = object : UpdateInstall {
        override fun downloadDir() = dir
        override fun install(update: VerifiedUpdate) = HandedTo.MacInPlace
        override fun openLink(url: String) {}
    }

    private fun updater(version: String = "1.2.1", isDev: Boolean = false, busy: Boolean = false) =
        appUpdater(version, isDev, UpdatePlatform.MACOS_ARM64, settings, system, { busy }, http, CoroutineScope(Dispatchers.Unconfined))

    @Test fun itStartsOffAlsoAfterAnOlderVersionAndAsksNobody() {
        for (key in listOf("update.auto", "update.lastCheck", "update.lastAutoAttempt")) settings.putString(key, "true")
        val updates = updater()
        assertFalse(updates.state.value.automatic)
        updates.onAppOpened()
        assertEquals(emptyList(), asked)
        assertEquals(emptyMap(), settings.snapshot(), "the old updater's values are gone")
    }

    @Test fun openingTheAppAgainAndAgainAsksOnceAlsoOffline() {
        online = false
        updater().setAutomatic(true)
        val updates = updater()
        repeat(5) { updates.onAppOpened(); updates.onForeground() }
        assertEquals(listOf(UpdateManifest.URL), asked)
    }

    @Test fun anUpdateIsFoundUnderThisAppsNameAndWaitsWhileAnArchiveIsWorkedOn() {
        updater().setAutomatic(true)
        updater(busy = true).also { it.onAppOpened() }.state.value.let {
            assertEquals("1.3.0", it.news?.version)
            assertFalse(it.popup, "never over a running extraction")
        }
        assertTrue(updater().also { it.onAppOpened() }.state.value.popup)
    }

    @Test fun aDevBuildIsOfferedNothingWhateverItsVersionSays() {
        val updates = updater("1.2.1", isDev = true)
        updates.setAutomatic(true)
        updates.onAppOpened()
        updates.checkNow()
        assertEquals(UpdateStep.DevBuild, updates.state.value.step)
        assertEquals(emptyList(), asked)
    }

    @Test fun theInstallerOfTheVersionThatRunsIsDeletedAndANewerOneStays() {
        for (v in listOf("1.1.0", "1.2.1", "1.3.0")) File(dir, "ks-zipextractor-v$v-macos-arm64.dmg").writeText("x")
        updater().onAppOpened()
        assertEquals(listOf("ks-zipextractor-v1.3.0-macos-arm64.dmg"), dir.list()?.toList())
    }
}
