package com.sanobld.suite.update

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.sanobld.suite.AndroidPlatform
import com.sanobld.suite.core.design.R
import com.sanobld.suite.core.tx
import java.io.File

/** Extra of the intent that opens the app on its updates page. */
internal const val EXTRA_UPDATES = "suite.updates"

private const val CHANNEL = "suite_updates"
private const val JOB_ID = 7_402_001
private const val NOTICE_ID = 7_402_001

actual object UpdatePlatform {
    private val app get() = AndroidPlatform.app

    actual fun fileName(): String? = try {
        app.packageManager.getApplicationInfo(app.packageName, PackageManager.GET_META_DATA).metaData?.getString("suite.fileName")
    } catch (_: Exception) {
        null
    }

    actual fun selfKind(): PackageKind = PackageKind.Apk

    actual fun systemKind(): PackageKind = PackageKind.Apk

    actual fun portableName(app: String): String? = null

    actual fun downloadDir(): String = File(app.cacheDir, "update").absolutePath

    actual fun install(path: String, kind: PackageKind, update: Boolean, self: Boolean): InstallResult = try {
        if (!app.packageManager.canRequestPackageInstalls()) {
            app.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${app.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            InstallResult.NeedsPermission
        } else {
            val uri = FileProvider.getUriForFile(app, "${app.packageName}.suiteupdates", File(path))
            app.startActivity(
                Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            InstallResult.Started
        }
    } catch (_: Exception) {
        InstallResult.Failed
    }

    actual val canNotify: Boolean get() = true

    actual fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT < 33) return
        if (app.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return
        AndroidPlatform.activity?.requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 7402)
    }

    actual fun schedule(on: Boolean) {
        val scheduler = app.getSystemService(JobScheduler::class.java) ?: return
        if (!on) {
            scheduler.cancel(JOB_ID)
        } else if (scheduler.getPendingJob(JOB_ID) == null) {
            // Scheduling again would start the day over, so only when there is none
            scheduler.schedule(
                JobInfo.Builder(JOB_ID, ComponentName(app, UpdateJob::class.java))
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPeriodic(24 * 60 * 60_000L)
                    .setPersisted(true)
                    .build(),
            )
        }
    }

    actual fun notify(title: String, text: String) {
        val manager = app.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(NotificationChannel(CHANNEL, tx("upd_title"), NotificationManager.IMPORTANCE_DEFAULT))
        val open = app.packageManager.getLaunchIntentForPackage(app.packageName)?.apply {
            putExtra(EXTRA_UPDATES, true)
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val tap = open?.let { PendingIntent.getActivity(app, JOB_ID, it, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE) }
        manager.notify(
            NOTICE_ID,
            Notification.Builder(app, CHANNEL)
                .setSmallIcon(R.drawable.suite_update)
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(tap)
                .setAutoCancel(true)
                .build(),
        )
    }
}
