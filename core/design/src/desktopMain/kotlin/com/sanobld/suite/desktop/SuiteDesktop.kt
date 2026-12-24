package com.sanobld.suite.desktop

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.FrameWindowScope
import androidx.compose.ui.window.Notification
import androidx.compose.ui.window.Tray
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.isTraySupported
import androidx.compose.ui.window.rememberTrayState
import androidx.compose.ui.window.rememberWindowState
import com.sanobld.suite.SuiteApp
import com.sanobld.suite.SuiteBootstrap
import com.sanobld.suite.SuiteContainer
import com.sanobld.suite.SuiteRoot
import com.sanobld.suite.core.AppVisibility
import com.sanobld.suite.core.tx
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filter
import java.awt.Dimension

/**
 * Opens [app] in a window. The main() of every desktop shell calls it. The icon is the resource "icon.png".
 * An app with SuiteApp.keepsRunning can stay without its window, and starts that way with the argument "--hidden".
 */
fun suiteDesktop(app: SuiteApp, size: DpSize = DpSize(1080.dp, 760.dp), args: Array<String> = emptyArray()) {
    // Before any window or notification: Windows then names the app in the taskbar
    WindowsChrome.setAppId(app.id)
    SuiteContainer.appId = app.id
    if (app.keepsRunning != null && !DesktopPresence.claim()) return
    SuiteBootstrap.start(app)
    val bytes = checkNotNull(SuiteContainer::class.java.classLoader.getResourceAsStream("icon.png")) { "icon.png is missing" }.use { it.readBytes() }
    val icon = BitmapPainter(org.jetbrains.skia.Image.makeFromEncoded(bytes).toComposeImageBitmap())
    val startHidden = app.keepsRunning != null && "--hidden" in args
    application {
        val state = rememberWindowState(size = size, isMinimized = startHidden && !isTraySupported)
        var shown by remember { mutableStateOf(!startHidden || !isTraySupported) }
        val background = app.keepsRunning?.collectAsState()?.value == true
        val close = {
            when {
                app.keepsRunning?.value != true -> exitApplication()
                isTraySupported -> shown = false
                // No icon next to the clock (GNOME): a minimized window can still be found
                else -> state.isMinimized = true
            }
        }
        if (isTraySupported && (background || !shown)) {
            val tray = rememberTrayState()
            DisposableEffect(tray) {
                DesktopPresence.notifier = { title, text -> tray.sendNotification(Notification(title, text)) }
                onDispose { DesktopPresence.notifier = null }
            }
            Tray(icon = icon, state = tray, tooltip = app.name(), onAction = DesktopPresence::show) {
                Item(tx("tray_open"), onClick = DesktopPresence::show)
                Item(tx("tray_quit"), onClick = ::exitApplication)
            }
        }
        Window(
            onCloseRequest = close,
            visible = shown,
            title = app.name(),
            icon = icon,
            state = state,
            undecorated = isFramelessOs,
        ) {
            LaunchedEffect(Unit) { window.minimumSize = Dimension(360, 560) }
            // A minimized window counts as hidden: loops and background work pause.
            LaunchedEffect(state.isMinimized, shown) { AppVisibility.set(shown && !state.isMinimized) }
            LaunchedEffect(Unit) {
                DesktopPresence.showRequests.filter { it > 0 }.collect {
                    shown = true
                    state.isMinimized = false
                    // On top for a moment: a system that refuses to change the active window still shows it
                    window.isAlwaysOnTop = true
                    window.toFront()
                    window.requestFocus()
                    delay(600)
                    window.isAlwaysOnTop = false
                }
            }
            SuiteRoot { content ->
                if (isFramelessOs) {
                    DesktopFrame(state, app.name(), icon, close, content)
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
