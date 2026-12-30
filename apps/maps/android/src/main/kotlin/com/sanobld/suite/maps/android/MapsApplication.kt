package com.sanobld.suite.maps.android

import com.sanobld.suite.maps.nav.Voices
import com.sanobld.suite.maps.distanceText
import com.sanobld.suite.maps.data.MapsPrefs
import android.util.Rational
import android.os.Build
import android.app.PictureInPictureParams
import android.app.Activity
import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import com.sanobld.suite.SuiteApplication
import com.sanobld.suite.maps.Maps
import com.sanobld.suite.maps.MapsApp
import com.sanobld.suite.maps.nav.Trip
import com.sanobld.suite.maps.parseGeo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class MapsApplication : SuiteApplication(MapsApp) {
    internal val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate() {
        super.onCreate()
        Voices.packs = NeuralVoices(this)
        Maps.testDrive = packageManager.getApplicationInfo(packageName, PackageManager.GET_META_DATA).metaData?.getBoolean("com.sanobld.suite.maps.testDrive") == true
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityCreated(activity: Activity, state: Bundle?) {
                if (state == null) open(activity.intent)
                (activity as? ComponentActivity)?.let { a ->
                    a.addOnNewIntentListener { open(it) }
                    a.addOnPictureInPictureModeChangedListener { Maps.small.value = it.isInPictureInPictureMode }
                    // Before Android 12 the small window is asked for on leaving
                    if (Build.VERSION.SDK_INT < 31) a.addOnUserLeaveHintListener {
                        if (guiding() && Maps.navigator.settings.get(MapsPrefs.away) == "window") runCatching { a.enterPictureInPictureMode(window(false)) }
                    }
                }
                // The service needs the app on screen to start; a trip begun from the car gets it now
                if (Maps.navigator.trip.value is Trip.Driving) guide()
            }

            override fun onActivityStarted(activity: Activity) {
                shown++
                bubble.hide()
            }
            override fun onActivityResumed(activity: Activity) {
                front = activity
                dress()
            }
            override fun onActivityPaused(activity: Activity) {}
            override fun onActivityStopped(activity: Activity) {
                shown--
                float()
            }
            override fun onActivitySaveInstanceState(activity: Activity, state: Bundle) {}
            override fun onActivityDestroyed(activity: Activity) {
                if (front === activity) {
                    front = null
                    Maps.small.value = false
                }
            }
        })
        // Guidance keeps going with the screen off, through a foreground service
        scope.launch {
            Maps.navigator.trip.map { it is Trip.Driving }.distinctUntilChanged().collect { driving ->
                if (driving) guide()
                dress()
            }
        }
        // The pill follows the guidance while another app is on screen
        scope.launch { Maps.navigator.trip.collect { float() } }
    }

    private var shown = 0
    private val bubble by lazy { Bubble(this) }

    private fun float() {
        val trip = Maps.navigator.trip.value as? Trip.Driving
        val settings = Maps.navigator.settings
        if (shown > 0 || trip == null || settings.get(MapsPrefs.away) != "bubble") return bubble.hide()
        bubble.show(distanceText(trip.progress.toNext, settings.get(MapsPrefs.units)))
    }

    private var front: Activity? = null

    private fun guiding() = Maps.navigator.trip.value is Trip.Driving

    private fun window(auto: Boolean) = PictureInPictureParams.Builder().setAspectRatio(Rational(3, 4)).apply {
        if (Build.VERSION.SDK_INT >= 31) setAutoEnterEnabled(auto)
    }.build()

    /** While guiding, the activity shows over the lock screen and shrinks to a window when left, if wanted. */
    private fun dress() {
        val activity = front ?: return
        val driving = guiding()
        if (Build.VERSION.SDK_INT >= 27) activity.setShowWhenLocked(driving && Maps.navigator.settings.get(MapsPrefs.lockScreen))
        if (Build.VERSION.SDK_INT >= 31) runCatching { activity.setPictureInPictureParams(window(driving && Maps.navigator.settings.get(MapsPrefs.away) == "window")) }
    }

    internal fun open(intent: Intent?) {
        val link = intent?.data?.toString() ?: return
        Maps.asked.value = parseGeo(link) ?: return
    }

    private fun guide() {
        // Android refuses a location service without the permission, or started from too far in the background
        if (Maps.navigator.located) runCatching { startForegroundService(Intent(this, NavigationService::class.java)) }
    }
}
