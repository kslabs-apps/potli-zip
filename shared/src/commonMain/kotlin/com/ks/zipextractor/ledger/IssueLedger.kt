package com.ks.zipextractor.ledger

import com.ks.zipextractor.archive.GatewayError
import com.ks.zipextractor.settings.SettingsStore

/** Category for an offline user note stored in `<app_data_dir>/ledger/user-notes.jsonl`. */
enum class LedgerNoteKind(val wireName: String) {
    BUG("bug"),
    UX_POLISH("ux_polish"),
    IDEA("idea"),
}

/** Privacy-safe fault categories mapped to `com.ks.utility.journal.EventCode`. */
enum class LedgerFaultCode {
    DISK_FULL,
    PERMISSION_DENIED,
    SOURCE_MISSING_OR_CHANGED,
    INVALID_NAME_OR_PATH,
    LINK_NOT_PERMITTED,
    TARGET_EXISTS,
    ARCHIVE_DECODE_FAILURE,
}

/** Outcome of submitting an offline user note. */
enum class NoteSubmitResult {
    SAVED,
    EMPTY,
    REJECTED_SECRET,
    FAILED,
}

/** Zero-network local issue ledger contract (Spec 96 §2). */
interface IssueLedger {
    val faultJournalEnabled: Boolean
    fun setFaultJournalEnabled(enabled: Boolean)
    fun recordFault(code: LedgerFaultCode, count: Int = 1)
    fun submitUserNote(kind: LedgerNoteKind, text: String, screenId: String): NoteSubmitResult
}

/** No-op ledger used by default in unit tests or isolated harnesses. */
object NoOpIssueLedger : IssueLedger {
    override val faultJournalEnabled: Boolean = true
    override fun setFaultJournalEnabled(enabled: Boolean) = Unit
    override fun recordFault(code: LedgerFaultCode, count: Int) = Unit
    override fun submitUserNote(kind: LedgerNoteKind, text: String, screenId: String): NoteSubmitResult =
        NoteSubmitResult.SAVED
}

private const val KEY_FAULT_JOURNAL_ENABLED = "ledger.faultJournalEnabled"

fun SettingsStore.faultJournalEnabled(): Boolean = getString(KEY_FAULT_JOURNAL_ENABLED) != "false"
fun SettingsStore.setFaultJournalEnabled(enabled: Boolean) = putString(KEY_FAULT_JOURNAL_ENABLED, enabled.toString())

/**
 * Rejects obvious secrets/credentials before saving any offline user note to disk.
 * Never persists archive passwords or pasted tokens.
 */
fun containsLikelySecret(text: String): Boolean {
    if (text.isBlank()) return false
    if (PRIVATE_KEY_PATTERN.containsMatchIn(text)) return true
    if (TOKEN_PREFIX_PATTERN.containsMatchIn(text)) return true
    if (AUTH_HEADER_PATTERN.containsMatchIn(text)) return true
    if (CREDENTIAL_ASSIGN_PATTERN.containsMatchIn(text)) return true
    return false
}

private val PRIVATE_KEY_PATTERN = Regex(
    "-----BEGIN [A-Z0-9 ]*PRIVATE KEY-----",
    RegexOption.IGNORE_CASE,
)
private val TOKEN_PREFIX_PATTERN = Regex(
    """\b(ghp_[A-Za-z0-9]{16,}|github_pat_[A-Za-z0-9_]{16,}|sk-[A-Za-z0-9_-]{16,}|AKIA[0-9A-Z]{16}|AIza[0-9A-Za-z_-]{20,}|xox[bpars]-[A-Za-z0-9-]{10,})\b""",
)
private val AUTH_HEADER_PATTERN = Regex(
    """\b(authorization\s*:\s*\S+|bearer\s+[A-Za-z0-9._\-]{12,})""",
    RegexOption.IGNORE_CASE,
)
private val CREDENTIAL_ASSIGN_PATTERN = Regex(
    """\b(password|passwd|pwd|secret|api[_-]?key|access[_-]?token|auth[_-]?token|token)\s*[:=]\s*["']?[^\s"']{4,}""",
    RegexOption.IGNORE_CASE,
)

/**
 * Maps a [GatewayError] from an archive operation into a privacy-safe [LedgerFaultCode].
 * Returns `null` for expected user flows (cancellation, password prompt/retry).
 */
fun GatewayError.toLedgerFaultCode(): LedgerFaultCode? = when (this) {
    GatewayError.Cancelled,
    is GatewayError.PasswordRequired,
    is GatewayError.WrongPassword,
    -> null
    is GatewayError.InsufficientDiskSpace -> LedgerFaultCode.DISK_FULL
    is GatewayError.SecurityViolation -> LedgerFaultCode.LINK_NOT_PERMITTED
    is GatewayError.TargetExists -> LedgerFaultCode.TARGET_EXISTS
    is GatewayError.IoError -> classifyIoError(detail)
    is GatewayError.CorruptArchive,
    is GatewayError.UnsupportedFormat,
    is GatewayError.UnsupportedFeature,
    is GatewayError.NativeLibraryUnavailable,
    is GatewayError.QuotaExceeded,
    is GatewayError.SuspiciousRatio,
    is GatewayError.EntryLimitExceeded,
    is GatewayError.OutOfMemory,
    -> LedgerFaultCode.ARCHIVE_DECODE_FAILURE
}

private fun classifyIoError(detail: String): LedgerFaultCode {
    val lower = detail.lowercase()
    return when {
        "no space" in lower || "disk full" in lower || "enospc" in lower -> LedgerFaultCode.DISK_FULL
        "permission" in lower || "access is denied" in lower || "eacces" in lower || "eperm" in lower ->
            LedgerFaultCode.PERMISSION_DENIED
        "not found" in lower || "no such file" in lower || "does not exist" in lower ->
            LedgerFaultCode.SOURCE_MISSING_OR_CHANGED
        "invalid" in lower && "name" in lower -> LedgerFaultCode.INVALID_NAME_OR_PATH
        else -> LedgerFaultCode.ARCHIVE_DECODE_FAILURE
    }
}
