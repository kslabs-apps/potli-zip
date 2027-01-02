package com.ks.zipextractor.ledger

import com.ks.utility.journal.EventCode
import com.ks.utility.journal.LedgerConstants
import com.ks.utility.journal.LedgerStore
import com.ks.utility.journal.NoteKind
import com.ks.utility.journal.NoteStatus
import com.ks.zipextractor.archive.RealArchiveGateway
import com.ks.zipextractor.settings.MemorySettingsStore
import com.ks.zipextractor.ui.OperationUiState
import com.ks.zipextractor.ui.PlatformHost
import com.ks.zipextractor.ui.ZipExtractorState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private object NoOpHost : PlatformHost {
    override fun pickArchiveToOpen(onPicked: (String?) -> Unit) {}
    override fun pickExtractDestination(suggestedDir: String?, onPicked: (String?) -> Unit) {}
    override fun pickCreateInputsFiles(onPicked: (List<String>) -> Unit) {}
    override fun pickCreateInputFolder(onPicked: (String?) -> Unit) {}
    override fun pickCreateOutputFile(suggestedPath: String, formatExtension: String, onPicked: (String?) -> Unit) {}
    override fun openFolderInSystem(path: String) {}
}

class LocalLedgerTest {
    private fun withTempDir(block: (Path) -> Unit) {
        val dir = Files.createTempDirectory("potli-ledger-test-")
        try {
            block(dir)
        } finally {
            dir.toFile().deleteRecursively()
        }
    }

    @Test
    fun spec103A7RealArchiveFailuresRecordPrivacySafeFaultsToDisk() = runTest {
        withTempDir { temp ->
            val ledgerDir = LocalLedger.resolveLedgerDir(temp.resolve("appData"))
            val settings = MemorySettingsStore()
            val nowSecs = 1_750_000_000L
            val ledger = LocalLedger(
                ledgerDir = ledgerDir,
                settings = settings,
                appVersion = "1.4.0",
                clockSecs = { nowSecs },
            )
            val app = ZipExtractorState(
                gateway = RealArchiveGateway(),
                host = NoOpHost,
                settings = settings,
                systemLanguages = listOf("en"),
                scope = CoroutineScope(Dispatchers.Unconfined),
                ledger = ledger,
            )

            // 1. Real open failure on missing file
            val missingZip = temp.resolve("never-existed-secret-name.zip")
            app.openArchive(missingZip.toString())
            assertNotNull(app.noticeError)

            // 2. Real open/list failure on corrupt zip bytes
            val corruptZip = temp.resolve("corrupt-tax-docs.zip")
            Files.write(corruptZip, "not a real zip archive".toByteArray())
            app.openArchive(corruptZip.toString())
            val tab = assertNotNull(app.activeTab)
            awaitCondition { !tab.isLoading }
            assertNotNull(tab.loadError)

            // 3. Real extract failure on corrupt zip
            val outDir = temp.resolve("extracted")
            Files.createDirectories(outDir)
            app.extractToDirectory(tab, outDir.toString())
            awaitCondition { app.operation !is OperationUiState.Running }
            assertIs<OperationUiState.Failed>(app.operation)
            app.dismissOperation()

            // 4. Real create failure (input file disappears before archive creation runs)
            val sampleFile = temp.resolve("vanishing-input.txt")
            Files.writeString(sampleFile, "hi")
            app.openCreateDialog(listOf(sampleFile.toString()))
            val dlg = assertNotNull(app.createDialog)
            dlg.outputPath = temp.resolve("created-fail.zip").toString()
            Files.delete(sampleFile)
            app.submitCreateArchive()
            awaitCondition { app.operation !is OperationUiState.Running }
            assertIs<OperationUiState.Failed>(app.operation)

            // Verify fault-journal.jsonl on disk contains real entries and zero filenames/paths
            val journalFile = ledgerDir.resolve(LedgerConstants.FAULT_JOURNAL_FILE)
            assertTrue(Files.isRegularFile(journalFile))
            val raw = Files.readString(journalFile)
            assertFalse(raw.contains("never-existed-secret-name"))
            assertFalse(raw.contains("corrupt-tax-docs"))
            assertFalse(raw.contains("vanishing-input"))
            assertFalse(raw.contains("created-fail"))
            assertFalse(raw.contains(temp.toString()))

            val loaded = LedgerStore.loadFaultJournal(ledgerDir, nowSecs, journalEnabled = true)
            assertTrue(loaded.entries.any { it.code == EventCode.OpSourceChanged })
            assertTrue(loaded.entries.count { it.code == EventCode.DecodeFallback } >= 2)
            assertTrue(loaded.entries.size >= 4)
        }
    }

