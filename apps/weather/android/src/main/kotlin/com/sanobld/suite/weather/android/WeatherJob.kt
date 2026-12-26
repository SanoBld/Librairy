package com.sanobld.suite.weather.android

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.sanobld.suite.SuiteActivity
import com.sanobld.suite.SuiteContainer
import com.sanobld.suite.core.tx
import com.sanobld.suite.weather.Weather
import com.sanobld.suite.weather.currentUnits
import com.sanobld.suite.weather.data.WeatherPrefs
import com.sanobld.suite.weather.newNotices
import com.sanobld.suite.weather.wantsNotices
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** About once an hour, when there is a network: new forecast, widgets, warnings. Only if one of them is used. */
class WeatherJob : JobService() {
    private var running: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        running = (application as WeatherApplication).scope.launch {
            try {
                val repo = Weather.repository
                val place = repo.places.value.firstOrNull()
                if (place != null) {
                    repo.refresh(place.id)
                    notify(this@WeatherJob)
                }
                WeatherWidget.update(this@WeatherJob)
            } finally {
                jobFinished(params, false)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        running?.cancel()
        return false
    }

    companion object {
        private const val ID = 1
        private const val PERIOD_MS = 60 * 60_000L

        fun plan(context: Context) {
            val scheduler = context.getSystemService(JobScheduler::class.java) ?: return
            if (!wantsNotices() && WeatherWidget.ids(context).isEmpty()) {
                scheduler.cancel(ID)
                return
            }
            // Planning again would start the hour over
            if (scheduler.getPendingJob(ID) != null) return
            scheduler.schedule(
                JobInfo.Builder(ID, ComponentName(context, WeatherJob::class.java))
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPeriodic(PERIOD_MS)
                    .setPersisted(true)
                    .build(),
            )
        }

        fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
            context, 0, Intent(context, SuiteActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        @SuppressLint("MissingPermission") // Checked first
        private fun notify(context: Context) {
            val repo = Weather.repository
            val place = repo.places.value.firstOrNull() ?: return
            val forecast = repo.states.value[place.id]?.forecast ?: return
            if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            val settings = SuiteContainer.instance.settings
            val (notices, told) = newNotices(
                place, forecast, repo.now(), currentUnits(), settings.get(WeatherPrefs.notified),
                alerts = settings.get(WeatherPrefs.notifyAlerts), rain = settings.get(WeatherPrefs.notifyRain),
                morning = settings.get(WeatherPrefs.notifyMorning),
            )
            for (n in notices) {
                val channel = if (n.morning) "morning" else if (n.rain) "rain" else "alerts"
                val name = if (n.morning) "weather_notify_morning" else if (n.rain) "weather_notify_rain" else "weather_notify_alerts"
                manager.createNotificationChannel(
                    NotificationChannel(
                        channel, tx(name),
                        if (n.rain || n.morning) NotificationManager.IMPORTANCE_DEFAULT else NotificationManager.IMPORTANCE_HIGH,
                    ),
                )
                manager.notify(
                    n.key, 0,
                    NotificationCompat.Builder(context, channel)
                        .setSmallIcon(R.drawable.ic_launcher_monochrome)
                        .setContentTitle(n.title)
                        .setContentText(n.text)
                        .setStyle(NotificationCompat.BigTextStyle().bigText(n.text))
                        .setContentIntent(openApp(context))
                        .setAutoCancel(true)
                        .build(),
                )
            }
            settings.put(WeatherPrefs.notified, told)
        }
    }
}
