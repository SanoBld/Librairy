package com.sanobld.suite.weather

import com.sanobld.suite.ui.settings.is24Hours
import com.sanobld.suite.ui.settings.rememberIs24Hours
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.sanobld.suite.SuiteContainer
import com.sanobld.suite.core.appDataDirectory
import com.sanobld.suite.data.collectAsState
import com.sanobld.suite.weather.data.OnlineSource
import com.sanobld.suite.weather.data.Place
import com.sanobld.suite.weather.data.Units
import com.sanobld.suite.weather.data.WeatherPrefs
import com.sanobld.suite.weather.data.WeatherRepository
import kotlin.time.Clock

/** The parts of the app that live as long as it does. */
object Weather {
    private var made: WeatherRepository? = null

    /** Made at the first use, after SuiteBootstrap. */
    val repository: WeatherRepository
        get() = made ?: WeatherRepository(SuiteContainer.instance.settings, OnlineSource(), appDataDirectory()) { Clock.System.now().toEpochMilliseconds() }.also { made = it }

    /** The tests put their own. */
    fun install(repository: WeatherRepository) {
        made = repository
    }

    /** Called when a setting that matters in the background changes. Android plans its updates there. */
    var onBackgroundChange: () -> Unit = {}
}

/** Units in the settings, outside of a screen (widget, notification). */
fun currentUnits(): Units {
    val s = SuiteContainer.instance.settings
    return Units(s.get(WeatherPrefs.temp), s.get(WeatherPrefs.wind), s.get(WeatherPrefs.rain), s.get(WeatherPrefs.pressure), s.get(WeatherPrefs.distance), !is24Hours())
}

@Composable
fun rememberUnits(): Units {
    val s = SuiteContainer.instance.settings
    val temp by s.collectAsState(WeatherPrefs.temp)
    val wind by s.collectAsState(WeatherPrefs.wind)
    val rain by s.collectAsState(WeatherPrefs.rain)
    val pressure by s.collectAsState(WeatherPrefs.pressure)
    val distance by s.collectAsState(WeatherPrefs.distance)
    val hour12 = !rememberIs24Hours()
    return remember(temp, wind, rain, pressure, distance, hour12) { Units(temp, wind, rain, pressure, distance, hour12) }
}

/** Answer of the device when asked where it is. */
sealed interface Located {
    class Found(val place: Place) : Located
    data object Denied : Located
    data object Failed : Located
}

/** Asks the permission when needed, then the approximate position. Null on systems without one (computers). */
@Composable
expect fun rememberLocator(onResult: (Located) -> Unit): (() -> Unit)?

/** The position without asking anything: null when the permission was not given. */
expect suspend fun quietPosition(): Place?

/** This system can warn while the app is closed. */
expect val backgroundWarnings: Boolean

/** Asks to show notifications; the answer comes in [onResult]. */
@Composable
expect fun rememberNotificationAsk(onResult: (Boolean) -> Unit): () -> Unit
