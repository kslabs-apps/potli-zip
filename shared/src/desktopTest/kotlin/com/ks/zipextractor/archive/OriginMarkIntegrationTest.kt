package com.ks.zipextractor.archive

import kotlinx.coroutines.test.runTest
import java.io.File
import java.nio.file.Path
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

// issue: ZE-011
class OriginMarkIntegrationTest {
    private val gateway = RealArchiveGateway()
    private val sampleQuarantine = "0081;65a1b2c3;Safari;12345678-1234-1234-1234-1234567890AB"

    private fun isMacOs(): Boolean {
        val os = System.getProperty("os.name").orEmpty().lowercase(Locale.ROOT)
        return os.contains("mac") || os.contains("darwin")
    }

    @Test
    fun realArchiveGatewayPreservesMacQuarantineOnZipAndTarGz() = runTest {
        if (!isMacOs()) return@runTest
        val tempDir = createTempDirectory("potli-origin-mac").toFile()
        try {
            val src = File(tempDir, "src").apply { mkdirs() }
            val note = File(src, "note.txt").apply { writeText("downloaded payload") }
            val sub = File(src, "docs").apply { mkdirs() }
            val readme = File(sub, "readme.txt").apply { writeText("nested payload") }
            val inputs = listOf(
                CreateSourceItem(note.absolutePath, "note.txt", isDirectory = false),
                CreateSourceItem(sub.absolutePath, "docs", isDirectory = true),
            )

            // Quarantined .zip
            val zip = File(tempDir, "from-web.zip")
            assertIs<GatewayResult.Success<CreateSummary>>(
                gateway.create(zip.absolutePath, inputs, CreateFormatOption.ZIP, CompressionOption.NORMAL),
            )
            setMacQuarantine(zip.toPath(), sampleQuarantine)
            val expectedHex = readMacQuarantineHex(zip.toPath())
            assertNotNull(expectedHex)

            val zipDest = File(tempDir, "zip-out").apply { mkdirs() }
            val zipExtracted = assertIs<GatewayResult.Success<ExtractSummary>>(gateway.extract(zip.absolutePath, zipDest.absolutePath))
            val zipRoot = File(zipExtracted.value.targetDirectory)
            assertTrue(zipExtracted.value.usedSmartSubfolder)
            assertEquals(expectedHex, readMacQuarantineHex(zipRoot.toPath()))
            assertEquals(expectedHex, readMacQuarantineHex(File(zipRoot, "note.txt").toPath()))
            assertEquals(expectedHex, readMacQuarantineHex(File(zipRoot, "docs").toPath()))
            assertEquals(expectedHex, readMacQuarantineHex(File(zipRoot, "docs/readme.txt").toPath()))

            // Quarantined .tar.gz
            val tarGz = File(tempDir, "from-web.tar.gz")
            assertIs<GatewayResult.Success<CreateSummary>>(
                gateway.create(tarGz.absolutePath, inputs, CreateFormatOption.TAR_GZ, CompressionOption.NORMAL),
            )
            setMacQuarantine(tarGz.toPath(), sampleQuarantine)

            val tarDest = File(tempDir, "tar-out").apply { mkdirs() }
            val tarExtracted = assertIs<GatewayResult.Success<ExtractSummary>>(
                gateway.extract(tarGz.absolutePath, tarDest.absolutePath, smartExtract = false),
            )
            val tarRoot = File(tarExtracted.value.targetDirectory)
            assertEquals(expectedHex, readMacQuarantineHex(File(tarRoot, "note.txt").toPath()))
            assertEquals(expectedHex, readMacQuarantineHex(File(tarRoot, "docs/readme.txt").toPath()))

            // Unquarantined .zip stays clean
            val cleanZip = File(tempDir, "local.zip")
            assertIs<GatewayResult.Success<CreateSummary>>(
                gateway.create(cleanZip.absolutePath, inputs, CreateFormatOption.ZIP, CompressionOption.NORMAL),
            )
            val cleanDest = File(tempDir, "clean-out").apply { mkdirs() }
            val cleanExtracted = assertIs<GatewayResult.Success<ExtractSummary>>(
                gateway.extract(cleanZip.absolutePath, cleanDest.absolutePath, smartExtract = false),
            )
            val cleanRoot = File(cleanExtracted.value.targetDirectory)
            assertTrue(File(cleanRoot, "note.txt").exists())
            assertTrue(File(cleanRoot, "docs/readme.txt").exists())
            assertNull(readMacQuarantineHex(File(cleanRoot, "note.txt").toPath()))
            assertNull(readMacQuarantineHex(File(cleanRoot, "docs/readme.txt").toPath()))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    private fun setMacQuarantine(path: Path, value: String) {
        val process = ProcessBuilder("/usr/bin/xattr", "-s", "-w", "com.apple.quarantine", value, "--", path.toString())
            .redirectErrorStream(true)
            .start()
        val out = process.inputStream.bufferedReader().readText()
        assertTrue(process.waitFor(10, TimeUnit.SECONDS), "xattr -w timed out")
        assertEquals(0, process.exitValue(), "xattr -w failed: $out")
    }

    private fun readMacQuarantineHex(path: Path): String? {
        val process = ProcessBuilder("/usr/bin/xattr", "-s", "-px", "com.apple.quarantine", "--", path.toString())
            .redirectError(ProcessBuilder.Redirect.DISCARD)
            .start()
        val out = process.inputStream.bufferedReader().readText()
        assertTrue(process.waitFor(10, TimeUnit.SECONDS), "xattr -px timed out")
        if (process.exitValue() != 0) return null
        return out.replace(Regex("\\s+"), "").lowercase(Locale.ROOT).takeIf { it.isNotEmpty() }
    }
}
