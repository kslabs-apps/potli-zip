package com.ks.zipextractor.selftest

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowExceptionHandler
import androidx.compose.ui.window.WindowPlacement
import com.ks.utility.selftest.SelfTestEnvironment
import com.ks.utility.selftest.SelfTestResult
import com.ks.utility.selftest.SelfTestSandbox
import com.ks.zipextractor.archive.CreateFormatOption
import com.ks.zipextractor.archive.DefaultConflictMode
import com.ks.zipextractor.archive.GatewayError
import com.ks.zipextractor.desktop.DesktopConfig
import com.ks.zipextractor.desktop.DesktopHarness
import com.ks.zipextractor.desktop.DesktopUi
import com.ks.zipextractor.desktop.PrefsSettingsStore
import com.ks.zipextractor.desktop.currentScreens
import com.ks.zipextractor.desktop.desktopAppVersion
import com.ks.zipextractor.desktop.runDesktopApp
import com.ks.zipextractor.resources.Res
import com.ks.zipextractor.resources.browser_extract_selected
import com.ks.zipextractor.resources.browser_extract_smart
import com.ks.zipextractor.resources.browser_test_integrity
import com.ks.zipextractor.resources.browser_toggle_tree
import com.ks.zipextractor.resources.common_cancel
import com.ks.zipextractor.resources.common_close
import com.ks.zipextractor.resources.common_settings
import com.ks.zipextractor.resources.create_action
import com.ks.zipextractor.resources.create_title
import com.ks.zipextractor.resources.home_create_archive
import com.ks.zipextractor.resources.home_open_archive
import com.ks.zipextractor.resources.menu_file
import com.ks.zipextractor.resources.op_create_done_title
import com.ks.zipextractor.resources.op_extract_done_title
import com.ks.zipextractor.resources.op_open_archive_tab
import com.ks.zipextractor.resources.op_test_done_title
import com.ks.zipextractor.resources.prompt_password_label
import com.ks.zipextractor.resources.prompt_password_title
import com.ks.zipextractor.resources.prompt_password_wrong
import com.ks.zipextractor.resources.prompt_unlock
import com.ks.zipextractor.settings.SettingsStore
import com.ks.zipextractor.ui.MIN_WINDOW_HEIGHT_DP
import com.ks.zipextractor.ui.MIN_WINDOW_WIDTH_DP
import com.ks.zipextractor.ui.OperationUiState
import com.ks.zipextractor.ui.ProvideLanguage
import com.ks.zipextractor.ui.ZipExtractorApp
import com.ks.zipextractor.ui.settingChoiceTag
import com.ks.zipextractor.ui.settingOptionTag
import com.ks.zipextractor.update.OLD_UPDATE_KEYS
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import java.awt.Window
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
import kotlin.math.abs

/**
 * The built-in self-test of a DEV build (`specs/self-test.md`): the installed app's own window, driven
 * through its Compose semantics, with files and settings in a temporary sandbox. It ends with one
 * `KS_SELFTEST` line. Every step here is listed in `selftest-required.json`.
 */
