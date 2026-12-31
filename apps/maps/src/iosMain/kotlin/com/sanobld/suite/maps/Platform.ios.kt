@file:OptIn(ExperimentalForeignApi::class)

package com.sanobld.suite.maps

import com.sanobld.suite.maps.nav.LiveLink
import com.sanobld.suite.maps.nav.Chime
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.create
import platform.Foundation.NSData
import platform.AVFAudio.AVAudioPlayer
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryOptionDuckOthers
import platform.AVFAudio.AVAudioSessionCategoryOptionMixWithOthers
import platform.AVFAudio.AVAudioSessionCategoryPlayback
import platform.AVFAudio.AVAudioSessionCategorySoloAmbient
import com.sanobld.suite.core.tx
import com.sanobld.suite.ui.components.M3Overlay
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import com.sanobld.suite.maps.data.LatLon
import com.sanobld.suite.maps.nav.Fix
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.AVFAudio.AVSpeechBoundary
import platform.AVFAudio.AVSpeechSynthesisVoice
import platform.AVFAudio.AVSpeechSynthesizer
import platform.AVFAudio.AVSpeechUtterance
import platform.CoreLocation.CLHeading
import platform.CoreLocation.CLLocation
import platform.CoreLocation.CLLocationManager
import platform.CoreLocation.CLLocationManagerDelegateProtocol
import platform.CoreLocation.kCLAuthorizationStatusAuthorizedAlways
import platform.CoreLocation.kCLAuthorizationStatusAuthorizedWhenInUse
import platform.CoreLocation.kCLAuthorizationStatusNotDetermined
import platform.CoreLocation.kCLLocationAccuracyBestForNavigation
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIApplication
import platform.UIKit.popoverPresentationController
import platform.darwin.NSObject

private fun granted(manager: CLLocationManager) =
    manager.authorizationStatus == kCLAuthorizationStatusAuthorizedWhenInUse || manager.authorizationStatus == kCLAuthorizationStatusAuthorizedAlways

private class Listener : NSObject(), CLLocationManagerDelegateProtocol {
    var onFix: ((Fix) -> Unit)? = null
    var onHeading: ((Double) -> Unit)? = null

    override fun locationManager(manager: CLLocationManager, didUpdateHeading: CLHeading) {
        val h = didUpdateHeading.trueHeading.takeIf { it >= 0 } ?: didUpdateHeading.magneticHeading
        onHeading?.invoke(h)
    }
    var onAnswer: ((Boolean) -> Unit)? = null

    override fun locationManager(manager: CLLocationManager, didUpdateLocations: List<*>) {
        val l = didUpdateLocations.lastOrNull() as? CLLocation ?: return
        val (lat, lon) = l.coordinate.useContents { latitude to longitude }
        onFix?.invoke(
            Fix(LatLon(lat, lon), l.course.takeIf { it >= 0 && l.speed > 1 }, l.speed.coerceAtLeast(0.0), l.horizontalAccuracy.coerceAtLeast(0.0).toFloat()),
        )
    }

    override fun locationManagerDidChangeAuthorization(manager: CLLocationManager) {
        if (manager.authorizationStatus == kCLAuthorizationStatusNotDetermined) return
        onAnswer?.invoke(granted(manager))
        onAnswer = null
    }
}

// One manager for the app. It only keeps a weak link to its delegate, held here.
private object Location {
    val listener = Listener()
    val manager by lazy {
        CLLocationManager().also {
            it.delegate = listener
            it.desiredAccuracy = kCLLocationAccuracyBestForNavigation
        }
    }
}

private class IosPositioner : Positioner {
    override fun allowed() = granted(Location.manager)

    override fun start(precise: Boolean, onFix: (Fix) -> Unit) {
        Location.listener.onFix = onFix
        Location.manager.startUpdatingLocation()
    }

