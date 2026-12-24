package com.sanobld.suite.maps.android.car

import android.Manifest
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.res.Configuration
import androidx.car.app.CarAppService
import androidx.car.app.Screen
import androidx.car.app.ScreenManager
import androidx.car.app.Session
import androidx.car.app.navigation.NavigationManager
import androidx.car.app.navigation.NavigationManagerCallback
import androidx.car.app.validation.HostValidator
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.sanobld.suite.maps.Maps
import com.sanobld.suite.maps.data.Poi
import com.sanobld.suite.maps.nav.Trip
import com.sanobld.suite.maps.parseGeo
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/** The door Android Auto knocks on. */
class MapsCarService : CarAppService() {
    override fun createHostValidator(): HostValidator =
        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) HostValidator.ALLOW_ALL_HOSTS_VALIDATOR
        // Android Auto and the other hosts Google lists
        else HostValidator.Builder(applicationContext).addAllowedHosts(androidx.car.app.R.array.hosts_allowlist_sample).build()

    override fun onCreateSession(): Session = MapsSession()
}

/** One connection to a car. The trip itself lives in [Maps.navigator], shared with the phone. */
class MapsSession : Session(), DefaultLifecycleObserver {
    private var map: CarMap? = null
    private var guiding = false
    private var autoDrive = false

    init {
        lifecycle.addObserver(this)
    }

    override fun onCreateScreen(intent: Intent): Screen {
        val navigator = Maps.navigator
        val carMap = CarMap(carContext, lifecycle).also { map = it }
        val screen = MapScreen(carContext, carMap)
        val manager = carContext.getCarService(NavigationManager::class.java)
        manager.setNavigationManagerCallback(object : NavigationManagerCallback {
            override fun onStopNavigation() {
                guiding = false
                navigator.stop()
            }

            /** Asked by Google's tests: drive along the route without moving. */
            override fun onAutoDriveEnabled() {
                autoDrive = true
                if (navigator.trip.value is Trip.Driving) navigator.simulate()
            }
        })
        lifecycleScope.launch {
            combine(navigator.trip, navigator.position) { trip, _ -> trip }.collect { trip ->
                if (trip is Trip.Driving) {
                    if (!guiding) {
                        guiding = true
                        manager.navigationStarted()
                        if (autoDrive) navigator.simulate()
                    }
                    manager.updateTrip(carTrip(carContext, trip))
                } else if (guiding) {
                    guiding = false
                    manager.navigationEnded()
                }
                screen.update(trip)
                carMap.redraw()
            }
        }
        navigator.listen()
        if (!navigator.located) {
            carContext.requestPermissions(listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) { granted, _ ->
                if (granted.isNotEmpty()) navigator.restart()
            }
        }
        handle(intent)
        return screen
    }

    override fun onNewIntent(intent: Intent) = handle(intent)

    /** "Take me to..." from the assistant or another app. */
    private fun handle(intent: Intent) {
        val asked = intent.data?.toString()?.let(::parseGeo) ?: return
        val screens = carContext.getCarService(ScreenManager::class.java)
        screens.popToRoot()
        val point = asked.point
        if (point != null) {
            Maps.navigator.plan(Poi(asked.query.ifEmpty { "${point.lat}, ${point.lon}" }, "", point))
            screens.push(RoutesScreen(carContext))
        } else {
            screens.push(SearchScreen(carContext, asked.query))
        }
    }

    override fun onCarConfigurationChanged(configuration: Configuration) {
        map?.redraw()
    }

    override fun onDestroy(owner: LifecycleOwner) {
        if (map != null) Maps.navigator.release()
        map = null
    }
}

