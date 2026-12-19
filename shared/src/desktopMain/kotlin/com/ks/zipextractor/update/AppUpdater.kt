package com.ks.zipextractor.update

import com.ks.utility.appupdate.GitHubRepo
import com.ks.utility.appupdate.UpdateEngine
import com.ks.utility.appupdate.UpdateHttp
import com.ks.utility.appupdate.UpdatePlatform
import com.ks.utility.appupdate.UpdateStore
import com.ks.utility.appupdate.ui.HttpsUpdates
import com.ks.utility.appupdate.ui.SharedAppUpdates
import com.ks.utility.appupdate.ui.UpdateInstall
import com.ks.zipextractor.settings.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** What the updater before 1.3.0 saved. Its switch was on unless turned off; the shared one starts off and reads none of these. */
internal val OLD_UPDATE_KEYS = listOf("update.auto", "update.lastCheck", "update.lastAutoAttempt")

/**
 * ks-utility's shared updater for this app (its `specs/app-update.md`). A DEV build has it too, so its
 * section can be seen, but it asks nobody and says so: it must never be offered production files.
 */
fun appUpdater(
    version: String,
    isDev: Boolean,
    platform: UpdatePlatform,
    settings: SettingsStore,
    install: UpdateInstall,
    isBusy: () -> Boolean,
    http: UpdateHttp = HttpsUpdates(),
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
): SharedAppUpdates {
    OLD_UPDATE_KEYS.filter { settings.getString(it) != null }.forEach { settings.putString(it, null) }
    val store = object : UpdateStore {
        override fun get(key: String) = settings.getString(key)
        override fun put(key: String, value: String?) = settings.putString(key, value)
    }
    val engine = UpdateEngine(
        repo = GitHubRepo.parse("kslabs-apps/potli-zip")!!, app = "potli-zip", platform = platform,
        currentVersion = if (isDev && "-dev" !in version) "$version-dev" else version, store = store, http = http,
    )
    return SharedAppUpdates(engine, install, isBusy, scope)
}
