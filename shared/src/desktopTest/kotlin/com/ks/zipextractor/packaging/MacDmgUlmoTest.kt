package com.ks.zipextractor.packaging

import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

class MacDmgUlmoTest {
    private val root: File = generateSequence(File(".").absoluteFile) { it.parentFile }
        .first { File(it, "desktop/mac/build.gradle.kts").isFile }

    @Test fun macDmgPackagingConvertsToUlmoAndVerifies() {
        val gradle = File(root, "desktop/mac/build.gradle.kts").readText()
        assertTrue(gradle.contains("\"-format\", \"ULMO\""), "desktop/mac/build.gradle.kts must convert dmg with -format ULMO")
        assertTrue(gradle.contains("\"hdiutil\", \"verify\""), "desktop/mac/build.gradle.kts must verify the converted dmg")
        assertTrue(gradle.contains("registerUlmoDmgConversion(\"packageReleaseDmg\""), "packageReleaseDmg must convert to ULMO")
        assertTrue(gradle.contains("registerUlmoDmgConversion(\"packageDmg\""), "packageDmg must convert to ULMO")
    }
}
