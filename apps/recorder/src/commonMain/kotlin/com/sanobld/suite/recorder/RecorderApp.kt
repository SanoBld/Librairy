package com.sanobld.suite.recorder

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Mic
import com.sanobld.suite.SuiteApp
import com.sanobld.suite.SuiteTab
import com.sanobld.suite.recorder.resources.Res
import com.sanobld.suite.core.SUITE_VERSION
import com.sanobld.suite.core.tx
import com.sanobld.suite.data.BackupSpec
import com.sanobld.suite.recorder.audio.RecStatus
import com.sanobld.suite.recorder.ui.LibraryTab
import com.sanobld.suite.recorder.ui.RecordTab
import com.sanobld.suite.recorder.ui.RecorderSettingsPage

/** What this app gives to the common base (see SuiteApp). */
val RecorderApp = SuiteApp(
    id = "recorder",
    name = { tx("recorder_app") },
    version = SUITE_VERSION,
    tabs = listOf(
        SuiteTab("record", Icons.Outlined.Mic, Icons.Rounded.Mic, { tx("recorder_tab_record") }) { RecordTab() },
        SuiteTab("library", Icons.Outlined.LibraryMusic, Icons.Rounded.LibraryMusic, { tx("recorder_tab_library") }) { LibraryTab() },
    ),
    settingsPages = listOf(RecorderSettingsPage),
    // The recordings and their texts. The speech models are downloaded again, not saved.
    backup = BackupSpec(folders = listOf("recordings"), busy = { RecorderServices.instance.engine.status.value != RecStatus.Idle }),
    credits = listOf("whisper.cpp" to "https://github.com/ggml-org/whisper.cpp"),
    strings = { code -> Res.readBytes("files/strings/$code.json") },
)
