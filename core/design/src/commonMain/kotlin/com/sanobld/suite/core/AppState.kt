package com.sanobld.suite.core

import com.sanobld.suite.data.Prefs
import com.sanobld.suite.data.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.random.Random

/**
 * Values that are not saved settings: they change while the app runs.
 * Saved settings are read from [SettingsStore] (see [Prefs]).
 */
class AppState(
    private val settings: SettingsStore,
    private val scope: CoroutineScope,
) {
    /** Ticks once a minute so the hour based accent switch re-checks the clock. */
    private val _minuteTick = MutableStateFlow(0)
    val minuteTick: StateFlow<Int> = _minuteTick

    /** True when eco mode is really active right now. Read only this one. */
    private val _ecoModeActive = MutableStateFlow(false)
    val ecoModeActive: StateFlow<Boolean> = _ecoModeActive

    /** Why eco mode is on: "", "manual", "system" or "battery". */
    private val _ecoModeReason = MutableStateFlow("")
    val ecoModeReason: StateFlow<String> = _ecoModeReason

    /** Last known battery level (0 to 100, -1 = unknown). */
    private val _ecoBatteryLevel = MutableStateFlow(-1)
    val ecoBatteryLevel: StateFlow<Int> = _ecoBatteryLevel

    private val _ecoSystemSaver = MutableStateFlow(false)
    val ecoSystemSaver: StateFlow<Boolean> = _ecoSystemSaver

    private var started = false

    /** Startup rules. Called once by SuiteBootstrap. */
    fun init() {
        if (started) return
        started = true
        if (!settings.contains(Prefs.accent)) {
            // Android 12 and later: the wallpaper colours. Elsewhere, any hue of the wheel, colourful enough for every style.
            if (PlatformCaps.dynamicColor && !settings.contains(Prefs.useDynamicColor)) settings.put(Prefs.useDynamicColor, true)
            val c = com.materialkolor.hct.Hct.from(Random.nextDouble(0.0, 360.0), Random.nextDouble(40.0, 72.0), 50.0).toInt()
            settings.put(Prefs.accent, "#" + (c and 0xFFFFFF).toString(16).padStart(6, '0').uppercase())
        }
        scope.launch {
            while (true) {
                delay(60_000)
                // Hidden app: nothing to redraw. The tick comes as soon as it is shown again.
                AppVisibility.awaitVisible()
                _minuteTick.update { it + 1 }
            }
        }
    }

    // ── Eco mode (written by the eco mode controller) ────────────────────────

    fun setEco(active: Boolean, reason: String) {
        _ecoModeActive.value = active
        _ecoModeReason.value = if (active) reason else ""
    }

    fun setBattery(level: Int, systemSaver: Boolean) {
        _ecoBatteryLevel.value = level
        _ecoSystemSaver.value = systemSaver
    }
}
