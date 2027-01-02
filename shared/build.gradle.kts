import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
}

// A DEV build (-PksVariant=dev) starts through src/desktopDev, which holds the built-in self-test; a
// production build compiles src/desktopProd instead and has none of it (specs/self-test.md).
val dev = providers.gradleProperty("ksVariant").orNull == "dev"

kotlin {
    jvmToolchain(17)

    jvm("desktop") {
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }

    sourceSets {
        commonMain.dependencies {
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.ui)
            implementation(libs.compose.material3)
            implementation(libs.compose.resources)
            implementation(libs.kotlinx.coroutines.core)
            // The shared updater: its section in Settings, its pop-up and the installers.
            api(libs.ks.utility.app.update.ui)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.test)
        }
        val desktopMain by getting {
            kotlin.srcDir(if (dev) "src/desktopDev/kotlin" else "src/desktopProd/kotlin")
            dependencies {
                api(libs.ks.archive.engine)
                implementation(libs.ks.utility)
                implementation(libs.ks.utility.journal)
                implementation(libs.ks.utility.lang)
                implementation(libs.ks.utility.theme)
                implementation(libs.jna)
                implementation(libs.kotlinx.coroutines.swing)
            }
        }
        if (dev) {
            desktopMain.dependencies { implementation(libs.ks.utility.selftest) }
        }
        val desktopTest by getting {
            dependencies {
                implementation(kotlin("test"))
                implementation(libs.kotlinx.coroutines.test)
                implementation(compose.desktop.currentOs)
                @OptIn(org.jetbrains.compose.ExperimentalComposeLibrary::class)
                implementation(compose.uiTest)
            }
        }
    }
}

// The interface tests start AWT, which on macOS makes the test process the active app and takes the
// keyboard from whoever is working. As a background app it never does.
tasks.withType<Test>().configureEach {
    systemProperty("apple.awt.UIElement", "true")
    // Match desktop app heap (-Xmx1536m) so large-dictionary archive tests run under the real ceiling.
    maxHeapSize = "1536m"
}

// ---- Interface text: ks-utility language files -> Compose resources ------------------------------
val langTool = rootProject.file("ks-utility/typescript/tools/lang.mjs")
val langDir = layout.projectDirectory.dir("src/commonMain/lang")
val sharedLangDir = rootProject.layout.projectDirectory.dir("ks-utility/lang/common")
val langResources = layout.buildDirectory.dir("generated/lang/composeResources")

val languageResources by tasks.registering(Exec::class) {
    description = "Converts the language files into Compose string resources."
    inputs.dir(langDir)
    inputs.dir(sharedLangDir)
    outputs.dir(langResources)
    val out = langResources.get().asFile
    commandLine("node", langTool.path, "compose", langDir.asFile.path, "--out", out.path)
}

val checkLanguageFiles by tasks.registering(Exec::class) {
    description = "Checks the language files with the KS-Suite language-file check."
    inputs.dir(langDir)
    inputs.dir(sharedLangDir)
    commandLine("node", langTool.path, "check", langDir.asFile.path)
}

tasks.named("check") { dependsOn(checkLanguageFiles, ":testReleaseVersionRules") }

compose.resources {
    publicResClass = true
    packageOfResClass = "com.ks.zipextractor.resources"
    generateResClass = always
    customDirectory(
        sourceSetName = "commonMain",
        directoryProvider = languageResources.map { langResources.get() },
    )
}
