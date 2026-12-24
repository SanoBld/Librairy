package com.sanobld.suite.library.android

import android.app.NotificationManager
import android.app.job.JobScheduler
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.sanobld.suite.update.InstallResult
import com.sanobld.suite.update.PackageKind
import com.sanobld.suite.update.UpdatePlatform
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File

/** What the manifest must provide for the updates: the file name, the provider, the job, the notification. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UpdatesOnAndroidTest {
    private val app get() = ApplicationProvider.getApplicationContext<LibraryApplication>()

    @Test
    fun knowsTheNameOfItsFiles() {
        assertEquals("Librairy", UpdatePlatform.fileName())
    }

    @Test
    fun asksToAllowInstallsThenOpensTheInstaller() {
        val apk = File(UpdatePlatform.downloadDir(), "Horloge-android.apk").apply { parentFile!!.mkdirs(); writeText("x") }
        shadowOf(app.packageManager).setCanRequestPackageInstalls(false)
        assertEquals(InstallResult.NeedsPermission, UpdatePlatform.install(apk.path, PackageKind.Apk, update = true, self = false))
        shadowOf(app).clearNextStartedActivities()
        shadowOf(app.packageManager).setCanRequestPackageInstalls(true)
        assertEquals(InstallResult.Started, UpdatePlatform.install(apk.path, PackageKind.Apk, update = true, self = false))
        val sent: Intent = shadowOf(app).nextStartedActivity
        assertEquals("content", sent.data!!.scheme)
        assertEquals("${app.packageName}.suiteupdates", sent.data!!.authority)
    }

    @Test
    fun schedulesOneDailyJobAndStopsIt() {
        val jobs = app.getSystemService(Context.JOB_SCHEDULER_SERVICE) as JobScheduler
        UpdatePlatform.schedule(true)
        UpdatePlatform.schedule(true)
        assertEquals(1, jobs.allPendingJobs.size)
        UpdatePlatform.schedule(false)
        assertEquals(0, jobs.allPendingJobs.size)
    }

    @Test
    fun notifies() {
        UpdatePlatform.notify("La version 2.0.0 est disponible", "Ouvrez Librairy pour mettre à jour")
        val manager = app.getSystemService(NotificationManager::class.java)
        assertEquals(1, shadowOf(manager).allNotifications.size)
    }
}
