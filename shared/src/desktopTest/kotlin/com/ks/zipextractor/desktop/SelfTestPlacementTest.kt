package com.ks.zipextractor.desktop

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The built-in self-test (`specs/self-test.md`) runs in a packaged DEV app, not here. These check what
 * would let it pass without testing, or ship it: the list of required steps, and where its code is.
 */
class SelfTestPlacementTest {
    private val root = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "ks-suite.json").exists() }

    @Test
    fun everyStepOfTheSelfTestIsRequired() {
        val steps = Regex("""step\("([^"]+)"\)""")
            .findAll(File(root, "shared/src/desktopDev/kotlin/com/ks/zipextractor/selftest/SelfTest.kt").readText())
            .map { it.groupValues[1] }.toList()
        val required = Regex(""""([^"]+)"""").findAll(File(root, "selftest-required.json").readText()).map { it.groupValues[1] }.toList()
        assertTrue(steps.isNotEmpty())
        assertEquals(steps, required)
    }

    @Test
    fun onlyTheDevSourceFolderKnowsTheSelfTest() {
        val others = listOf("shared/src", "desktop/mac/src", "desktop/windows/src")
            .flatMap { File(root, it).walkTopDown().filter { f -> f.extension == "kt" }.toList() }
            .filter { f -> f.invariantSeparatorsPath.let { "/desktopDev/" !in it && "/desktopTest/" !in it } }
        assertTrue(others.size > 20)
        val knowing = others.filter { f -> f.readText().lines().any { "utility.selftest" in it || "zipextractor.selftest" in it || "KS_SELFTEST" in it } }
        assertEquals(emptyList(), knowing)
    }
}
