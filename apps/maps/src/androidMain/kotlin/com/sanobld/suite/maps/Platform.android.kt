package com.sanobld.suite.maps

import androidx.compose.ui.graphics.asImageBitmap
import android.media.session.PlaybackState
import android.media.session.MediaSessionManager
import android.media.MediaMetadata
import android.content.ComponentName
import android.os.HandlerThread
import android.os.Handler
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import android.provider.ContactsContract
import androidx.core.view.WindowCompat
import androidx.compose.runtime.DisposableEffect
import android.view.KeyEvent
import android.net.Uri
import android.provider.Settings
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.view.Display
import android.view.Surface
import android.content.Intent
import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.AudioFormat
import android.media.AudioTrack
import com.sanobld.suite.maps.nav.Chime
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.core.content.ContextCompat
import androidx.core.location.LocationListenerCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.location.LocationRequestCompat
import com.sanobld.suite.AndroidPlatform
import com.sanobld.suite.maps.data.LatLon
import com.sanobld.suite.maps.nav.Fix
import java.util.Locale

private const val FINE = Manifest.permission.ACCESS_FINE_LOCATION
private const val COARSE = Manifest.permission.ACCESS_COARSE_LOCATION

private fun allowed(permission: String) =
    ContextCompat.checkSelfPermission(AndroidPlatform.app, permission) == PackageManager.PERMISSION_GRANTED

/** The position of Android itself, without Google Play services. */
private class AndroidPositioner : Positioner {
    private val manager get() = AndroidPlatform.app.getSystemService(LocationManager::class.java)
    private var listener: LocationListenerCompat? = null

    override fun allowed() = allowed(FINE) || allowed(COARSE)

    @SuppressLint("MissingPermission")
    override fun start(precise: Boolean, onFix: (Fix) -> Unit) {
        stop()
        val manager = manager ?: return
        // The satellites when they may be used, else the network (approximate position only)
        // Android 12 and later mix satellites, Wi-Fi and motion: steadier between tall buildings
        val provider = if (allowed(FINE) && Build.VERSION.SDK_INT >= 31 && LocationManager.FUSED_PROVIDER in manager.allProviders) LocationManager.FUSED_PROVIDER
        else if (allowed(FINE) && LocationManager.GPS_PROVIDER in manager.allProviders) LocationManager.GPS_PROVIDER
        else LocationManager.NETWORK_PROVIDER.takeIf { it in manager.allProviders } ?: return
        fun tell(l: Location) = onFix(
            Fix(
                LatLon(l.latitude, l.longitude),
                l.bearing.toDouble().takeIf { l.hasBearing() && l.speed > 1 },
                if (l.hasSpeed()) l.speed.toDouble() else 0.0,
                if (l.hasAccuracy()) l.accuracy else 0f,
            ),
        )
        runCatching { manager.getLastKnownLocation(provider) ?: manager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER) }
            .getOrNull()?.takeIf { System.currentTimeMillis() - it.time < 10 * 60_000 }?.let(::tell)
        val next = LocationListenerCompat { tell(it) }
        listener = next
        LocationManagerCompat.requestLocationUpdates(
            manager, provider, LocationRequestCompat.Builder(1_000).setQuality(LocationRequestCompat.QUALITY_HIGH_ACCURACY).build(),
            next, Looper.getMainLooper(),
        )
    }

    @SuppressLint("MissingPermission")
    override fun stop() {
        listener?.let { manager?.let { m -> LocationManagerCompat.removeUpdates(m, it) } }
        listener = null
    }
}

