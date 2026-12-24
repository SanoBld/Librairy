package com.sanobld.suite

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.sanobld.suite.core.LocaleManager
import com.sanobld.suite.ui.components.M3OverlayHost
import com.sanobld.suite.ui.navigation.NavController
import com.sanobld.suite.ui.navigation.SuiteNavigation
import com.sanobld.suite.ui.navigation.hiddenFromReaders
import com.sanobld.suite.ui.theme.LocalIsDarkTheme
import com.sanobld.suite.ui.theme.LocalPageActive
import com.sanobld.suite.ui.theme.SuiteTheme
import com.sanobld.suite.ui.theme.SystemBarsStyle
import com.sanobld.suite.update.UpdatePrompt

/** The whole screen of an app of the suite. Call [SuiteBootstrap.start] before. [frame] adds a window frame inside the theme. */
@Composable
fun SuiteRoot(frame: @Composable (@Composable () -> Unit) -> Unit = { it() }) {
    val nav = remember { NavController() }
    SuiteTheme {
        SystemBarsStyle(LocalIsDarkTheme.current)
        val code by LocaleManager.code.collectAsState()
        // The person stays on the same page when the language changes: only the texts are read again.
        key(code) {
            CompositionLocalProvider(LocalLayoutDirection provides if (code == "ar") LayoutDirection.Rtl else LayoutDirection.Ltr) {
                frame {
                    val overlay = SuiteContainer.instance.app.overlay
                    val covered = overlay?.visible?.collectAsState()?.value == true
                    Box(Modifier.fillMaxSize()) {
                        Box(Modifier.fillMaxSize().hiddenFromReaders(covered)) {
                            CompositionLocalProvider(LocalPageActive provides !covered) { SuiteNavigation(nav) }
                        }
                        overlay?.content?.invoke()
                        M3OverlayHost()
                        UpdatePrompt(nav)
                    }
                }
            }
        }
    }
}
