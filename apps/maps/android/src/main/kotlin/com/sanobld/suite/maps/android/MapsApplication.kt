package com.sanobld.suite.maps.android

import android.app.Activity
import android.app.Application
import android.content.Intent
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
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityCreated(activity: Activity, state: Bundle?) {
                if (state == null) open(activity.intent)
                (activity as? ComponentActivity)?.addOnNewIntentListener { open(it) }
                // The service needs the app on screen to start; a trip begun from the car gets it now
                if (Maps.navigator.trip.value is Trip.Driving) guide()
            }

            override fun onActivityStarted(activity: Activity) {}
            override fun onActivityResumed(activity: Activity) {}
            override fun onActivityPaused(activity: Activity) {}
            override fun onActivityStopped(activity: Activity) {}
            override fun onActivitySaveInstanceState(activity: Activity, state: Bundle) {}
            override fun onActivityDestroyed(activity: Activity) {}
        })
        // Guidance keeps going with the screen off, through a foreground service
        scope.launch {
            Maps.navigator.trip.map { it is Trip.Driving }.distinctUntilChanged().collect { driving -> if (driving) guide() }
        }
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
