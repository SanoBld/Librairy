package com.sanobld.suite.clock.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.RadioButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.sanobld.suite.SuiteContainer
import com.sanobld.suite.clock.ClockEngine
import com.sanobld.suite.clock.ClockPrefs
import com.sanobld.suite.clock.LoopPlayer
import com.sanobld.suite.clock.importedSoundTypes
import com.sanobld.suite.clock.sound.SoundChoice
import com.sanobld.suite.clock.sound.Sounds
import com.sanobld.suite.core.rememberFilePicker
import com.sanobld.suite.core.tx
import com.sanobld.suite.data.collectAsState
import com.sanobld.suite.ui.components.M3Overlay
import com.sanobld.suite.ui.navigation.NavController
import com.sanobld.suite.ui.settings.SettingActionRow
import com.sanobld.suite.ui.settings.SettingTile
import com.sanobld.suite.ui.settings.SettingsPageFrame
import com.sanobld.suite.ui.settings.SettingsSection

/** List of sounds. A tap plays the sound and picks it. */
@Composable
fun SoundPage(nav: NavController, current: String, allowDefault: Boolean, onPick: (String) -> Unit) {
    val settings = SuiteContainer.instance.settings
    val importedRaw by settings.collectAsState(ClockPrefs.sounds)
    val imported = remember(importedRaw) { Sounds.imported(settings) }
    val system = remember { ClockEngine.platform.systemSounds() }
    var picked by rememberSaveable { mutableStateOf(current) }
    fun pick(id: String) {
        picked = id
        onPick(id)
        ClockEngine.preview(id.ifEmpty { settings.get(ClockPrefs.alarmSound) })
    }
    val chooser = rememberFilePicker { name, bytes ->
        val added = Sounds.import(settings, name, bytes)
        if (added == null) M3Overlay.toast(tx("clock_sound_failed"))
        // The file is tried before it is trusted
        else if (LoopPlayer().run { start(Sounds.source(added.id)!!, 0f, false).also { stop() } }) pick(added.id)
        else {
            Sounds.delete(settings, added.id)
            M3Overlay.toast(tx("clock_sound_types", mapOf("types" to importedSoundTypes)))
        }
    }
    DisposableEffect(Unit) { onDispose { ClockEngine.stopPreview() } }

    SettingsPageFrame(nav, tx("clock_sound")) {
        SettingsSection(tx("clock_sound_mine"), footer = tx("clock_sound_types", mapOf("types" to importedSoundTypes))) {
            for (c in imported) row {
                SoundRow(c, picked == c.id, { pick(c.id) }) {
                    if (picked == c.id) pick(if (allowDefault) "" else "tone:dawn")
                    ClockEngine.stopPreview()
                    Sounds.delete(settings, c.id)
                }
            }
            row { SettingActionRow(Icons.Rounded.UploadFile, tx("clock_sound_import"), onClick = chooser) }
        }
        SettingsSection(tx("clock_sound_app")) {
            if (allowDefault) row { SoundRow(SoundChoice("", tx("clock_sound_default")), picked == "", { pick("") }) }
            for (c in Sounds.tones()) row { SoundRow(c, picked == c.id, { pick(c.id) }) }
            row { SoundRow(SoundChoice(Sounds.SILENT, tx("clock_sound_silent")), picked == Sounds.SILENT, { pick(Sounds.SILENT) }) }
        }
        if (system.isNotEmpty()) SettingsSection(tx("clock_sound_phone")) {
            for (c in system) row { SoundRow(c, picked == c.id, { pick(c.id) }) }
        }
    }
}

@Composable
private fun SoundRow(sound: SoundChoice, selected: Boolean, onPick: () -> Unit, onDelete: (() -> Unit)? = null) {
    SettingTile(
        sound.title,
        Modifier.semantics { this.selected = selected },
        leading = { RadioButton(selected, null) },
        trailing = onDelete?.let { { IconButton(it) { Icon(Icons.Rounded.Delete, tx("clock_delete")) } } },
        onClick = onPick,
    )
}
