package com.sanobld.suite.maps

import com.sanobld.suite.maps.nav.LiveLink
import com.sanobld.suite.core.tx
import com.sanobld.suite.ui.components.M3Overlay
import androidx.compose.runtime.Composable

// Computers give no position here: the app plans trips and shows them.
actual fun platformPositioner(): Positioner? = null
actual fun platformCompass(): Compass? = null

actual fun platformSpeaker(): Speaker? = null

actual fun keepScreenOn(on: Boolean) {}

@Composable
actual fun rememberLocationAsk(onResult: (Boolean) -> Unit): () -> Unit = { onResult(false) }

actual fun shareText(text: String) = M3Overlay.copy(text, tx("maps_copied"))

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