/** Speaks over the music, which is only turned down, and on the car speakers when connected. */
private class AndroidSpeaker : Speaker {
    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK).setAudioAttributes(attributes).build()
    private val audio get() = AndroidPlatform.app.getSystemService(AudioManager::class.java)

    private var ready = false
    private var waiting: Pair<String, String>? = null
    private var engine: TextToSpeech? = null

    /**
     * The speech engine of the phone answers slowly the first time it is asked for its voices: it has its own
     * thread, so that the screen never waits for it.
     */
    private val own = Handler(HandlerThread("voice").apply { start() }.looper)

    override fun speak(text: String, language: String) {
        own.post {
            val tts = engine ?: make()
            if (ready) say(text, language) else waiting = text to language
        }
    }

    override fun warm(language: String) {
        own.post {
            if (engine == null) make()
            if (ready) better(language)
        }
    }

    private fun make(): TextToSpeech = TextToSpeech(AndroidPlatform.app) { status ->
        own.post {
            ready = status == TextToSpeech.SUCCESS
            if (ready) waiting?.let { say(it.first, it.second) }
            waiting = null
        }
    }.also { made ->
        engine = made
        made.setAudioAttributes(attributes)
        made.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) {}
            override fun onDone(id: String?) = release()
            @Deprecated("Deprecated in Java")
            override fun onError(id: String?) = release()
        })
    }

    /** The best voice of the phone that works without a network, rather than the first one. */
    private fun better(language: String) {
        val tts = engine ?: return
        if (bettered == language) return
        bettered = language
        runCatching {
            tts.language = Locale.forLanguageTag(language)
            tts.voices?.filter { it.locale.language == tts.voice?.locale?.language && !it.isNetworkConnectionRequired && TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features }
                ?.filter { it.locale.country == tts.voice?.locale?.country }
                ?.maxByOrNull { it.quality }?.takeIf { it.quality > (tts.voice?.quality ?: 0) }?.let { best -> chosen = best }
        }
    }

    private fun say(text: String, language: String) {
        val tts = engine ?: return
        tts.language = Locale.forLanguageTag(language)
        better(language)
        chosen?.takeIf { it.locale.language == tts.voice?.locale?.language }?.let { tts.voice = it }
        audio?.requestAudioFocus(focus)
        val how = android.os.Bundle().apply { putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, if (quiet) 0.45f else 1f) }
        // A sentence being said is finished: cutting it loses what it was telling
        tts.speak(text, TextToSpeech.QUEUE_ADD, how, "guidance")
    }

    private fun release() {
        if (engine?.isSpeaking == true) return
        audio?.abandonAudioFocusRequest(focus)
    }

    private var quiet = false
    private var bettered = ""
    private var chosen: android.speech.tts.Voice? = null
    override fun soft(on: Boolean) {
        quiet = on
        bell?.setVolume(if (on) 0.4f else 1f)
    }

    private var bell: AudioTrack? = null

    override fun chime() {
        runCatching {
            val track = bell ?: AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
                )
                .setAudioFormat(AudioFormat.Builder().setSampleRate(Chime.RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setBufferSizeInBytes(Chime.samples.size * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
                .also {
                    it.write(Chime.samples, 0, Chime.samples.size)
                    bell = it
                }
            track.stop()
            track.reloadStaticData()
            track.play()
        }
    }

    override fun stop() {
        waiting = null
        own.post {
            engine?.stop()
            release()
        }
    }
}

actual fun platformPositioner(): Positioner? = AndroidPositioner()

actual fun platformCompass(): Compass? {
    val sensors = AndroidPlatform.app.getSystemService(SensorManager::class.java) ?: return null
    val sensor = sensors.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) ?: return null
    return object : Compass {
        private var listener: SensorEventListener? = null
        private val matrix = FloatArray(9)
        private val turned = FloatArray(9)
        private val angles = FloatArray(3)

        override fun start(onHeading: (Double) -> Unit) {
            stop()
            val next = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    SensorManager.getRotationMatrixFromVector(matrix, event.values)
                    // The screen may be turned, and a phone in a holder stands upright: then its back points ahead
                    val rotation = AndroidPlatform.app.getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation
                    val upright = kotlin.math.abs(matrix[7]) > 0.75f
                    val (x, y) = when {
                        upright -> SensorManager.AXIS_X to SensorManager.AXIS_Z
                        rotation == Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
                        rotation == Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
                        rotation == Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
                        else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
                    }
                    SensorManager.remapCoordinateSystem(matrix, x, y, turned)
                    SensorManager.getOrientation(turned, angles)
                    onHeading((Math.toDegrees(angles[0].toDouble()) + 360) % 360)
                }

                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
            }
            listener = next
            sensors.registerListener(next, sensor, SensorManager.SENSOR_DELAY_UI)
        }

        override fun stop() {
            listener?.let(sensors::unregisterListener)
            listener = null
        }
    }
}

