package com.sanobld.suite.clock

import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.sanobld.suite.SuiteContainer
import com.sanobld.suite.SuiteRoot
import com.sanobld.suite.core.AppVisibility
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** The ring screen over the lock screen. It closes as soon as nothing rings, so nothing else is reachable. */
class RingActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (ClockEngine.ringing.value.isEmpty()) {
            finish()
            return
        }
        enableEdgeToEdge()
        setContent { SuiteRoot() }
        lifecycleScope.launch {
            ClockEngine.ringing.first { it.isEmpty() }
            finishAndRemoveTask()
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val volume = event.keyCode == KeyEvent.KEYCODE_VOLUME_UP || event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN
        val ringing = ClockEngine.ringing.value.firstOrNull()
        val choice = SuiteContainer.instance.settings.get(ClockPrefs.volumeButtons)
        if (!volume || ringing == null || choice == "volume") return super.dispatchKeyEvent(event)
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            if (choice == "stop") ClockEngine.stop(ringing) else ClockEngine.snooze(ringing)
        }
        return true
    }

    override fun onStart() {
        super.onStart()
        AppVisibility.set(true)
    }

    override fun onStop() {
        AppVisibility.set(false)
        super.onStop()
    }
}
