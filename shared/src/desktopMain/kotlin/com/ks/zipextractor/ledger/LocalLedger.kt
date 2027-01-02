package com.ks.zipextractor.ledger

import com.ks.utility.journal.EventCode
import com.ks.utility.journal.LedgerConstants
import com.ks.utility.journal.LedgerStore
import com.ks.utility.journal.NoteKind
import com.ks.zipextractor.settings.SettingsStore
import java.nio.file.Path

/**
 * Thread-safe desktop wrapper around `com.ks.utility.journal.LedgerStore` (Spec 96 §2 / D113 / D114).
 *
 * Writes strictly under `<app_data_dir>/ledger/`:
 * - `fault-journal.jsonl`: anonymous allow-listed error codes, 15-day rolling prune, 5 MiB cap, toggleable.
 * - `user-notes.jsonl`: offline user notes (`status: "open"`), never auto-pruned at 15 days.
 */
class LocalLedger(
    private val ledgerDir: Path,
    private val settings: SettingsStore,
    private val appId: String = "potli-zip",
    private val appVersion: String = "0.0.0",
    private val platform: String = defaultLedgerPlatform(),
    private val clockSecs: () -> Long = { System.currentTimeMillis() / 1000L },
) : IssueLedger {
    private val lock = Any()

    override val faultJournalEnabled: Boolean
        get() = settings.faultJournalEnabled()

    override fun setFaultJournalEnabled(enabled: Boolean) {
        synchronized(lock) {
            settings.setFaultJournalEnabled(enabled)
        }
    }

    override fun recordFault(code: LedgerFaultCode, count: Int) {
        if (count < 1) return
        synchronized(lock) {
            if (!settings.faultJournalEnabled()) return
            runCatching {
                val nowSecs = clockSecs()
                val journal = LedgerStore.loadFaultJournal(ledgerDir, nowSecs, journalEnabled = true)
                journal.record(nowSecs = nowSecs, code = code.toEventCode(), count = count)
                LedgerStore.saveFaultJournal(ledgerDir, journal)
            }
        }
    }

    override fun submitUserNote(kind: LedgerNoteKind, text: String, screenId: String): NoteSubmitResult {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return NoteSubmitResult.EMPTY
        if (containsLikelySecret(cleaned)) return NoteSubmitResult.REJECTED_SECRET

        return synchronized(lock) {
            runCatching {
                val notes = LedgerStore.loadUserNotes(ledgerDir)
                val added = notes.add(
                    nowSecs = clockSecs(),
                    kind = kind.toNoteKind(),
                    text = cleaned,
                    app = appId,
                    version = appVersion,
                    platform = platform,
                    screenId = screenId.ifBlank { "settings" },
                )
                if (added == null) {
                    NoteSubmitResult.EMPTY
                } else {
                    LedgerStore.saveUserNotes(ledgerDir, notes)
                    NoteSubmitResult.SAVED
                }
            }.getOrElse { NoteSubmitResult.FAILED }
        }
    }

    companion object {
        fun resolveLedgerDir(appDataDir: Path): Path = appDataDir.resolve(LedgerConstants.LEDGER_DIR_NAME)
    }
}

private fun LedgerFaultCode.toEventCode(): EventCode = when (this) {
    LedgerFaultCode.DISK_FULL -> EventCode.OpDiskFull
    LedgerFaultCode.PERMISSION_DENIED -> EventCode.OpPermissionDenied
    LedgerFaultCode.SOURCE_MISSING_OR_CHANGED -> EventCode.OpSourceChanged
    LedgerFaultCode.INVALID_NAME_OR_PATH -> EventCode.OpInvalidName
    LedgerFaultCode.LINK_NOT_PERMITTED -> EventCode.OpLinkNotPermitted
    LedgerFaultCode.TARGET_EXISTS -> EventCode.OpInUse
    LedgerFaultCode.ARCHIVE_DECODE_FAILURE -> EventCode.DecodeFallback
}

private fun LedgerNoteKind.toNoteKind(): NoteKind = when (this) {
    LedgerNoteKind.BUG -> NoteKind.Bug
    LedgerNoteKind.UX_POLISH -> NoteKind.UxPolish
    LedgerNoteKind.IDEA -> NoteKind.Idea
}

fun defaultLedgerPlatform(): String {
    val os = System.getProperty("os.name").orEmpty().lowercase()
    return when {
        "mac" in os || "darwin" in os -> "macos"
        "win" in os -> "windows"
        else -> "linux"
    }
}
