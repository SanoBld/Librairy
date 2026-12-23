package com.sanobld.suite

import android.app.Application
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.sanobld.suite.core.AppVisibility

/** Base of the Application class of every app: starts the common base before any screen, widget or alarm. */
abstract class SuiteApplication(private val suiteApp: SuiteApp) : Application() {
    override fun onCreate() {
        super.onCreate()
        AndroidPlatform.app = this
        SuiteBootstrap.start(suiteApp)
    }
}

/** The one activity of every app. */
class SuiteActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        AndroidPlatform.activity = this
        setContent { SuiteRoot() }
    }

    override fun onStart() {
        super.onStart()
        AppVisibility.set(true)
    }

    override fun onStop() {
        AppVisibility.set(false)
        super.onStop()
    }

    override fun onDestroy() {
        if (AndroidPlatform.activity === this) AndroidPlatform.activity = null
        super.onDestroy()
    }
}
