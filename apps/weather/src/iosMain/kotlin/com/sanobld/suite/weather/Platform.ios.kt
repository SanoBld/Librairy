@file:OptIn(ExperimentalForeignApi::class)

package com.sanobld.suite.weather

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import com.sanobld.suite.weather.data.Place
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import platform.CoreLocation.CLAuthorizationStatus
import platform.CoreLocation.CLGeocoder
import platform.CoreLocation.CLLocation
import platform.CoreLocation.CLLocationManager
import platform.CoreLocation.CLLocationManagerDelegateProtocol
import platform.CoreLocation.CLPlacemark
import platform.CoreLocation.kCLAuthorizationStatusAuthorizedAlways
import platform.CoreLocation.kCLAuthorizationStatusAuthorizedWhenInUse
import platform.CoreLocation.kCLAuthorizationStatusNotDetermined
import platform.CoreLocation.kCLLocationAccuracyKilometer
import platform.Foundation.NSError
import platform.Foundation.NSTimeZone
import platform.Foundation.localTimeZone
import platform.darwin.NSObject
import kotlin.coroutines.resume

private fun granted(s: CLAuthorizationStatus) = s == kCLAuthorizationStatusAuthorizedWhenInUse || s == kCLAuthorizationStatusAuthorizedAlways

private class Listener(private val done: (CLLocation?) -> Unit, private val status: (CLAuthorizationStatus) -> Unit) : NSObject(), CLLocationManagerDelegateProtocol {
    override fun locationManager(manager: CLLocationManager, didUpdateLocations: List<*>) = done(didUpdateLocations.lastOrNull() as? CLLocation)

    override fun locationManager(manager: CLLocationManager, didFailWithError: NSError) = done(null)

    override fun locationManagerDidChangeAuthorization(manager: CLLocationManager) = status(manager.authorizationStatus)
}

// The manager only keeps a weak link to its delegate: both are held here while a question is open.
private val open = mutableSetOf<Any>()

/** Waits for the answer of the person when the question was never asked. */
private suspend fun permission(): Boolean = suspendCancellableCoroutine { next ->
    val manager = CLLocationManager()
    if (manager.authorizationStatus != kCLAuthorizationStatusNotDetermined) {
        next.resume(granted(manager.authorizationStatus))
        return@suspendCancellableCoroutine
    }
    var listener: Listener? = null
    listener = Listener({}, { s ->
        if (s != kCLAuthorizationStatusNotDetermined && next.isActive) {
            open.remove(manager)
            listener?.let { open.remove(it) }
            next.resume(granted(s))
        }
    })
    open.add(manager)
    open.add(listener)
    manager.delegate = listener
    manager.requestWhenInUseAuthorization()
}

private suspend fun position(): CLLocation? = withTimeoutOrNull(20_000) {
    suspendCancellableCoroutine { next ->
        val manager = CLLocationManager()
        var listener: Listener? = null
        fun end(at: CLLocation?) {
            open.remove(manager)
            listener?.let { open.remove(it) }
            if (next.isActive) next.resume(at)
        }
        listener = Listener(::end) {}
        open.add(manager)
        open.add(listener)
        manager.delegate = listener
        manager.desiredAccuracy = kCLLocationAccuracyKilometer
        manager.requestLocation()
        next.invokeOnCancellation {
            open.remove(manager)
            open.remove(listener)
        }
    }
}

private suspend fun placemark(at: CLLocation): CLPlacemark? = withTimeoutOrNull(10_000) {
    suspendCancellableCoroutine { next ->
        CLGeocoder().reverseGeocodeLocation(at) { marks, _ -> if (next.isActive) next.resume(marks?.firstOrNull() as? CLPlacemark) }
    }
}

@Composable
actual fun rememberLocator(onResult: (Located) -> Unit): (() -> Unit)? {
    val scope = rememberCoroutineScope()
    val latest by rememberUpdatedState(onResult)
    return {
        scope.launch {
            latest(if (!permission()) Located.Denied else quietPosition()?.let { Located.Found(it) } ?: Located.Failed)
        }
    }
}

actual suspend fun quietPosition(): Place? = withContext(Dispatchers.Main) {
    if (!granted(CLLocationManager().authorizationStatus)) return@withContext null
    val at = position() ?: return@withContext null
    val mark = placemark(at)
    val (lat, lon) = at.coordinate.useContents { latitude to longitude }
    Place(
        id = Place.HERE, name = mark?.locality ?: mark?.administrativeArea.orEmpty(),
        region = mark?.administrativeArea.orEmpty(), country = mark?.country.orEmpty(), countryCode = mark?.ISOcountryCode.orEmpty(),
        lat = lat, lon = lon, timezone = NSTimeZone.localTimeZone.name,
        areas = listOfNotNull(mark?.administrativeArea, mark?.subAdministrativeArea, mark?.locality).distinct(),
    )
}

actual val backgroundWarnings: Boolean = false

@Composable
actual fun rememberNotificationAsk(onResult: (Boolean) -> Unit): () -> Unit = {}
