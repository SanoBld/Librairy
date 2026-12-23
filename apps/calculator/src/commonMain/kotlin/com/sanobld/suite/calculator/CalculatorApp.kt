package com.sanobld.suite.calculator

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import com.sanobld.suite.SuiteApp
import com.sanobld.suite.SuiteTab
import com.sanobld.suite.calculator.resources.Res
import com.sanobld.suite.core.SUITE_VERSION
import com.sanobld.suite.core.tx
import com.sanobld.suite.ui.components.EmptyState
import com.sanobld.suite.ui.components.TabPage

/** What this app gives to the common base (see SuiteApp). */
val CalculatorApp = SuiteApp(
    id = "calculator",
    name = { tx("calculator_app") },
    version = SUITE_VERSION,
    tabs = listOf(
        SuiteTab("calculator", Icons.Outlined.Calculate, Icons.Rounded.Calculate, { tx("calculator_tab_calculator") }) { SoonTab("calculator_tab_calculator", Icons.Rounded.Calculate) },
    ),
    strings = { code -> Res.readBytes("files/strings/$code.json") },
)

/** Takes the place of a screen that is not written yet. */
@Composable
private fun SoonTab(titleKey: String, icon: ImageVector) {
    TabPage(tx(titleKey)) { EmptyState(icon, tx(titleKey), tx("calculator_soon")) }
}
