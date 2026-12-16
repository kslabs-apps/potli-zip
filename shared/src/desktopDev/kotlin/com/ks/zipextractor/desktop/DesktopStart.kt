package com.ks.zipextractor.desktop

import com.ks.utility.selftest.SelfTestEnvironment
import com.ks.zipextractor.selftest.SelfTest
import kotlin.system.exitProcess

/** How a DEV build starts: the app, or with `KS_SELFTEST=1` its built-in self-test (`specs/self-test.md`). */
object DesktopStart {
    private val environment = SelfTestEnvironment.read()

    val testing: Boolean get() = environment != null

    init {
        // Read once, when AWT starts: no Dock icon, no menu bar, never the active app.
        if (testing) System.setProperty("apple.awt.UIElement", "true")
    }

    fun run(config: DesktopConfig) {
        if (environment == null) runDesktopApp(config) else exitProcess(SelfTest(environment, config).run())
    }
}
