package com.sanobld.suite

import androidx.compose.ui.window.ComposeUIViewController
import com.sanobld.suite.core.IosAppVisibility
import platform.UIKit.UIViewController

/** The whole app as an iOS screen. Each app calls it from its own MainViewController. */
fun suiteViewController(app: SuiteApp): UIViewController {
    IosAppVisibility.install()
    SuiteBootstrap.start(app)
    return ComposeUIViewController { SuiteRoot() }
}
