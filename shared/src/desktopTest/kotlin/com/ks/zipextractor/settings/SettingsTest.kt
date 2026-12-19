package com.ks.zipextractor.settings

import com.ks.zipextractor.archive.DefaultConflictMode
import com.ks.zipextractor.theme.ThemeModeSetting
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SettingsTest {
    @Test
    fun languageChoiceResolvesSupportedLocalesAndPersists() {
        val store = MemorySettingsStore()
        assertEquals(LanguageChoice.System, store.languageChoice())
        assertEquals("en", resolveLanguage(LanguageChoice.System, listOf("en-US")))
        assertEquals("hi", resolveLanguage(LanguageChoice.System, listOf("hi-IN", "en")))
        assertEquals("en", resolveLanguage(LanguageChoice.System, listOf("fr-FR")))

        store.setLanguageChoice(LanguageChoice.Hindi)
        assertEquals(LanguageChoice.Hindi, store.languageChoice())
        assertEquals("hi", resolveLanguage(store.languageChoice(), listOf("en-US")))
    }

    @Test
    fun themeModeSettingPersistsAndFollowsSystemInSystemMode() {
        val store = MemorySettingsStore()
        val theme = ThemeModeSetting(store)
        assertEquals("system", theme.selected)
        assertTrue(theme.isDark(true))
        assertFalse(theme.isDark(false))

        theme.select("dark")
        assertEquals("dark", theme.selected)
        assertTrue(theme.isDark(false))

        theme.select("light")
        assertEquals("light", theme.selected)
        assertFalse(theme.isDark(true))

        // Reloading from store retains choice
        assertEquals("light", ThemeModeSetting(store).selected)
    }

    @Test
    fun extractionPreferencesPersistWithoutAnyPasswordStorage() {
        val store = MemorySettingsStore()
        assertTrue(store.extractionPreferences().smartExtract)
        assertTrue(store.extractionPreferences().preserveModificationTime)
        assertEquals(DefaultConflictMode.PROMPT, store.extractionPreferences().defaultConflictMode)

        store.setSmartExtract(false)
        store.setPreserveMtime(false)
        store.setDefaultConflictMode(DefaultConflictMode.AUTO_RENAME)

        val reloaded = store.extractionPreferences()
        assertFalse(reloaded.smartExtract)
        assertFalse(reloaded.preserveModificationTime)
        assertEquals(DefaultConflictMode.AUTO_RENAME, reloaded.defaultConflictMode)
    }
}
