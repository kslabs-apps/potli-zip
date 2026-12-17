package com.ks.zipextractor.selftest

import com.ks.utility.selftest.SelfTestSandbox
import com.ks.zipextractor.desktop.shortLocation
import java.io.File
import java.security.MessageDigest
import java.util.Base64
import java.util.UUID
import java.util.prefs.AbstractPreferences
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

internal const val HINDI_FILE = "दस्तावेज़.txt"

/** Everything the self-test works on: generated files inside [box] and the settings of an older release. */
internal class Fixtures(private val box: SelfTestSandbox, private val preferences: SandboxPreferences) {
    /** A test value, new each run and used only for archives made here. */
    val password: String = "Self-${UUID.randomUUID()}"

    fun folder(name: String): File = box.resolve(name).toFile().apply { mkdirs() }

    /** The folder the archives are made from: text, binary, an empty file, a Hindi name, a subfolder. */
    val source: File = folder("sample files").also { root ->
        File(root, HINDI_FILE).writeText("नमस्ते\n".repeat(400))
        File(root, "empty.dat").createNewFile()
        File(root, "inner folder").mkdirs()
        File(root, "inner folder/numbers.bin").writeBytes(ByteArray(70_000) { (it * 31 + it / 251).toByte() })
    }
    val sourceHashes: Map<String, String> = hashes(source)

    // ---- The previous release ------------------------------------------------------------------------

    private val recent = plainZip(folder("previous"))
    val previousRecents: List<String> = listOf(recent.path, File(recent.parentFile, "deleted since.7z").path)

    /** File names and paths the screens may show, also as [shortLocation] shows a folder inside the home folder (Windows' temporary one is). */
    val names: List<String> = previousRecents + listOf(shortLocation(recent), recent.parent, shortLocation(File(folder("plain"), "any")), folder("plain").path, recent.name, "deleted since.7z", source.name, "empty.dat", "inner folder", "numbers.bin", HINDI_FILE)

    /** What 1.1.0 (and 1.0.0) wrote to its preferences: the same keys and value formats. */
    val previousSettings: Map<String, String> = mapOf(
        "language" to "hi",
        "theme" to "dark",
        "extract.smart" to "false",
        "extract.preserveMtime" to "false",
        "extract.defaultConflict" to "auto_rename",
        "recent.count" to "2",
        "recent.0" to previousRecents[0],
        "recent.1" to previousRecents[1],
        "window.bounds" to "40,40,$PREVIOUS_WIDTH,600,0",
        "update.auto" to "false",
        "update.lastCheck" to "1765700000000",
    )

    fun seedPreviousRelease() = previousSettings.forEach(preferences::put)

    // ---- Archives ------------------------------------------------------------------------------------

    private fun zip(file: File, vararg entries: Pair<String, ByteArray>): File {
        ZipOutputStream(file.outputStream()).use { out ->
            for ((name, bytes) in entries) {
                out.putNextEntry(ZipEntry(name))
                out.write(bytes)
                out.closeEntry()
            }
        }
        return file
    }

    fun plainZip(into: File = folder("plain")): File =
        zip(File(into, "plain.zip"), "inner folder/numbers.bin" to ByteArray(2_000) { it.toByte() }, HINDI_FILE to "नमस्ते".toByteArray())

    /** Two folders deep, so an escape by `../..` would still land inside the sandbox, where [everything] sees it. */
    fun hostileZip(): File =
        zip(File(folder("hostile/zip"), "hostile.zip"), "good.txt" to "good".toByteArray(), "../../escaped.txt" to "escaped".toByteArray())

    fun hostileRar(): File = File(folder("hostile/rar"), "hostile.rar").apply { writeBytes(Base64.getDecoder().decode(HOSTILE_RAR)) }

    fun rar(): File = File(folder("rar"), "solid.rar").apply { writeBytes(Base64.getDecoder().decode(SOLID_RAR)) }

    /** A whole list, but one byte of the content is not what its checksum says. */
    fun corruptZip(): File {
        val marker = "0123456789abcdef".repeat(64).toByteArray()
        val random = ByteArray(4_096).also { java.util.Random(7).nextBytes(it) }
        val file = zip(File(folder("corrupt"), "corrupt.zip"), "random.bin" to random, "text.txt" to marker)
        val bytes = file.readBytes()
        bytes[2_000] = (bytes[2_000] + 1).toByte() // inside random.bin, which does not compress
        file.writeBytes(bytes)
        return file
    }

    // ---- Looking at files ----------------------------------------------------------------------------

    private fun files(root: File) = root.walkTopDown().filter { it.isFile }.map { it.relativeTo(root).invariantSeparatorsPath to it }

    fun hashes(root: File): Map<String, String> = files(root).associate { (name, file) ->
        name to MessageDigest.getInstance("SHA-256").digest(file.readBytes()).joinToString("") { "%02x".format(it) }
    }

    fun sizes(root: File): List<Pair<String, Long>> = files(root).map { (name, file) -> name to file.length() }.sortedBy { it.first }.toList()

    /** Every file of the sandbox, with its size. */
    fun everything(): List<Pair<String, Long>> = sizes(box.root.toFile())

    companion object {
        const val PREVIOUS_WIDTH = 900

        // ks-utility's own generated test archives (archive-engine/src/test/resources/rar): no program here writes RAR.
        private const val SOLID_RAR =
            "UmFyIRoHAQAJ78hvCwEFBwQGAQGAgIAAVVQNjiMCAwu7AASAHqSDAjhBQdOAGwEFYS50eHQKAxN5mx5r+nN+AsakODMFMj91BD73F5wvzgFpiUPhIERE" +
                "EAjf8e9MEbypvL/kvMyyqUiT0WFSgttStoueu/PeBvOP5x/OKIEQgyMCAwuMAASAHqSDAubwK3LAGwEFYi50eHQKAxN5mx5r0jCBAkQXCf8HtR8uP5x/" +
                "ONsUT3sjAgMLjQAE8B+kgwJEH+XqwBsBBWMudHh0CgMTeZsea/JYhQJCEgp0zwlJMj7J2ydgHXdWUQMFBAA="
        private const val HOSTILE_RAR =
            "UmFyIRoHAQAzkrXlCgEFBgAFAQGAgADmC1D9KQIDC5QABJQApIMCG8548IAAAQsuLi9ldmlsLnR4dAoDE3mbHmvBTHoKc2hvdWxkIG5ldmVyIGVzY2Fw" +
                "ZQodd1ZRAwUEAA=="
    }
}

/** A preferences node in memory, so the app's real settings code runs and the user's preferences are never opened. */
internal class SandboxPreferences : AbstractPreferences(null, "") {
    private val entries = LinkedHashMap<String, String>()

    fun values(): List<String> = synchronized(lock) { entries.values.toList() }

    override fun putSpi(key: String, value: String) { entries[key] = value }
    override fun getSpi(key: String): String? = entries[key]
    override fun removeSpi(key: String) { entries.remove(key) }
    override fun keysSpi(): Array<String> = entries.keys.toTypedArray()
    override fun childrenNamesSpi(): Array<String> = emptyArray()
    override fun childSpi(name: String): AbstractPreferences = throw UnsupportedOperationException("no child nodes in a self-test")
    override fun removeNodeSpi() = Unit
    override fun syncSpi() = Unit
    override fun flushSpi() = Unit
}
