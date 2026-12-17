package com.ks.zipextractor.desktop

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class PackagingConfigTest {
    private fun repoRoot(): File {
        var dir = File(System.getProperty("user.dir")).absoluteFile
        repeat(4) {
            if (File(dir, "ks-suite.json").exists()) return dir
            dir = dir.parentFile ?: return dir
        }
        error("Could not locate repository root from ${System.getProperty("user.dir")}")
    }

    @Test
    fun windowsDevUpgradeScriptAndGradleDependenciesArePresent() {
        val root = repoRoot()
        assertTrue(File(root, "scripts/msi-dev-upgrade.ps1").isFile)
        val winGradle = File(root, "desktop/windows/build.gradle.kts").readText()
        assertTrue(winGradle.contains("packageReleaseMsi"))
        assertTrue(winGradle.contains("createReleaseDistributable"))
        assertTrue(winGradle.contains("""if (dev) "Potli Zip DEV" else "Potli Zip""""))
        assertTrue(winGradle.contains("""menuGroup = "KS Labs""""))
        // Immutable UpgradeCodes for DEV vs PROD so side-by-side installs and updates never break.
        val upgradeLine = winGradle.lines().first { it.contains("upgradeUuid") }
        val uuids = Regex("""[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}""")
            .findAll(upgradeLine)
            .map { it.value }
            .toList()
        assertEquals(listOf("a4e8c7f2-6d19-4b5a-9c38-1e7d5a8b204f", "7c31b5e9-2a84-4d6e-b0f1-93e4a8c2d615"), uuids)
        assertNotEquals(uuids[0], uuids[1])
        // File associations only registered in PROD builds
        assertTrue(winGradle.contains("if (!dev)"))
    }

    @Test
    fun macPlistRegistersArchiveTypesAsAlternateOnly() {
        val root = repoRoot()
        val plist = File(root, "desktop/mac/packaging/document-types.plist").readText()
        assertTrue(plist.contains("<string>Alternate</string>"))
        assertFalse(plist.contains("<string>Owner</string>"))
        assertFalse(plist.contains("<string>Default</string>"))

        val macGradle = File(root, "desktop/mac/build.gradle.kts").readText()
        assertTrue(macGradle.contains("""if (dev) "Potli Zip DEV" else "Potli Zip""""))
        assertTrue(macGradle.contains("""if (dev) "com.ks.zipextractor.dev" else "com.ks.zipextractor""""))
    }

    @Test
    fun visibleRenamePreservesIdsDataFoldersAndReleaseFileNames() {
        val root = repoRoot()
        assertFalse(DesktopVariant.isDev)
        assertEquals("Potli Zip", DesktopVariant.appName)
        assertEquals("com/ks/zipextractor", DesktopVariant.prefsNode)
        assertEquals("KS ZipExtractor", DesktopVariant.dataDirName)
        assertEquals("KS ZipExtractor", DesktopVariant.supportDir().name)
        val macOs = System.getProperty("os.name").startsWith("Mac")
        if (macOs) {
            assertEquals("com.ks.zipextractor", DesktopVariant.cacheDir().name)
        } else if (System.getProperty("os.name").startsWith("Windows")) {
            assertEquals("KS ZipExtractor", DesktopVariant.cacheDir().name)
        }

        val releaseYml = File(root, ".github/workflows/release.yml").readText()
        assertTrue(releaseYml.contains("app-name: ks-zipextractor"))
        assertTrue(releaseYml.contains("display-name: Potli Zip"))
        // Self-tests run on real devices before the tag, never on GitHub (specs/self-test.md).
        assertFalse(Regex("""(?m)^\s*self-test:""").containsMatchIn(releaseYml))
    }
}
