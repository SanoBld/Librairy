package com.sanobld.suite.core

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.sanobld.suite.SuiteContainer
import com.sanobld.suite.data.Prefs

/** What just happened: each kind has its own feel. [Success] and [Error] say how an action ended. */
enum class M3Haptic { Selection, Light, Medium, Heavy, ToggleOn, ToggleOff, Success, Error }

/** The vibration of this platform. Does nothing where there is no motor. */
@Composable
expect fun rememberPlatformHaptics(): (M3Haptic) -> Unit

/** One place for vibration. It follows the "haptic feedback" setting. */
@Composable
fun rememberHaptics(): (M3Haptic) -> Unit {
    val platform = rememberPlatformHaptics()
    return remember(platform) {
        { type: M3Haptic ->
            val settings = SuiteContainer.instanceOrNull?.settings
            if (settings != null && settings.get(Prefs.hapticFeedback)) platform(type)
        }
    }
}
