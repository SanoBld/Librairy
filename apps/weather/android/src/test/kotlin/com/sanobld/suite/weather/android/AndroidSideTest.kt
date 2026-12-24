package com.sanobld.suite.weather.android

import android.Manifest
import android.app.NotificationManager
import android.app.job.JobScheduler
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.sanobld.suite.weather.data.Sky
import com.sanobld.suite.weather.data.DotGlyphs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AndroidSideTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    /** Android 14 throws when a job waits for the network without this permission: the app stopped. */
    @Test
    fun declaresWhatTheJobNeeds() {
        val asked = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS).requestedPermissions.orEmpty()
        for (p in listOf(Manifest.permission.ACCESS_NETWORK_STATE, Manifest.permission.RECEIVE_BOOT_COMPLETED, Manifest.permission.INTERNET)) {
            assert(p in asked) { p }
        }
    }

    /** Adding the widget plans the hourly update and shows what to do when no place is chosen. */
    @Test
    fun aWidgetCanBeAdded() {
        val manager = AppWidgetManager.getInstance(context)
        val id = shadowOf(manager).createWidget(WeatherWidget::class.java, R.layout.widget_material)
        shadowOf(android.os.Looper.getMainLooper()).idle()
        Thread.sleep(500)
        shadowOf(android.os.Looper.getMainLooper()).idle()
        val view = shadowOf(manager).getViewFor(id)
        assertEquals(View.VISIBLE, view.findViewById<TextView>(R.id.widget_empty).visibility)
        assertNotNull(context.getSystemService(JobScheduler::class.java).getPendingJob(1))
    }

    @Test
    fun everyDrawingFitsTheWidget() {
        for (code in listOf(0, 1, 2, 3, 45, 51, 61, 65, 66, 71, 75, 80, 95, 99)) for (day in listOf(true, false)) for (frame in 0..2) {
            val glyph = DotGlyphs.of(Sky.of(code), day, frame)
            assertEquals("$code $day $frame", 1, glyph.map { it.length }.distinct().size)
            val picture: Bitmap = glyphPicture(glyph, -1)
            assert(picture.width in 100..192 && picture.height in 40..192) { "$code ${picture.width}x${picture.height}" }
        }
    }
}
