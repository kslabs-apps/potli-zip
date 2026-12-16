package com.ks.zipextractor.desktop

/** How a production build starts. A DEV build compiles `src/desktopDev` instead (`specs/self-test.md`). */
object DesktopStart {
    val testing: Boolean get() = false

    fun run(config: DesktopConfig) = runDesktopApp(config)
}
