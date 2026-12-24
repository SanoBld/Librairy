package com.sanobld.suite.clock

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.view.View
import android.widget.RemoteViews
import com.sanobld.suite.apps.clock.R
import com.sanobld.suite.clock.model.CityBook
import com.sanobld.suite.clock.model.nextAlarm
import com.sanobld.suite.clock.ui.whenText
import com.sanobld.suite.core.LocaleManager
import com.sanobld.suite.core.tx
import com.sanobld.suite.SuiteContainer
import kotlinx.coroutines.launch

/** The three widgets. The system draws the time itself (TextClock), so they cost no battery. */
internal object ClockWidgets {
    private val ROWS = listOf(
        Triple(R.id.city_row_1, R.id.city_name_1, R.id.city_time_1),
        Triple(R.id.city_row_2, R.id.city_name_2, R.id.city_time_2),
        Triple(R.id.city_row_3, R.id.city_name_3, R.id.city_time_3),
        Triple(R.id.city_row_4, R.id.city_name_4, R.id.city_time_4),
    )

    private fun ids(context: Context, provider: Class<*>) =
        AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, provider))

    fun update(context: Context) {
        val manager = AppWidgetManager.getInstance(context) ?: return
        val digital = ids(context, DigitalWidget::class.java)
        if (digital.isNotEmpty()) {
            val views = RemoteViews(context.packageName, R.layout.widget_digital)
            val next = ClockEngine.data.value.nextAlarm()
            views.setTextViewText(R.id.widget_alarm, next?.let { "⏰ " + whenText(it.ringsAt, ClockTime.now()) }.orEmpty())
            views.setViewVisibility(R.id.widget_alarm, if (next == null) View.GONE else View.VISIBLE)
            views.setOnClickPendingIntent(R.id.widget_root, OpenActivity.pending("world"))
            manager.updateAppWidget(digital, views)
        }
        val analog = ids(context, AnalogWidget::class.java)
        if (analog.isNotEmpty()) {
            val views = RemoteViews(context.packageName, R.layout.widget_analog)
            views.setOnClickPendingIntent(R.id.widget_root, OpenActivity.pending("world"))
            manager.updateAppWidget(analog, views)
        }
        val world = ids(context, WorldWidget::class.java)
        if (world.isEmpty()) return
        SuiteContainer.instance.appScope.launch {
            val book = CityBook.get()
            val cities = ClockEngine.data.value.cities
            val views = RemoteViews(context.packageName, R.layout.widget_world)
            views.setOnClickPendingIntent(R.id.widget_root, OpenActivity.pending("world"))
            views.setTextViewText(R.id.widget_empty, tx("clock_no_city"))
            views.setViewVisibility(R.id.widget_empty, if (cities.isEmpty()) View.VISIBLE else View.GONE)
            ROWS.forEachIndexed { i, (row, name, time) ->
                val saved = cities.getOrNull(i)
                views.setViewVisibility(row, if (saved == null) View.GONE else View.VISIBLE)
                if (saved != null) {
                    views.setTextViewText(name, book.city(saved.id)?.let { book.name(it, LocaleManager.code.value) } ?: saved.zone.substringAfterLast('/').replace('_', ' '))
                    views.setString(time, "setTimeZone", saved.zone)
                }
            }
            manager.updateAppWidget(world, views)
        }
    }
}

abstract class ClockWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = ClockWidgets.update(context)
}

class DigitalWidget : ClockWidget()

class AnalogWidget : ClockWidget()

class WorldWidget : ClockWidget()
