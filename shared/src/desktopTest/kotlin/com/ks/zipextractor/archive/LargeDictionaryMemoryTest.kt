package com.ks.zipextractor.archive

import com.ks.utility.archive.ArchiveError
import kotlinx.coroutines.test.runTest
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Verifies handling of LZMA2 archives (.xz and .7z) with large dictionaries (256 MiB / 512 MiB)
 * and confirms out-of-memory conditions surface as [GatewayError.OutOfMemory] rather than crashing.
 */
class LargeDictionaryMemoryTest {
    private val gateway = RealArchiveGateway()
    private val temp = createTempDirectory("ks-ze-large-dict").toFile()
    private val expectedPayload = "Hello Potli Zip large dictionary test!\n".repeat(30)

    @AfterTest
    fun cleanUp() {
        temp.deleteRecursively()
    }

    private fun fixture(name: String): File {
        val stream = checkNotNull(javaClass.getResourceAsStream("/large-dict/$name")) {
            "Missing test fixture: /large-dict/$name"
        }
        val target = File(temp, name)
        stream.use { input -> target.outputStream().use { output -> input.copyTo(output) } }
        return target
    }

    private fun repoRoot(): File {
        var dir = File(System.getProperty("user.dir")).absoluteFile
        repeat(4) {
            if (File(dir, "ks-suite.json").exists()) return dir
            dir = dir.parentFile ?: return dir
        }
        error("Could not locate repository root from ${System.getProperty("user.dir")}")
    }

    @Test
    fun largeDictionaryXzAnd7zListTestAndExtractCleanly() = runTest {
        for (name in listOf("dict-256m.xz", "dict-256m.7z", "dict-512m.xz", "dict-512m.7z")) {
            val archive = fixture(name)

            val listing = gateway.list(archive.absolutePath)
            assertIs<GatewayResult.Success<GatewayListing>>(listing, "list $name")
            assertEquals(1, listing.value.entries.size, "entry count for $name")

            val tested = gateway.testIntegrity(archive.absolutePath)
            assertIs<GatewayResult.Success<TestSummary>>(tested, "testIntegrity $name")
            assertEquals(1, tested.value.entriesVerified, "verified entries for $name")

            val dest = File(temp, "out-$name").apply { mkdirs() }
            val extracted = gateway.extract(
                path = archive.absolutePath,
                destinationDir = dest.absolutePath,
                smartExtract = false,
            )
            assertIs<GatewayResult.Success<ExtractSummary>>(extracted, "extract $name")
            val outFile = dest.walkTopDown().firstOrNull { it.isFile }
            assertTrue(outFile != null, "expected extracted file for $name")
            assertEquals(expectedPayload, outFile.readText(), "payload mismatch for $name")
        }
    }

    @Test
    fun outOfMemoryErrorIsCaughtAndMappedToGatewayError() {
        val result: GatewayResult<String> = runGuardingMemory {
            throw OutOfMemoryError("Java heap space")
        }
        val failure = assertIs<GatewayResult.Failure>(result)
        val err = assertIs<GatewayError.OutOfMemory>(failure.error)
        assertEquals("Java heap space", err.detail)
    }

    @Test
    fun memoryLimitExceededMapsToOutOfMemory() {
        val withSizes = ArchiveError.MemoryLimitExceeded(
            requiredKb = 786432,
            limitKb = 524288,
            entryPath = "huge.xz",
        )
        val mapped = mapEngineError(withSizes, "huge.xz")
        val err = assertIs<GatewayError.OutOfMemory>(mapped)
        assertEquals("786432 KiB needed; limit 524288 KiB (huge.xz)", err.detail)

        val bare = mapEngineError(ArchiveError.MemoryLimitExceeded(), "huge.xz")
        val bareErr = assertIs<GatewayError.OutOfMemory>(bare)
        assertEquals(null, bareErr.detail)

        val corrupt = ArchiveError.CorruptArchive(
            "786432 KiB of memory would be needed; limit was 524288 KiB.",
        )
        val corruptMapped = mapEngineError(corrupt, "huge.xz")
        val corruptErr = assertIs<GatewayError.CorruptArchive>(corruptMapped)
        assertEquals(corrupt.detail, corruptErr.detail)
    }

    @Test
    fun insufficientDiskSpaceMapsToGatewayError() {
        val preFlight = ArchiveError.InsufficientDiskSpace(
            requiredBytes = 5L * 1024 * 1024 * 1024,
            availableBytes = 1L * 1024 * 1024 * 1024,
            entryPath = null,
        )
        val preFlightMapped = assertIs<GatewayError.InsufficientDiskSpace>(mapEngineError(preFlight, "big.zip"))
        assertEquals(preFlight.requiredBytes, preFlightMapped.requiredBytes)
        assertEquals(preFlight.availableBytes, preFlightMapped.availableBytes)
        assertEquals("", preFlightMapped.entryPath)

        val streaming = ArchiveError.InsufficientDiskSpace(
            requiredBytes = 2048L,
            availableBytes = 512L,
            entryPath = "dir/file.bin",
        )
        val streamingMapped = assertIs<GatewayError.InsufficientDiskSpace>(mapEngineError(streaming, "big.zip"))
        assertEquals(2048L, streamingMapped.requiredBytes)
        assertEquals(512L, streamingMapped.availableBytes)
        assertEquals("dir/file.bin", streamingMapped.entryPath)
    }

    @Test
    fun desktopBuildConfigsSetExpandedMaxHeapWithLowIdleFlags() {
        val root = repoRoot()
        for (rel in listOf("desktop/mac/build.gradle.kts", "desktop/windows/build.gradle.kts")) {
            val text = File(root, rel).readText()
            assertTrue(text.contains("\"-Xmx1536m\""), "$rel must configure -Xmx1536m")
            assertTrue(text.contains("\"-Xms64m\""), "$rel must keep -Xms64m")
            assertTrue(text.contains("\"-XX:+UseG1GC\""), "$rel must keep -XX:+UseG1GC")
            assertTrue(text.contains("\"-XX:MinHeapFreeRatio=20\""), "$rel must keep -XX:MinHeapFreeRatio=20")
            assertTrue(text.contains("\"-XX:MaxHeapFreeRatio=40\""), "$rel must keep -XX:MaxHeapFreeRatio=40")
        }
    }
}
