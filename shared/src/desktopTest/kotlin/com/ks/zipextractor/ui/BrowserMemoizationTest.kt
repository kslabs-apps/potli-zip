package com.ks.zipextractor.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.ks.zipextractor.FakeUpdates
import com.ks.zipextractor.archive.ArchiveGateway
import com.ks.zipextractor.archive.CancelHandle
import com.ks.zipextractor.archive.CompressionOption
import com.ks.zipextractor.archive.ConflictChoiceResult
import com.ks.zipextractor.archive.ConflictInfo
import com.ks.zipextractor.archive.CreateFormatOption
import com.ks.zipextractor.archive.CreateSourceItem
import com.ks.zipextractor.archive.CreateSummary
import com.ks.zipextractor.archive.DefaultConflictMode
import com.ks.zipextractor.archive.ExtractSummary
import com.ks.zipextractor.archive.FormatCap
import com.ks.zipextractor.archive.GatewayArchiveEntry
import com.ks.zipextractor.archive.GatewayListing
import com.ks.zipextractor.archive.GatewayResult
import com.ks.zipextractor.archive.GatewayTreeNode
import com.ks.zipextractor.archive.OpProgress
import com.ks.zipextractor.archive.RatioWarningInfo
import com.ks.zipextractor.archive.TestSummary
import com.ks.zipextractor.settings.MemorySettingsStore
import com.ks.zipextractor.theme.ThemeModeSetting
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

@OptIn(ExperimentalTestApi::class)
class BrowserMemoizationTest {
    private fun makeState(entryCount: Int): ZipExtractorState {
        val store = MemorySettingsStore()
        val entries = (0 until entryCount).map { i ->
            GatewayArchiveEntry("file_$i.txt", "file_$i.txt", false, 100L + i, 50L, 1_700_000_000_000L + i)
        }
        val listing = GatewayListing(
            formatId = "zip",
            entries = entries,
            totalUncompressedSize = entries.sumOf { it.uncompressedSize },
            totalCompressedSize = entries.sumOf { it.compressedSize },
            isHeaderEncrypted = false,
            hasEncryptedEntries = false,
            rootTree = GatewayTreeNode("", "", emptyList(), entryCount, entries.sumOf { it.uncompressedSize }, true),
        )
        val gateway = object : ArchiveGateway {
            override fun isArchivePath(path: String) = path.endsWith(".zip")
            override fun capabilities() = mapOf("zip" to FormatCap("zip", true, true, true))
            override fun stripArchiveExtension(fileName: String) = fileName.substringBeforeLast('.')
            override fun defaultExtractDirectoryFor(archivePath: String) = "/tmp"
            override fun pathExists(path: String) = true
            override fun isDirectory(path: String) = false
            override fun fileNameOf(path: String) = path.substringAfterLast('/')
            override fun parentOf(path: String) = "/tmp"
            override fun joinPath(parent: String, child: String) = "$parent/$child"
            override fun createCancelHandle() = object : CancelHandle {
                override val isCancelled = false
                override fun cancel() {}
            }
            override suspend fun list(path: String, password: CharArray?, cancelHandle: CancelHandle?) =
                GatewayResult.Success(listing)
            override suspend fun extract(
                path: String, destinationDir: String, selectedPaths: Set<String>?, smartExtract: Boolean,
                preserveMtime: Boolean, defaultConflictMode: DefaultConflictMode, password: CharArray?,
                cancelHandle: CancelHandle?, onProgress: (OpProgress) -> Unit,
                onConflict: suspend (ConflictInfo) -> ConflictChoiceResult,
                onRatioWarning: suspend (RatioWarningInfo) -> Boolean,
            ) = GatewayResult.Success(ExtractSummary("zip", destinationDir, 0, 0, 0, 0L, smartExtract))
            override suspend fun testIntegrity(
                path: String, password: CharArray?, cancelHandle: CancelHandle?, onProgress: (OpProgress) -> Unit,
                onRatioWarning: suspend (RatioWarningInfo) -> Boolean,
            ) = GatewayResult.Success(TestSummary("zip", entryCount, 0L))
            override suspend fun create(
                outputPath: String, inputs: List<CreateSourceItem>, format: CreateFormatOption,
                level: CompressionOption, password: CharArray?, encryptSevenZipHeaders: Boolean,
                cancelHandle: CancelHandle?, onProgress: (OpProgress) -> Unit,
            ) = GatewayResult.Success(CreateSummary(outputPath, format.id, inputs.size, 0L, 0L))
        }
        val host = object : PlatformHost {
            override val isDev = true
            override val theme = ThemeModeSetting(store)
            override fun pickArchiveToOpen(onPicked: (String?) -> Unit) {}
            override fun pickExtractDestination(suggestedDir: String?, onPicked: (String?) -> Unit) {}
            override fun pickCreateInputsFiles(onPicked: (List<String>) -> Unit) {}
            override fun pickCreateInputFolder(onPicked: (String?) -> Unit) {}
            override fun pickCreateOutputFile(suggestedPath: String, formatExtension: String, onPicked: (String?) -> Unit) {}
            override fun openFolderInSystem(path: String) {}
        }
        return ZipExtractorState(gateway, host, store, listOf("en"), FakeUpdates(), CoroutineScope(Dispatchers.Unconfined))
    }

    // issue: ZE-012
    @Test
    fun recomposingBrowserScreenForSelectionOrSidebarDoesNotRecomputeVisibleRows() = runDesktopComposeUiTest(1280, 800) {
        val state = makeState(entryCount = 20).also { it.openArchive("/tmp/small.zip") }
        val tab = assertNotNull(state.activeTab)
        setContent { ZipExtractorApp(state) }
        waitForIdle()

        onNodeWithText("file_0.txt").assertIsDisplayed()
        assertEquals(1, tab.visibleRowsComputeCount)

        // Trigger multiple recompositions unrelated to filtering/sorting/folder/listing.
        tab.toggleSelect("file_0.txt")
        waitForIdle()
        tab.sidebarExpanded = false
        waitForIdle()
        tab.sidebarExpanded = true
        waitForIdle()
        assertEquals(1, tab.visibleRowsComputeCount)

        // Changing sort recomputes exactly once.
        tab.toggleSort(SortColumn.SIZE)
        waitForIdle()
        assertEquals(2, tab.visibleRowsComputeCount)
    }

    // issue: ZE-012
    @Test
    fun largeArchiveRendersOffUiThreadAndCachesAcrossRecompositions() = runDesktopComposeUiTest(1280, 800) {
        val entryCount = ArchiveTabState.LARGE_ARCHIVE_OFFLOAD_THRESHOLD + 250
        val state = makeState(entryCount = entryCount).also { it.openArchive("/tmp/large.zip") }
        val tab = assertNotNull(state.activeTab)
        setContent { ZipExtractorApp(state) }
        waitUntil(timeoutMillis = 10_000) {
            tab.cachedVisibleRowsOrNull(tab.visibleRowsKey()) != null
        }
        waitForIdle()

        onNodeWithText("file_0.txt").assertIsDisplayed()
        assertEquals(1, tab.visibleRowsComputeCount)

        tab.toggleSelect("file_0.txt")
        waitForIdle()
        assertEquals(1, tab.visibleRowsComputeCount)
    }
}
