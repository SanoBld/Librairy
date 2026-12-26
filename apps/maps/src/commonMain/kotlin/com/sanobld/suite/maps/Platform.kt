package com.sanobld.suite.maps

import com.sanobld.suite.maps.nav.LiveLink
import androidx.compose.runtime.Composable
import com.sanobld.suite.maps.nav.Fix

/** The position of the device. Null on computers, which have none here. */
interface Positioner {
    fun allowed(): Boolean
    /** [precise] uses the satellites. A new call replaces the previous one. */
    fun start(precise: Boolean, onFix: (Fix) -> Unit)
    fun stop()
}

/** The voice of the system. */
interface Speaker {
    fun speak(text: String, language: String)
    fun stop()
    /** The soft sound of an alert, see [com.sanobld.suite.maps.nav.Chime]. */
    fun chime() {}
}

/** Where the top of the phone points, in degrees from the north. */
interface Compass {
    fun start(onHeading: (Double) -> Unit)
    fun stop()
}

expect fun platformPositioner(): Positioner?
/** Null where there is none. */
expect fun platformCompass(): Compass?
expect fun platformSpeaker(): Speaker?

/** The trip followed live from a web page; null where the system cannot hold such a link. */
expect fun platformLiveLink(): LiveLink?

/** Whether a pill can float over other apps on this system. */
expect fun canBubble(): Boolean

/** True when it is allowed already; otherwise opens the place where the person allows it. */
expect fun allowBubble(): Boolean

/** Keeps the screen on while guiding. */
expect fun keepScreenOn(on: Boolean)

/** Asks the permission to use the position; the answer comes in [onResult]. */
@Composable
expect fun rememberLocationAsk(onResult: (Boolean) -> Unit): () -> Unit

/** Gives [text] to another app (share sheet), or copies it where there is none. */
expect fun shareText(text: String)
