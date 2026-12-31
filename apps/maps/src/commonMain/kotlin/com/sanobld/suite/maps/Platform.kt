package com.sanobld.suite.maps

import androidx.compose.ui.graphics.ImageBitmap
import com.sanobld.suite.maps.nav.LiveLink
import androidx.compose.runtime.Composable
import com.sanobld.suite.maps.nav.Fix

/** The position of the device. Null on computers, which have none here. */
interface Positioner {
    fun allowed(): Boolean
    /** [precise] uses the satellites. A new call replaces the previous one. */
    fun start(precise: Boolean, onFix: (Fix) -> Unit)
    fun stop()
    /** True while guiding: positions must go on with the screen locked. */
    fun background(on: Boolean) {}
}

/** The voice of the system. */
interface Speaker {
    fun speak(text: String, language: String)
    /** Gets the voice ready before the first sentence. */
    fun warm(language: String) {}
    fun stop()
    /** The soft sound of an alert, see [com.sanobld.suite.maps.nav.Chime]. */
    fun chime() {}
    /** A quieter voice and sound, for those the usual one bothers. */
    fun soft(on: Boolean) {}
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

/** Whether the music of the phone can be driven from here. */
expect fun canControlMusic(): Boolean

/** 0 previous, 1 play or pause, 2 next: the same keys as on a headset. */
expect fun musicKey(key: Int)

/** What the phone is playing. */
data class Track(val title: String, val playing: Boolean, /** The cover of the album, if the player gives it. */ val art: ImageBitmap? = null)

/** Reading it is allowed by the person, in the settings of the phone ("notification access"). */
expect fun canReadTracks(): Boolean
expect fun askTrackAccess()
expect fun nowPlaying(): Track?

/** Dark or light icons for the clock and the battery over the map; null gives them back to the theme. */
@Composable
expect fun StatusIcons(overDark: Boolean?)

/** A person of the phone with a postal address. */
data class Contact(val name: String, val address: String)

expect fun canReadContacts(): Boolean

/** The contacts with an address, empty without the permission. */
expect suspend fun readContacts(): List<Contact>

/** Asks for the contacts; the answer says whether they may be read. */
@Composable
expect fun rememberContactsAsk(onResult: (Boolean) -> Unit): () -> Unit

/** True when it is allowed already; otherwise opens the place where the person allows it. */
expect fun allowBubble(): Boolean

/** Keeps the screen on while guiding. */
expect fun keepScreenOn(on: Boolean)

/** Asks the permission to use the position; the answer comes in [onResult]. */
@Composable
expect fun rememberLocationAsk(onResult: (Boolean) -> Unit): () -> Unit

/** Gives [text] to another app (share sheet), or copies it where there is none. */
expect fun shareText(text: String)

/** Whether a reminder can be shown on a chosen day here. */
expect fun canRemind(): Boolean

/** A notification to show at [at], in milliseconds since 1970. */
data class Reminder(val id: Long, val at: Long, val title: String, val text: String)

/** Replaces all the reminders asked before. */
expect fun setReminders(reminders: List<Reminder>)

/** Asks to show notifications; the answer comes in [onResult]. */
@Composable
expect fun rememberNotifyAsk(onResult: (Boolean) -> Unit): () -> Unit
