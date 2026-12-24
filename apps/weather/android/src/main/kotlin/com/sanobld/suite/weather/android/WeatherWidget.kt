package com.sanobld.suite.weather.android

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import com.sanobld.suite.core.tx
import com.sanobld.suite.weather.Glance
import com.sanobld.suite.weather.Weather
import com.sanobld.suite.weather.currentUnits
import com.sanobld.suite.weather.data.DotGlyphs
import com.sanobld.suite.weather.glance
import com.sanobld.suite.weather.nothingDesign
import kotlinx.coroutines.launch

/** The weather of the first place on the home screen. It follows the design of the app. */
class WeatherWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        val pending = goAsync()
        (context.applicationContext as WeatherApplication).scope.launch {
            try {
                update(context)
                WeatherJob.plan(context)
            } finally {
                pending.finish()
            }
        }
    }

    override fun onDisabled(context: Context) = WeatherJob.plan(context)

    companion object {
        fun ids(context: Context): IntArray =
            AppWidgetManager.getInstance(context)?.getAppWidgetIds(ComponentName(context, WeatherWidget::class.java)) ?: IntArray(0)

        suspend fun update(context: Context) {
            val ids = ids(context)
            if (ids.isEmpty()) return
            val repo = Weather.repository
            val place = repo.places.value.firstOrNull()
            if (place != null) repo.loadSaved(place.id)
            val now = place?.let { p -> repo.states.value[p.id]?.forecast?.let { glance(p, it, repo.now(), currentUnits()) } }
            AppWidgetManager.getInstance(context).updateAppWidget(ids, views(context, now))
        }

        private fun views(context: Context, weather: Glance?): RemoteViews {
            val nothing = nothingDesign()
            val views = RemoteViews(context.packageName, if (nothing) R.layout.widget_nothing else R.layout.widget_material)
            views.setOnClickPendingIntent(R.id.widget_root, WeatherJob.openApp(context))
            val filled = if (weather == null) View.GONE else View.VISIBLE
            views.setViewVisibility(R.id.widget_filled, filled)
            views.setViewVisibility(R.id.widget_empty, if (weather == null) View.VISIBLE else View.GONE)
            if (weather == null) {
                views.setTextViewText(R.id.widget_empty, tx("weather_widget_open"))
                return views
            }
            val ink = ContextCompat.getColor(context, if (nothing) R.color.widget_nothing_ink else R.color.widget_ink)
            val accent = ContextCompat.getColor(context, if (nothing) R.color.widget_nothing_red else R.color.widget_accent)
            views.setTextViewText(R.id.widget_place, weather.place)
            views.setTextViewText(R.id.widget_sky, weather.sky)
            views.setTextViewText(R.id.widget_range, weather.range)
            if (nothing) {
                views.setImageViewBitmap(R.id.widget_icon, glyphPicture(DotGlyphs.of(weather.kind, weather.day), ink))
                views.setImageViewBitmap(R.id.widget_temp_dots, dotted(textPicture(weather.temp, ink), ink, accent))
                views.setContentDescription(R.id.widget_temp_dots, weather.temp)
            } else {
                views.setImageViewBitmap(R.id.widget_icon, skyPicture(weather.kind, weather.day, ink, accent))
                views.setTextViewText(R.id.widget_temp, weather.temp)
            }
            views.setContentDescription(R.id.widget_icon, weather.sky)
            return views
        }
    }
}
