package com.sanobld.suite.weather.android

import com.sanobld.suite.SuiteApplication
import com.sanobld.suite.core.AppVisibility
import com.sanobld.suite.weather.Weather
import com.sanobld.suite.weather.WeatherApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

class WeatherApplication : SuiteApplication(WeatherApp) {
    internal val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onCreate() {
        super.onCreate()
        Weather.onBackgroundChange = { WeatherJob.plan(this) }
        WeatherJob.plan(this)
        // Leaving the app: the widget shows the place, the units and the design chosen a moment ago
        scope.launch {
            AppVisibility.visible.drop(1).collect { visible ->
                if (!visible) {
                    WeatherWidget.update(this@WeatherApplication)
                    WeatherJob.plan(this@WeatherApplication)
                }
            }
        }
    }
}
