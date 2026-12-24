package com.sanobld.suite.weather

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.os.CancellationSignal
import com.sanobld.suite.AndroidPlatform
import com.sanobld.suite.core.IoDispatcher
import com.sanobld.suite.core.LocaleManager
import com.sanobld.suite.weather.data.Place
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import java.util.TimeZone
import kotlin.coroutines.resume

private const val COARSE = Manifest.permission.ACCESS_COARSE_LOCATION

private fun allowed(permission: String) =
    ContextCompat.checkSelfPermission(AndroidPlatform.app, permission) == PackageManager.PERMISSION_GRANTED

@Composable
actual fun rememberLocator(onResult: (Located) -> Unit): (() -> Unit)? {
    val scope = rememberCoroutineScope()
    val latest by rememberUpdatedState(onResult)
    fun locate() {
        scope.launch { latest(quietPosition()?.let { Located.Found(it) } ?: Located.Failed) }
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) locate() else latest(Located.Denied)
    }
    return { if (allowed(COARSE)) locate() else ask.launch(COARSE) }
}

/** The position known by the system, without Google Play services: works on every Android phone. */
actual suspend fun quietPosition(): Place? {
    if (!allowed(COARSE)) return null
    val at = withTimeoutOrNull(20_000) { position() } ?: return null
    val address = withContext(IoDispatcher) {
        // Not every phone has a service that names a position. The forecast does not need it.
        runCatching {
            @Suppress("DEPRECATION")
            Geocoder(AndroidPlatform.app, Locale.forLanguageTag(LocaleManager.code.value)).getFromLocation(at.latitude, at.longitude, 1)?.firstOrNull()
        }.getOrNull()
    }
    return Place(
        id = Place.HERE,
        name = address?.let { it.locality ?: it.subAdminArea ?: it.adminArea }.orEmpty(),
        region = address?.adminArea.orEmpty(), country = address?.countryName.orEmpty(), countryCode = address?.countryCode.orEmpty(),
        lat = at.latitude, lon = at.longitude, timezone = TimeZone.getDefault().id,
        areas = listOfNotNull(address?.adminArea, address?.subAdminArea, address?.locality).distinct(),
    )
}

@SuppressLint("MissingPermission")
private suspend fun position(): Location? {
    val manager = AndroidPlatform.app.getSystemService(LocationManager::class.java) ?: return null
    val providers = buildList {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(LocationManager.FUSED_PROVIDER)
        add(LocationManager.NETWORK_PROVIDER)
        if (allowed(Manifest.permission.ACCESS_FINE_LOCATION)) add(LocationManager.GPS_PROVIDER)
    }.filter { runCatching { manager.isProviderEnabled(it) }.getOrDefault(false) }
    // A position of less than half an hour is enough for the weather, and costs no battery
    val known = providers.mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }.maxByOrNull { it.time }
    if (known != null && System.currentTimeMillis() - known.time < 30 * 60_000) return known
    val provider = providers.firstOrNull() ?: return known
    val fresh = suspendCancellableCoroutine<Location?> { next ->
        val signal = CancellationSignal()
        next.invokeOnCancellation { signal.cancel() }
        LocationManagerCompat.getCurrentLocation(manager, provider, signal, ContextCompat.getMainExecutor(AndroidPlatform.app)) { if (next.isActive) next.resume(it) }
    }
    return fresh ?: known
}

actual val backgroundWarnings: Boolean = true

@Composable
actual fun rememberNotificationAsk(onResult: (Boolean) -> Unit): () -> Unit {
    val latest by rememberUpdatedState(onResult)
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { latest(it) }
    return {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || allowed(Manifest.permission.POST_NOTIFICATIONS)) latest(true)
        else ask.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}
