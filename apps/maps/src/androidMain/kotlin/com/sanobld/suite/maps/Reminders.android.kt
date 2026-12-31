package com.sanobld.suite.maps

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.core.content.ContextCompat
import com.sanobld.suite.AndroidPlatform

private const val CHANNEL = "trips"

/** Kept apart from the settings, so that they can be set again after a restart of the phone. */
private fun kept(context: Context) = context.getSharedPreferences("maps_reminders", Context.MODE_PRIVATE)

actual fun canRemind(): Boolean = true

actual fun setReminders(reminders: List<Reminder>) {
    val context = AndroidPlatform.app
    val alarms = context.getSystemService(AlarmManager::class.java) ?: return
    val store = kept(context)
    for (id in store.all.keys) id.toLongOrNull()?.let { alarms.cancel(alarm(context, it, "", "")) }
    val coming = reminders.filter { it.at > System.currentTimeMillis() }
    store.edit().clear().apply {
        for (r in coming) putString("${r.id}", "${r.at}\n${r.title}\n${r.text}")
    }.apply()
    // Not to the second: no special permission is asked for a holiday
    for (r in coming) alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, r.at, alarm(context, r.id, r.title, r.text))
}

private fun alarm(context: Context, id: Long, title: String, text: String): PendingIntent = PendingIntent.getBroadcast(
    context, id.hashCode(),
    Intent(context, TripReceiver::class.java).setAction("trip").putExtra("id", id).putExtra("title", title).putExtra("text", text),
    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
)

/** Shows the reminder of a trip, and sets the alarms again when the phone restarts. */
class TripReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            val alarms = context.getSystemService(AlarmManager::class.java) ?: return
            for ((key, value) in kept(context).all) {
                val id = key.toLongOrNull() ?: continue
                val (at, title, text) = (value as? String)?.split('\n', limit = 3)?.takeIf { it.size == 3 } ?: continue
                val time = at.toLongOrNull()?.takeIf { it > System.currentTimeMillis() } ?: continue
                alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, alarm(context, id, title, text))
            }
            return
        }
        val notifications = context.getSystemService(NotificationManager::class.java) ?: return
        val title = intent.getStringExtra("title") ?: return
        if (Build.VERSION.SDK_INT >= 26) notifications.createNotificationChannel(NotificationChannel(CHANNEL, title, NotificationManager.IMPORTANCE_DEFAULT))
        val builder = if (Build.VERSION.SDK_INT >= 26) android.app.Notification.Builder(context, CHANNEL) else @Suppress("DEPRECATION") android.app.Notification.Builder(context)
        val open = context.packageManager.getLaunchIntentForPackage(context.packageName)
        builder.setSmallIcon(context.applicationInfo.icon).setContentTitle(title).setContentText(intent.getStringExtra("text")).setAutoCancel(true)
        if (open != null) builder.setContentIntent(PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_IMMUTABLE))
        notifications.notify(intent.getLongExtra("id", 0).hashCode(), builder.build())
    }
}

@Composable
actual fun rememberNotifyAsk(onResult: (Boolean) -> Unit): () -> Unit {
    val result by rememberUpdatedState(onResult)
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { result(it) }
    return {
        if (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(AndroidPlatform.app, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) result(true)
        else ask.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}
