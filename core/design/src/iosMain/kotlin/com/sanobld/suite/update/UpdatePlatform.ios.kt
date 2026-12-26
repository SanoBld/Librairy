package com.sanobld.suite.update

import com.sanobld.suite.core.appDataDirectory
import platform.Foundation.NSBundle

/** An iPhone app installed by hand cannot replace itself: the release page is opened. */
actual object UpdatePlatform {
    // The bundle is named like the files of the releases (tools/ios_project.py)
    actual fun fileName(): String? = NSBundle.mainBundle.objectForInfoDictionaryKey("CFBundleName") as? String ?: "iphone"
    actual fun portableName(app: String): String? = "$app-iphone.ipa"
    actual fun selfKind(): PackageKind = PackageKind.None
    actual fun systemKind(): PackageKind = PackageKind.None
    actual fun downloadDir(): String = appDataDirectory() + "/update"
    actual fun install(path: String, kind: PackageKind, update: Boolean, self: Boolean): InstallResult = InstallResult.Failed
    actual val canNotify: Boolean get() = false
    actual fun requestNotificationPermission() {}
    actual fun schedule(on: Boolean) {}
    actual fun notify(title: String, text: String) {}
}