    private fun awaitCondition(timeoutMs: Long = 5_000L, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!condition()) {
            if (System.currentTimeMillis() > deadline) {
                throw AssertionError("Timed out after ${timeoutMs}ms waiting for condition")
            }
            Thread.sleep(10L)
        }
    }

    @Test
    fun faultJournalTogglePersistsAndStopsRecordingWhenOff() = withTempDir { temp ->
        val ledgerDir = LocalLedger.resolveLedgerDir(temp)
        val settings = MemorySettingsStore()
        val nowSecs = 1_750_000_000L
        val ledger = LocalLedger(ledgerDir, settings, clockSecs = { nowSecs })

        assertTrue(ledger.faultJournalEnabled)
        ledger.setFaultJournalEnabled(false)
        assertFalse(settings.faultJournalEnabled())
        assertFalse(ledger.faultJournalEnabled)

        ledger.recordFault(LedgerFaultCode.ARCHIVE_DECODE_FAILURE)
        assertFalse(Files.exists(ledgerDir.resolve(LedgerConstants.FAULT_JOURNAL_FILE)))

        // Re-instantiate with same settings store to verify persistence
        val reloadedLedger = LocalLedger(ledgerDir, settings, clockSecs = { nowSecs })
        assertFalse(reloadedLedger.faultJournalEnabled)
        reloadedLedger.setFaultJournalEnabled(true)
        reloadedLedger.recordFault(LedgerFaultCode.DISK_FULL)

        val journal = LedgerStore.loadFaultJournal(ledgerDir, nowSecs, journalEnabled = true)
        assertEquals(listOf(EventCode.OpDiskFull), journal.entries.map { it.code })
    }

    @Test
    fun faultJournalPrunesAfter15DaysWhileOpenUserNotesNeverPrune() = withTempDir { temp ->
        val ledgerDir = LocalLedger.resolveLedgerDir(temp)
        val settings = MemorySettingsStore()
        val startSecs = 1_750_000_000L
        val clock = AtomicLong(startSecs)
        val ledger = LocalLedger(ledgerDir, settings, appVersion = "1.4.0", clockSecs = { clock.get() })

        ledger.recordFault(LedgerFaultCode.PERMISSION_DENIED)
        assertEquals(
            NoteSubmitResult.SAVED,
            ledger.submitUserNote(LedgerNoteKind.BUG, "Old note must stay open", "settings"),
        )

        // Advance past 15-day retention window
        clock.set(startSecs + LedgerConstants.MAX_AGE_SECS + 120L)
        ledger.recordFault(LedgerFaultCode.DISK_FULL)

        val journal = LedgerStore.loadFaultJournal(ledgerDir, clock.get(), journalEnabled = true)
        assertEquals(listOf(EventCode.OpDiskFull), journal.entries.map { it.code })

        val notes = LedgerStore.loadUserNotes(ledgerDir)
        assertEquals(1, notes.openNotes().size)
        assertEquals("Old note must stay open", notes.openNotes().single().text)
        assertEquals(NoteStatus.Open, notes.openNotes().single().status)
    }

    @Test
    fun userNotesSupportAllKindsAndRejectSecrets() = withTempDir { temp ->
        val ledgerDir = LocalLedger.resolveLedgerDir(temp)
        val settings = MemorySettingsStore()
        val nowSecs = 1_750_000_000L
        val ledger = LocalLedger(ledgerDir, settings, appVersion = "1.4.0", platform = "macos", clockSecs = { nowSecs })

        val secretSamples = listOf(
            "-----BEGIN RSA PRIVATE KEY-----\nabc\n-----END RSA PRIVATE KEY-----",
            "token is ghp_1234567890abcdefghijklmnop",
            "openai sk-abcdefghijklmnopqrstuvwxyz1234",
            "aws AKIAIOSFODNN7EXAMPLE",
            "Authorization: Bearer eyJhbGciOiJIUzI1NiJ9.abcdef",
            "password=superSecretValue",
            "api_key: my-real-secret-key",
        )
        for (sample in secretSamples) {
            assertEquals(
                NoteSubmitResult.REJECTED_SECRET,
                ledger.submitUserNote(LedgerNoteKind.BUG, sample, "settings"),
                "Expected secret rejection for: $sample",
            )
        }
        assertEquals(NoteSubmitResult.EMPTY, ledger.submitUserNote(LedgerNoteKind.IDEA, "   ", "settings"))
        assertFalse(Files.exists(ledgerDir.resolve(LedgerConstants.USER_NOTES_FILE)))

        assertEquals(NoteSubmitResult.SAVED, ledger.submitUserNote(LedgerNoteKind.BUG, "Crash on empty rar", "browser"))
        assertEquals(NoteSubmitResult.SAVED, ledger.submitUserNote(LedgerNoteKind.UX_POLISH, "Wider ratio column", "browser"))
        assertEquals(NoteSubmitResult.SAVED, ledger.submitUserNote(LedgerNoteKind.IDEA, "Add checksum tab", "home"))

        val loaded = LedgerStore.loadUserNotes(ledgerDir).openNotes()
        assertEquals(3, loaded.size)
        assertEquals(listOf(NoteKind.Bug, NoteKind.UxPolish, NoteKind.Idea), loaded.map { it.kind })
        assertTrue(loaded.all { it.status == NoteStatus.Open && it.app == "potli-zip" && it.version == "1.4.0" && it.platform == "macos" })
    }

    @Test
    fun concurrentWritesStayValidAndKeepAllEntries() = withTempDir { temp ->
        val ledgerDir = LocalLedger.resolveLedgerDir(temp)
        val settings = MemorySettingsStore()
        val nowSecs = 1_750_000_000L
        val ledger = LocalLedger(ledgerDir, settings, clockSecs = { nowSecs })

        val workers = 6
        val perWorker = 8
        val pool = Executors.newFixedThreadPool(workers)
        val latch = CountDownLatch(workers)
        try {
            repeat(workers) { worker ->
                pool.submit {
                    try {
                        repeat(perWorker) { i ->
                            ledger.recordFault(LedgerFaultCode.ARCHIVE_DECODE_FAILURE)
                            ledger.submitUserNote(LedgerNoteKind.IDEA, "note-$worker-$i", "settings")
                        }
                    } finally {
                        latch.countDown()
                    }
                }
            }
            assertTrue(latch.await(15, TimeUnit.SECONDS))
        } finally {
            pool.shutdownNow()
        }

        val journal = LedgerStore.loadFaultJournal(ledgerDir, nowSecs, journalEnabled = true)
        assertEquals(workers * perWorker, journal.entries.sumOf { it.count })
        val notes = LedgerStore.loadUserNotes(ledgerDir)
        assertEquals(workers * perWorker, notes.openNotes().size)
    }
}
