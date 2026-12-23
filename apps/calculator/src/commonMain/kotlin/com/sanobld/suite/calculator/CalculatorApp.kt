package com.sanobld.suite.calculator

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.rounded.Calculate
import com.sanobld.suite.SuiteApp
import com.sanobld.suite.SuiteTab
import com.sanobld.suite.calculator.convert.RatesSource
import com.sanobld.suite.calculator.resources.Res
import com.sanobld.suite.calculator.ui.CalculatorTab
import com.sanobld.suite.core.SUITE_VERSION
import com.sanobld.suite.core.tx

/** What this app gives to the common base (see SuiteApp). */
val CalculatorApp = SuiteApp(
    id = "calculator",
    name = { tx("calculator_app") },
    version = SUITE_VERSION,
    tabs = listOf(
        SuiteTab("calculator", Icons.Outlined.Calculate, Icons.Rounded.Calculate, { tx("calculator_tab_calculator") }) { CalculatorTab() },
    ),
    strings = { code -> Res.readBytes("files/strings/$code.json") },
    settingsPages = listOf(CalculatorSettingsPage),
    credits = listOf(RatesSource.NAME to RatesSource.URL),
)