    // Needs "location" in UIBackgroundModes (app.properties): without it iOS closes the app here
    override fun background(on: Boolean) {
        Location.manager.allowsBackgroundLocationUpdates = on
        Location.manager.pausesLocationUpdatesAutomatically = !on
        Location.manager.showsBackgroundLocationIndicator = on
        val session = AVAudioSession.sharedInstance()
        if (on) {
            // The voice and the chime are heard with the screen locked, over the music, which is only turned down
            session.setCategory(AVAudioSessionCategoryPlayback, AVAudioSessionCategoryOptionDuckOthers or AVAudioSessionCategoryOptionMixWithOthers, null)
        } else {
            session.setCategory(AVAudioSessionCategorySoloAmbient, null)
        }
    }

    override fun stop() {
        Location.manager.stopUpdatingLocation()
        Location.listener.onFix = null
    }
}

private class IosSpeaker : Speaker {
    private val voice = AVSpeechSynthesizer()
    private val bell: AVAudioPlayer? by lazy {
        val bytes = Chime.wav()
        val data = bytes.usePinned { NSData.create(bytes = it.addressOf(0), length = bytes.size.toULong()) }
        AVAudioPlayer(data = data, error = null)
    }

    override fun chime() {
        bell?.currentTime = 0.0
        bell?.play()
    }

    override fun speak(text: String, language: String) {
        voice.stopSpeakingAtBoundary(AVSpeechBoundary.AVSpeechBoundaryImmediate)
        val words = AVSpeechUtterance(string = text)
        words.voice = AVSpeechSynthesisVoice.voiceWithLanguage(language)
        voice.speakUtterance(words)
    }

    override fun stop() {
        voice.stopSpeakingAtBoundary(AVSpeechBoundary.AVSpeechBoundaryImmediate)
    }
}

actual fun platformPositioner(): Positioner? = IosPositioner()

actual fun platformCompass(): Compass? = if (CLLocationManager.headingAvailable()) object : Compass {
    override fun start(onHeading: (Double) -> Unit) {
        Location.listener.onHeading = onHeading
        Location.manager.startUpdatingHeading()
    }

    override fun stop() {
        Location.manager.stopUpdatingHeading()
        Location.listener.onHeading = null
    }
} else null

actual fun platformSpeaker(): Speaker? = IosSpeaker()

actual fun keepScreenOn(on: Boolean) {
    UIApplication.sharedApplication.idleTimerDisabled = on
}

@Composable
actual fun rememberLocationAsk(onResult: (Boolean) -> Unit): () -> Unit {
    val latest by rememberUpdatedState(onResult)
    return remember {
        {
            if (Location.manager.authorizationStatus == kCLAuthorizationStatusNotDetermined) {
                Location.listener.onAnswer = { latest(it) }
                Location.manager.requestWhenInUseAuthorization()
            } else {
                latest(granted(Location.manager))
            }
        }
    }
}

actual fun shareText(text: String) {
    var top = UIApplication.sharedApplication.keyWindow?.rootViewController ?: return M3Overlay.copy(text, tx("maps_copied"))
    while (true) top = top.presentedViewController ?: break
    val sheet = UIActivityViewController(listOf(text), null)
    // An iPad shows it as a bubble, which needs a place to come from
    sheet.popoverPresentationController?.run {
        sourceView = top.view
        sourceRect = top.view.bounds
    }
    top.presentViewController(sheet, true, null)
}

actual fun platformLiveLink(): LiveLink? = null

actual fun canBubble() = false

actual fun allowBubble() = false

actual fun canControlMusic() = false

actual fun musicKey(key: Int) {}

actual fun canReadTracks() = false
actual fun askTrackAccess() {}
actual fun nowPlaying(): Track? = null

@Composable
actual fun StatusIcons(overDark: Boolean?) {}

actual fun canReadContacts() = false

actual suspend fun readContacts(): List<Contact> = emptyList()

@Composable
actual fun rememberContactsAsk(onResult: (Boolean) -> Unit): () -> Unit = { onResult(false) }

actual fun canRemind(): Boolean = false
actual fun setReminders(reminders: List<Reminder>) {}
@Composable
actual fun rememberNotifyAsk(onResult: (Boolean) -> Unit): () -> Unit = { onResult(false) }
