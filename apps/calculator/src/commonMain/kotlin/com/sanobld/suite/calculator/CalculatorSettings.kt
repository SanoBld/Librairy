package com.sanobld.suite.calculator

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Numbers
import androidx.compose.material.icons.rounded.Pin
import androidx.compose.material.icons.rounded.Percent
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.sanobld.suite.calculator.region.deviceRegion
import com.sanobld.suite.SuiteContainer
import com.sanobld.suite.SuiteSettingsPage
import com.sanobld.suite.calculator.math.Num
import com.sanobld.suite.calculator.math.NumberStyle
import com.sanobld.suite.calculator.math.format
import com.sanobld.suite.core.tx
import com.sanobld.suite.data.BoolPref
import com.sanobld.suite.data.collectAsState
import com.sanobld.suite.ui.navigation.NavController
import com.sanobld.suite.ui.settings.ChoiceOption
import com.sanobld.suite.ui.settings.SettingChoiceRow
import com.sanobld.suite.ui.settings.SettingSwitchRow
import com.sanobld.suite.ui.settings.SettingsPageFrame
import com.sanobld.suite.ui.settings.SettingsSection

internal val CalculatorSettingsPage = SuiteSettingsPage(
    "calculator", Icons.Rounded.Calculate, { tx("calculator_settings") }, { tx("calculator_settings_s") },
) { CalculatorSettings(it) }

@Composable
private fun CalculatorSettings(nav: NavController) {
    val settings = SuiteContainer.instance.settings
    val numbers by settings.collectAsState(CalculatorPrefs.numberStyle)
    val digits by settings.collectAsState(CalculatorPrefs.digits)
    val system by settings.collectAsState(CalculatorPrefs.unitSystem)
    val region = remember { deviceRegion() }
    val auto = tx("calculator_set_auto")
    val country = if (region.country.isEmpty()) "" else " (${region.country})"
    val sample = checkNotNull(Num.parse("1234567.89"))
    SettingsPageFrame(nav, tx("calculator_settings")) {
        SettingsSection(tx("calculator_set_results")) {
            row {
                SettingChoiceRow(
                    Icons.Rounded.Pin, tx("calculator_set_numbers"),
                    listOf(ChoiceOption("auto", auto)) +
                        listOf("space" to NumberStyle.Space, "comma" to NumberStyle.Comma, "dot" to NumberStyle.Dot, "apostrophe" to NumberStyle.Apostrophe, "indian" to NumberStyle.Indian).map { (id, s) -> ChoiceOption(id, sample.format(12, s)) },
                    numbers, { settings.put(CalculatorPrefs.numberStyle, it) },
                    description = tx("calculator_set_numbers_s") + country,
                )
            }
            row {
                SettingChoiceRow(
                    Icons.Rounded.Numbers, tx("calculator_set_digits"),
                    listOf(6, 8, 10, 12, 16, 24, 32).map { ChoiceOption("$it", "$it") },
                    "$digits", { settings.put(CalculatorPrefs.digits, it.toInt()) },
                    description = tx("calculator_set_digits_s"),
                )
            }
            row { Switch(CalculatorPrefs.fractions, Icons.Rounded.Percent, tx("calculator_set_fractions"), tx("calculator_set_fractions_s")) }
        }
        SettingsSection(tx("calculator_set_units")) {
            row {
                SettingChoiceRow(
                    Icons.Rounded.Straighten, tx("calculator_set_system"),
                    listOf(ChoiceOption("auto", auto)) + listOf("metric", "us", "uk").map { ChoiceOption(it, when (it) { "metric" -> tx("calculator_set_system_metric"); "us" -> tx("calculator_set_system_us"); else -> tx("calculator_set_system_uk") }) },
                    system,
                    {
                        settings.put(CalculatorPrefs.unitSystem, it)
                        // The converter opens with the units of the new system
                        settings.put(CalculatorPrefs.unitPairs, "")
                    },
                    description = tx("calculator_set_system_s") + country,
                )
            }
        }
        SettingsSection(tx("calculator_set_keys")) {
            row { Switch(CalculatorPrefs.memoryKeys, Icons.Rounded.Save, tx("calculator_set_memory"), "MC, MR, M+, M\u2212, MS") }
            row { Switch(CalculatorPrefs.keepHistory, Icons.Rounded.History, tx("calculator_set_history"), tx("calculator_set_history_s")) }
        }
    }
}

@Composable
private fun Switch(pref: BoolPref, icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, subtitle: String) {
    val settings = SuiteContainer.instance.settings
    val value by settings.collectAsState(pref)
    SettingSwitchRow(icon, title, value, { settings.put(pref, it) }, subtitle = subtitle)
}
