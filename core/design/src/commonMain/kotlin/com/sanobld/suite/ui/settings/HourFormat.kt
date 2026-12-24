package com.sanobld.suite.ui.settings

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import com.sanobld.suite.SuiteContainer
import com.sanobld.suite.core.L
import com.sanobld.suite.core.platformUses24Hours
import com.sanobld.suite.core.tx
import com.sanobld.suite.data.Prefs
import com.sanobld.suite.data.collectAsState

private fun resolve(mode: String) = when (mode) {
    "24" -> true
    "12" -> false
    else -> platformUses24Hours()
}

/** 24 hour clock? Follows the setting, else the device. */
fun is24Hours(): Boolean = resolve(SuiteContainer.instance.settings.get(Prefs.hourFormat))

@Composable
fun rememberIs24Hours(): Boolean {
    val mode by SuiteContainer.instance.settings.collectAsState(Prefs.hourFormat)
    return resolve(mode)
}

/** The same row in every app that shows times. */
@Composable
fun SettingHourFormatRow(onChanged: () -> Unit = {}) {
    val settings = SuiteContainer.instance.settings
    val mode by settings.collectAsState(Prefs.hourFormat)
    SettingChoiceRow(
        Icons.Rounded.AccessTime, tx("hours_title"),
        listOf(ChoiceOption("auto", L.settingsThemeAuto), ChoiceOption("24", "24 h"), ChoiceOption("12", "12 h")),
        mode, {
            settings.put(Prefs.hourFormat, it)
            onChanged()
        },
    )
}
