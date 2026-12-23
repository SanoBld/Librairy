package com.sanobld.suite.desktop

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.FrameWindowScope
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.sanobld.suite.SuiteApp
import com.sanobld.suite.SuiteBootstrap
import com.sanobld.suite.SuiteContainer
import com.sanobld.suite.SuiteRoot
import com.sanobld.suite.core.AppVisibility
import kotlinx.coroutines.delay
import java.awt.Dimension

/** Opens [app] in a window. The main() of every desktop shell calls it. The icon is the resource "icon.png". */
fun suiteDesktop(app: SuiteApp, size: DpSize = DpSize(1080.dp, 760.dp)) {
    // Before any window or notification: Windows then names the app in the taskbar
    WindowsChrome.setAppId(app.id)
    SuiteBootstrap.start(app)
    val bytes = checkNotNull(SuiteContainer::class.java.classLoader.getResourceAsStream("icon.png")) { "icon.png is missing" }.use { it.readBytes() }
    val icon = BitmapPainter(org.jetbrains.skia.Image.makeFromEncoded(bytes).toComposeImageBitmap())
    application {
        val state = rememberWindowState(size = size)
        Window(
            onCloseRequest = ::exitApplication,
            title = app.name(),
            icon = icon,
            state = state,
            undecorated = isFramelessOs,
        ) {
            LaunchedEffect(Unit) { window.minimumSize = Dimension(360, 560) }
            // A minimized window counts as hidden: loops and background work pause.
            LaunchedEffect(state.isMinimized) { AppVisibility.set(!state.isMinimized) }
            SuiteRoot { content ->
                if (isFramelessOs) {
                    DesktopFrame(state, app.name(), icon, ::exitApplication, content)
                } else {
                    if (isWindows) NativeTitleBarColors()
                    content()
                }
            }
        }
    }
}

/** Windows: native frame (snap, resize, shadow), its title bar painted with the theme. */
@Composable
private fun FrameWindowScope.NativeTitleBarColors() {
    val s = MaterialTheme.colorScheme
    val dark = s.surface.luminance() < 0.5f
    LaunchedEffect(s.surface, s.onSurface, s.outlineVariant, dark) {
        var tries = 0
        while (!window.isDisplayable && tries++ < 40) delay(50)
        WindowsChrome.apply(window, dark, s.surface, s.onSurface, s.outlineVariant.copy(alpha = 0.6f).compositeOver(s.surface))
    }
}
