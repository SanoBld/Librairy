package com.sanobld.suite.library

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import com.sanobld.suite.AndroidPlatform
import com.sanobld.suite.update.UpdatePlatform
import java.io.File

actual object Installed {
    private val app_ get() = AndroidPlatform.app

    private fun info(app: CatalogApp) =
        if (app.packageName.isEmpty()) null else try {
            app_.packageManager.getPackageInfo(app.packageName, 0)
        } catch (_: Exception) {
            null
        }

    actual fun version(app: CatalogApp): String? = info(app)?.versionName

    actual fun open(app: CatalogApp) {
        val intent = app_.packageManager.getLaunchIntentForPackage(app.packageName) ?: return
        app_.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    actual fun canUninstall(app: CatalogApp): Boolean = app.packageName.isNotEmpty() && app.packageName != app_.packageName

    actual val confirmsUninstall: Boolean get() = true

    private fun start(action: String, app: CatalogApp) {
        runCatching {
            app_.startActivity(Intent(action, Uri.parse("package:${app.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    actual fun uninstall(app: CatalogApp) = start(Intent.ACTION_DELETE, app)

    // The app itself only: its data and cache need a special access, the system page shows them
    actual fun size(app: CatalogApp): Long? = info(app)?.applicationInfo?.let { a ->
        (listOfNotNull(a.sourceDir) + a.splitSourceDirs.orEmpty()).sumOf { File(it).length() }.takeIf { it > 0 }
    }

    actual val hasDetails: Boolean get() = true

    actual fun details(app: CatalogApp) = start(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app)

    actual fun packageOf(path: String): String? = app_.packageManager.getPackageArchiveInfo(path, 0)?.packageName
}

actual object Downloads {
    private val folder get() = File(UpdatePlatform.downloadDir())

    actual fun size(): Long = folder.walkTopDown().filter { it.isFile }.sumOf { it.length() }

    actual fun free(): Long? = AndroidPlatform.app.cacheDir.usableSpace.takeIf { it > 0 }

    actual fun clear() {
        folder.deleteRecursively()
    }
}