actual fun platformSpeaker(): Speaker? = AndroidSpeaker()

actual fun keepScreenOn(on: Boolean) {
    val window = AndroidPlatform.activity?.window ?: return
    if (on) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
}

@Composable
actual fun rememberLocationAsk(onResult: (Boolean) -> Unit): () -> Unit {
    val latest by rememberUpdatedState(onResult)
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { answers -> latest(answers.values.any { it }) }
    return { if (allowed(FINE)) latest(true) else ask.launch(arrayOf(FINE, COARSE)) }
}

actual fun shareText(text: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    AndroidPlatform.app.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

actual fun canBubble() = true

actual fun allowBubble(): Boolean {
    val app = AndroidPlatform.app
    if (Settings.canDrawOverlays(app)) return true
    runCatching {
        app.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + app.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
    return false
}

actual fun canControlMusic() = true

actual fun musicKey(key: Int) {
    val code = when (key) {
        0 -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
        2 -> KeyEvent.KEYCODE_MEDIA_NEXT
        else -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
    }
    val audio = AndroidPlatform.app.getSystemService(AudioManager::class.java) ?: return
    audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
    audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
}

actual fun canReadTracks(): Boolean {
    val app = AndroidPlatform.app
    return Settings.Secure.getString(app.contentResolver, "enabled_notification_listeners")?.contains(app.packageName + "/") == true
}

actual fun askTrackAccess() {
    runCatching { AndroidPlatform.app.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

/** Only the title and the cover of the player are read: no notification is. */
actual fun nowPlaying(): Track? = runCatching {
    val app = AndroidPlatform.app
    val players = app.getSystemService(MediaSessionManager::class.java)
        .getActiveSessions(ComponentName(app.packageName, "com.sanobld.suite.maps.android.MusicListener"))
    val player = players.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: players.firstOrNull() ?: return null
    val told = player.metadata ?: return null
    val title = told.getString(MediaMetadata.METADATA_KEY_TITLE) ?: return null
    val cover = told.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: told.getBitmap(MediaMetadata.METADATA_KEY_ART)
        ?: told.description.iconBitmap
    Track(title, player.playbackState?.state == PlaybackState.STATE_PLAYING, cover?.asImageBitmap())
}.getOrNull()

@Composable
actual fun StatusIcons(overDark: Boolean?) {
    val window = AndroidPlatform.activity?.window ?: return
    DisposableEffect(overDark) {
        val bars = WindowCompat.getInsetsController(window, window.decorView)
        val before = bars.isAppearanceLightStatusBars
        if (overDark != null) bars.isAppearanceLightStatusBars = !overDark
        onDispose { bars.isAppearanceLightStatusBars = before }
    }
}

actual fun canReadContacts() = true

actual suspend fun readContacts(): List<Contact> = withContext(Dispatchers.IO) {
    if (!allowed(Manifest.permission.READ_CONTACTS)) return@withContext emptyList()
    val found = mutableListOf<Contact>()
    val address = ContactsContract.CommonDataKinds.StructuredPostal.CONTENT_URI
    AndroidPlatform.app.contentResolver.query(
        address,
        arrayOf(ContactsContract.CommonDataKinds.StructuredPostal.DISPLAY_NAME, ContactsContract.CommonDataKinds.StructuredPostal.FORMATTED_ADDRESS),
        null, null, null,
    )?.use { rows ->
        while (rows.moveToNext() && found.size < 200) {
            val name = rows.getString(0)?.trim().orEmpty()
            val where = rows.getString(1)?.replace('\n', ' ')?.trim().orEmpty()
            if (name.isNotEmpty() && where.isNotEmpty()) found += Contact(name, where)
        }
    }
    found
}

@Composable
actual fun rememberContactsAsk(onResult: (Boolean) -> Unit): () -> Unit {
    val latest by rememberUpdatedState(onResult)
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { latest(it) }
    return { if (allowed(Manifest.permission.READ_CONTACTS)) latest(true) else ask.launch(Manifest.permission.READ_CONTACTS) }
}
