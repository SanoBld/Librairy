package com.sanobld.suite

import com.sanobld.suite.core.AppState
import com.sanobld.suite.core.EcoModeController
import com.sanobld.suite.core.LocaleManager
import com.sanobld.suite.core.PlatformCaps
import com.sanobld.suite.core.appDataDirectory
import okio.Path.Companion.toPath
import com.sanobld.suite.core.StringTable
import com.sanobld.suite.core.createSettingsDataStore
import com.sanobld.suite.data.Backup
import com.sanobld.suite.data.BackupDescriptor
import com.sanobld.suite.data.CustomFontStore
import com.sanobld.suite.data.NothingFontStore
import com.sanobld.suite.data.NothingSerifStore
import com.sanobld.suite.data.Prefs
import com.sanobld.suite.data.SettingsStore
import com.sanobld.suite.update.Updater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking

/** Holds the long-lived objects of the running app. Created once by [SuiteBootstrap]. */
class SuiteContainer(
    val app: SuiteApp,
    val appScope: CoroutineScope,
    val settings: SettingsStore,
    val state: AppState,
) {
    companion object {
        private var current: SuiteContainer? = null

        /** Id of the app being started. Known before the settings file is opened. */
        var appId: String = "app"
            internal set

        val instance: SuiteContainer
            get() = current ?: error("SuiteBootstrap.start has not run")

        val instanceOrNull: SuiteContainer?
            get() = current

        fun install(container: SuiteContainer) {
            current = container
        }
    }
}

/** Starts the common base of an app. Android: from Application.onCreate. Computers: from main(). */
object SuiteBootstrap {
    fun start(app: SuiteApp) {
        if (SuiteContainer.instanceOrNull != null) return
        SuiteContainer.appId = app.id
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        // The settings are read before the first frame, so the theme never flashes.
        val settings = runBlocking { SettingsStore.create(createSettingsDataStore(), scope) }
        // A restore staged by the Librairy app on a computer. A damaged one must not stop the app from starting.
        runCatching { runBlocking { Backup.applyPending(settings, appDataDirectory().toPath(), app.backup) } }
        // Read by the Librairy app on a computer, to save every app at once
        if (PlatformCaps.name == "desktop") runCatching { BackupDescriptor.write(appDataDirectory().toPath(), app.backup) }
        start(app, settings, scope)
    }

    /** Same, with a settings store made by the caller (tests, screenshots). */
    fun start(app: SuiteApp, settings: SettingsStore, scope: CoroutineScope) {
        SuiteContainer.appId = app.id
        app.strings?.let { StringTable.addSource(it) }
        // The language picked in the Android settings wins, then the saved one, then the one of the device.
        val system = LocaleManager.systemChoice()
        val code = system ?: if (settings.contains(Prefs.locale)) settings.get(Prefs.locale) else LocaleManager.deviceLanguage() ?: settings.get(Prefs.locale)
        if (settings.get(Prefs.locale) != code || !settings.contains(Prefs.locale)) settings.put(Prefs.locale, code)
        LocaleManager.init(code)
        CustomFontStore.load(settings)
        NothingFontStore.load(settings)
        NothingSerifStore.load(settings)
        val state = AppState(settings, scope)
        val container = SuiteContainer(app, scope, settings, state)
        SuiteContainer.install(container)
        state.init()
        EcoModeController.start(scope, settings, state)
        app.onStart(container)
        Updater.start(container)
    }
}