internal class SelfTest(
    private val environment: SelfTestEnvironment,
    private val config: DesktopConfig,
) : DesktopHarness {
    private class Failure(val step: String, val reason: String, val shot: String? = null)

    private val result = SelfTestResult(APP_ID, SelfTestResult.platform(), desktopAppVersion())
    private val finished = AtomicBoolean()
    private val box = SelfTestSandbox.create()
    private val preferences = SandboxPreferences()
    private val fixtures = Fixtures(box, preferences)

    @Volatile private var current = "start"
    private var failure: Failure? = null

    /** What the next file or folder picker returns, instead of a system dialog. */
    private var picked: File? = null

    override val settings: SettingsStore = PrefsSettingsStore(preferences)

    private lateinit var ui: DesktopUi
    private lateinit var screen: ScreenDriver

    /** Runs everything and returns the exit code: 0 PASS, 1 FAIL. */
    fun run(): Int {
        thread(isDaemon = true, name = "self-test-limit") {
            Thread.sleep(environment.timeoutMillis)
            finish(Failure(current, "not finished after ${environment.timeoutMillis / 1000} s"))?.let(Runtime.getRuntime()::halt)
        }
        try {
            fixtures.seedPreviousRelease()
            runDesktopApp(
                config.copy(
                    initialFiles = emptyList(),
                    folderPicker = { _, _, done -> done(picked) },
                    multiFilePicker = { _, _, _, done -> done(listOfNotNull(picked)) },
                ),
                harness = this,
            )
        } catch (e: Throwable) {
            fail(e)
        }
        // Null: the time limit has already reported, and is ending the program.
        return finish(failure) ?: 1
    }

    /** Cleans up, then reports once; whoever comes second gets null. A failed cleanup is a failure. */
    private fun finish(failed: Failure?): Int? {
        if (!finished.compareAndSet(false, true)) return null
        val problem = failed ?: runCatching { box.close() }.exceptionOrNull()?.let { Failure("cleanup", it.message ?: "$it") }
        if (failed != null) runCatching { box.close() }
        val out = environment.out?.let(::File)
        if (problem == null) result.pass(out) else result.fail(problem.step, problem.reason, out, problem.shot)
        return if (problem == null) 0 else 1
    }

    private fun fail(e: Throwable) {
        if (failure == null) failure = Failure(current, e.message?.takeIf { it.isNotBlank() } ?: "$e", runCatching { capture() }.getOrNull())
    }

    @OptIn(ExperimentalComposeUiApi::class)
    override suspend fun beforeShow() {
        val window = Window.getWindows().filterIsInstance<ComposeWindow>().single()
        // Compose's own handler opens an error dialog; here the test fails instead.
        window.exceptionHandler = WindowExceptionHandler { e ->
            fail(e)
            window.dispose()
        }
        BehindEverything.keep(window)
    }

    override suspend fun drive(ui: DesktopUi) {
        this.ui = ui
        screen = ScreenDriver(ui.window, LATIN, fixtures.names)
        try {
            screen.await("the window") { ui.window.isShowing.takeIf { it } }
            ui.window.toBack()
            flows()
        } catch (e: Throwable) {
            fail(e)
        }
        ui.quit()
    }

    private suspend fun step(id: String, block: suspend () -> Unit) {
        current = id
        result.progress(id)
        block()
        result.step(id)
    }

    private suspend fun flows() {
        step("u4.upgrade") { upgradeFromPreviousRelease() }
        step("u1.language") { language() }
        step("u2.theme") { theme() }
        step("u3.window") { windowSizes() }
        step("menu") { menu() }
        step("create.zip") { create(CreateFormatOption.ZIP) }
        step("list") { list() }
        step("test") { testIntegrity() }
        step("extract.all") { extractAll("create.zip") }
        step("extract.selected") { extractSelected() }
        step("create.7z") { create(CreateFormatOption.SEVEN_Z); extractAll("create.7z") }
        step("create.tar-gz") { create(CreateFormatOption.TAR_GZ); extractAll("create.tar-gz") }
        step("rar") { rar() }
        step("password.zip") { passwordOnExtract() }
        step("password.7z-names") { passwordOnOpen() }
        step("hostile.zip") { hostile(fixtures.hostileZip(), "hostile/zip/hostile/good.txt" to 4L) }
        step("hostile.rar") { hostile(fixtures.hostileRar()) }
        step("corrupt") { corrupt() }
    }

    // ---- U1 to U4 ------------------------------------------------------------------------------------

    /** The app was started on the settings 1.1.0 saved ([Fixtures.seedPreviousRelease]): each still counts, none is lost. */
    private suspend fun upgradeFromPreviousRelease() {
        val app = ui.app
        screen.await("the Hindi home screen") { screen.node(HINDI_RECENT) }
        expect("language", "hi", app.language)
        expect("theme", "dark", app.host.theme.selected)
        expect("dark window", true, ui.isDark())
        expect("smart extraction", false, app.extractionPrefs.smartExtract)
        expect("file dates", false, app.extractionPrefs.preserveModificationTime)
        expect("conflict choice", DefaultConflictMode.AUTO_RENAME, app.extractionPrefs.defaultConflictMode)
        expect("recent archives", fixtures.previousRecents, app.recentArchives.map { it.path })
        expect("recent archive still there", listOf(true, false), app.recentArchives.map { it.exists })
        expect("window width", Fixtures.PREVIOUS_WIDTH, ui.window.width)
        for ((key, value) in fixtures.previousSettings - "window.bounds" - OLD_UPDATE_KEYS) expect("saved $key", value, settings.getString(key))
        for (key in OLD_UPDATE_KEYS) expect("the old updater's $key", null, settings.getString(key))
        expect("automatic update check", false, app.updates?.state?.value?.automatic)
        // The rest of the test wants the app's own defaults.
        app.setSmartExtractDefault(true)
        app.setPreserveMtimeDefault(true)
        app.setDefaultConflictMode(DefaultConflictMode.PROMPT)
    }

    private suspend fun language() {
        screen.audit(hindi = true)
        click(Res.string.common_settings)
        screen.awaitTag(settingChoiceTag("language"))
        screen.audit(hindi = true)
        choose("language", "English")
        screen.await("Settings in English") { screen.node("Language") }
        expect("saved language", "en", settings.getString("language"))
        screen.audit()
        choose("language", "Hindi")
        screen.await("Settings in Hindi") { screen.node(HINDI_SETTINGS) }
        expect("saved language", "hi", settings.getString("language"))
        screen.audit(hindi = true)
        choose("language", "English")
        screen.await("Settings in English again") { screen.node("Language") }
    }

    /** Settings is open. The colour of the drawn text says whether the theme really changed. */
    private suspend fun theme() {
        for ((id, dark) in listOf("light" to false, "dark" to true, "light" to false)) {
            choose("theme", id)
            screen.await("the $id theme") { (ui.isDark() == dark && screen.textIsLight("Language") == dark).takeIf { it } }
            expect("saved theme", id, settings.getString("theme"))
        }
        screen.audit()
        click(Res.string.common_close)
        screen.awaitGone(settingChoiceTag("theme"))
    }

    /** The smallest and a large window, with the home screen, an open archive, Settings and Create, in both languages. */
    private suspend fun windowSizes() {
        val archive = fixtures.plainZip()
        val area = currentScreens().first()
        val large = minOf(1400, area.width) to minOf(900, area.height)
        for ((width, height) in listOf(MIN_WINDOW_WIDTH_DP to MIN_WINDOW_HEIGHT_DP, large)) {
            ui.windowState.placement = WindowPlacement.Floating
            ui.windowState.size = DpSize(width.dp, height.dp)
            screen.await("a window of $width x $height") {
                (abs(ui.window.width - width) <= 1 && abs(ui.window.height - height) <= 1 && screen.fillsWindow()).takeIf { it }
            }
            for (language in listOf("Hindi", "English")) {
                val hindi = language == "Hindi"
                ui.app.selectHome()
                click(Res.string.common_settings)
                screen.awaitTag(settingChoiceTag("language"))
                choose("language", language)
                screen.await("$language") { (ui.app.languageChoice.name == language).takeIf { it } }
                screen.audit(hindi)
                click(Res.string.common_close)
                screen.awaitGone(settingChoiceTag("language"))
                screen.audit(hindi)
                click(Res.string.home_create_archive)
                screen.awaitText(getString(Res.string.create_title))
                screen.audit(hindi)
                click(Res.string.common_cancel)
                screen.await("Create closed") { (ui.app.createDialog == null).takeIf { it } }
                open(archive)
                expect("folder list button", width >= 840, screen.node(getString(Res.string.browser_toggle_tree)) != null)
                screen.audit(hindi)
                closeTab()
            }
        }
    }

    /** The system menu bar on macOS, the app's own one on Windows. */
    private suspend fun menu() {
        val file = getString(Res.string.menu_file)
        val create = getString(Res.string.home_create_archive)
        ui.app.selectHome()
        val bar = ui.window.jMenuBar
        if (bar != null) {
            val menu = (0 until bar.menuCount).map(bar::getMenu).firstOrNull { it.text == file } ?: error("no menu \"$file\"")
            val item = (0 until menu.itemCount).mapNotNull(menu::getItem).firstOrNull { it.text == create } ?: error("no menu item \"$create\"")
            item.doClick(0)
        } else {
            screen.click(file)
            screen.await("the menu's items") { (screen.count(create) > 1).takeIf { it } }
            screen.click(create)
        }
        screen.awaitText(getString(Res.string.create_title))
        click(Res.string.common_cancel)
        screen.await("Create closed") { (ui.app.createDialog == null).takeIf { it } }
    }

    // ---- Archives ------------------------------------------------------------------------------------

    /** Drops the sample folder on the window, fills in Create Archive and opens what was made. */
    private suspend fun create(format: CreateFormatOption, password: String? = null) {
        val output = File(fixtures.folder("made/$current"), "${fixtures.source.name}${format.extension}")
        ui.app.handleDroppedPaths(listOf(fixtures.source.path))
        screen.awaitText(getString(Res.string.create_title))
        screen.click(format.extension)
        val dialog = ui.app.createDialog ?: error("Create Archive is closed")
        screen.await("the format") { (dialog.format == format).takeIf { it } }
        screen.type("the output path", output.path) { it.editable == dialog.outputPath }
        if (password != null) {
            val label = getString(Res.string.prompt_password_label)
            screen.type("the password", password) { label in it.texts }
        }
        click(Res.string.create_action)
        screen.awaitText(getString(Res.string.op_create_done_title))
        check(output.length() > 0) { "${output.name} was not written" }
        if (password == null) {
            click(Res.string.op_open_archive_tab)
            awaitListing()
        } else {
            click(Res.string.common_close)
            screen.await("the result closed") { (ui.app.operation == null).takeIf { it } }
        }
    }

    /** The archive made before is open: every entry is listed, and the filter finds one. */
    private suspend fun list() {
        val tab = ui.app.activeTab ?: error("no archive is open")
        val files = tab.listing?.entries.orEmpty().filter { !it.isDirectory }.map { it.path }.toSet()
        expect("listed files", fixtures.sourceHashes.keys.map { "${fixtures.source.name}/$it" }.toSet(), files)
        screen.awaitText(fixtures.source.name)
        screen.type("the filter", HINDI_FILE) { it.editable == "" }
        screen.await("the filtered row") { screen.node("${fixtures.source.name}/$HINDI_FILE") }
        expect("rows after the filter", 1, tab.visibleRows().size)
        tab.filterQuery = ""
    }

    private suspend fun testIntegrity() {
        click(Res.string.browser_test_integrity)
        screen.awaitText(getString(Res.string.op_test_done_title))
        val done = ui.app.operation as? OperationUiState.CompletedTest ?: error("no test result")
        check(done.summary.entriesVerified >= fixtures.sourceHashes.size) { "only ${done.summary.entriesVerified} entries verified" }
        click(Res.string.common_close)
        screen.await("the result closed") { (ui.app.operation == null).takeIf { it } }
    }

    /** Extract (Smart) next to the archive made in step [made]; every file comes back byte for byte. */
    private suspend fun extractAll(made: String) {
        click(Res.string.browser_extract_smart)
        extracted()
        expect("extracted files", fixtures.sourceHashes, fixtures.hashes(File(fixtures.folder("made/$made"), fixtures.source.name)))
        closeTab()
    }

    private suspend fun extractSelected() {
        val target = fixtures.folder("selected")
        open(File(fixtures.folder("made/create.zip"), "${fixtures.source.name}.zip"))
        val tab = ui.app.activeTab ?: error("no archive is open")
        tab.toggleSelect("${fixtures.source.name}/$HINDI_FILE")
        picked = target
        click(Res.string.browser_extract_selected)
        extracted()
        expect("extracted files", mapOf("${fixtures.source.name}/$HINDI_FILE" to fixtures.sourceHashes.getValue(HINDI_FILE)), fixtures.hashes(target))
        closeTab()
    }

    /** RAR goes through the native library inside the packaged app (issue ZE-006). */
    private suspend fun rar() {
        val archive = fixtures.rar()
        open(archive)
        click(Res.string.browser_extract_smart)
        extracted()
        expect("extracted RAR files", listOf("a.txt" to 3840L, "b.txt" to 3840L, "c.txt" to 4080L), fixtures.sizes(File(archive.parentFile, archive.nameWithoutExtension)))
        closeTab()
    }

    private suspend fun passwordOnExtract() {
        create(CreateFormatOption.ZIP, fixtures.password)
        open(File(fixtures.folder("made/$current"), "${fixtures.source.name}.zip"))
        click(Res.string.browser_extract_smart)
        unlock()
        extracted()
        expect("extracted files", fixtures.sourceHashes, fixtures.hashes(File(fixtures.folder("made/$current"), fixtures.source.name)))
        closeTab()
        check(preferences.values().none { fixtures.password in it }) { "the password was saved in the settings" }
    }

    /** A 7z with encrypted names asks before it lists anything. */
    private suspend fun passwordOnOpen() {
        create(CreateFormatOption.SEVEN_Z, fixtures.password)
        ui.app.selectHome()
        picked = File(fixtures.folder("made/$current"), "${fixtures.source.name}.7z")
        click(Res.string.home_open_archive)
        unlock()
        awaitListing()
        extractAll(current)
    }

    /** A wrong password is refused and said so; the right one is taken. Nothing was extracted in between. */
    private suspend fun unlock() {
        screen.awaitText(getString(Res.string.prompt_password_title))
        val wrong = getString(Res.string.prompt_password_wrong)
        check(screen.node(wrong) == null) { "the first question already says the password is wrong" }
        enterPassword("not-${fixtures.password}")
        screen.awaitText(wrong)
        check(!File(fixtures.folder("made/$current"), fixtures.source.name).exists() || fixtures.hashes(File(fixtures.folder("made/$current"), fixtures.source.name)).isEmpty()) {
            "a wrong password still extracted files"
        }
        enterPassword(fixtures.password)
    }

    private suspend fun enterPassword(text: String) {
        val label = getString(Res.string.prompt_password_label)
        val prompt = screen.await("the password question") { ui.app.passwordPrompt }
        screen.type("the password", text) { label in it.texts }
        click(Res.string.prompt_unlock)
        screen.await("the password taken") { (ui.app.passwordPrompt !== prompt).takeIf { it } }
    }

    /**
     * An entry that points out of the folder is refused: an error on screen, and the only new files are [kept],
     * the harmless entries before it, in the archive's own folder.
     */
    private suspend fun hostile(archive: File, vararg kept: Pair<String, Long>) {
        val before = fixtures.everything()
        open(archive)
        click(Res.string.browser_extract_smart)
        val failed = screen.await("the refusal") { ui.app.operation?.takeIf { it !is OperationUiState.Running } }
        check(failed is OperationUiState.Failed && failed.error is GatewayError.SecurityViolation) { "not refused: $failed" }
        screen.awaitText(archive.name)
        val after = fixtures.everything()
        expect("new files after a refused archive", kept.toList(), after - before.toSet())
        expect("files gone after a refused archive", emptyList<Any>(), before - after.toSet())
        click(Res.string.common_close)
        closeTab()
    }

    private suspend fun corrupt() {
        open(fixtures.corruptZip())
        click(Res.string.browser_test_integrity)
        val failed = screen.await("the damage found") { ui.app.operation?.takeIf { it !is OperationUiState.Running } }
        check(failed is OperationUiState.Failed && failed.error is GatewayError.CorruptArchive) { "not reported as damaged: $failed" }
        click(Res.string.common_close)
        closeTab()
    }

    // ---- Shared moves --------------------------------------------------------------------------------

    /** Home, Open Archive…, and the "picked" file. */
    private suspend fun open(archive: File) {
        ui.app.selectHome()
        picked = archive
        click(Res.string.home_open_archive)
        awaitListing()
    }

    private suspend fun awaitListing() {
        screen.await("the archive's list") { ui.app.activeTab?.listing?.takeIf { ui.app.activeTab?.isLoading == false } }
        screen.await("the Extract button") { screen.node(getString(Res.string.browser_extract_smart))?.takeIf { it.enabled } }
    }

    private suspend fun extracted() {
        screen.await("the extraction") { ui.app.operation?.takeIf { it !is OperationUiState.Running } }
            .let { check(it is OperationUiState.CompletedExtract) { "not extracted: $it" } }
        screen.awaitText(getString(Res.string.op_extract_done_title))
        click(Res.string.common_close)
        screen.await("the result closed") { (ui.app.operation == null).takeIf { it } }
    }

    private fun closeTab() {
        ui.app.activeTab?.let { ui.app.closeTab(it.id) }
    }

    private suspend fun click(text: StringResource) = screen.click(getString(text))

    private suspend fun choose(key: String, id: String) {
        screen.clickTag(settingChoiceTag(key))
        screen.clickTag(settingOptionTag(key, id))
        screen.awaitGone(settingOptionTag(key, id))
    }

    private fun expect(what: String, wanted: Any?, got: Any?) = check(wanted == got) { "$what: expected $wanted, got $got" }

    /** The app's present state drawn again off screen (a screen capture would show other windows). */
    private fun capture(): String? {
        val folder = environment.shots?.let(::File) ?: return null
        folder.mkdirs()
        val scale = ui.window.graphicsConfiguration.defaultTransform.scaleX.toFloat()
        val size = ui.window.contentPane.size
        val scene = ImageComposeScene((size.width * scale).toInt(), (size.height * scale).toInt(), Density(scale)) {
            ProvideLanguage(ui.app.language) { ZipExtractorApp(ui.app) }
        }
        return try {
            scene.render(0)
            val image = scene.render(2_000_000_000) // two seconds on: dialogs have faded in
            File(folder, "$current.png").apply { writeBytes(checkNotNull(image.encodeToData()).bytes) }.path
        } finally {
            scene.close()
        }
    }

    private companion object {
        const val APP_ID = "ks-zipextractor"
        const val HINDI_SETTINGS = "भाषा"
        const val HINDI_RECENT = "हाल के आर्काइव"

        /** Names that stay in Latin letters in Hindi (ks-utility specs/hindi-style.md). */
        val LATIN = listOf(
            "Potli Zip", "DEV", "ZIP", "RAR", "7z", "TAR.GZ", "tar", "gz", "English", "AES-256", "WinZip", "GitHub",
            "B", "KB", desktopAppVersion(),
        )
    }
}
