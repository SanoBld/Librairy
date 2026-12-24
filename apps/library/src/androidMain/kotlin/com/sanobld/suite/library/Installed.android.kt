package com.sanobld.suite.library

import android.content.Intent
import android.net.Uri
import com.sanobld.suite.AndroidPlatform

actual object Installed {
    private val app_ get() = AndroidPlatform.app

    actual fun version(app: CatalogApp): String? = try {
        app_.packageManager.getPackageInfo(app.packageName, 0).versionName
    } catch (_: Exception) {
        null
    }

    actual fun open(app: CatalogApp) {
        val intent = app_.packageManager.getLaunchIntentForPackage(app.packageName) ?: return
        app_.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    actual val canUninstall: Boolean get() = true

    actual fun uninstall(app: CatalogApp) {
        runCatching {
            app_.startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${app.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}
