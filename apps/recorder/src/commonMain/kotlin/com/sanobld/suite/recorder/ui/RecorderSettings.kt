package com.sanobld.suite.recorder.ui

import androidx.compose.material.icons.rounded.Edit
import com.sanobld.suite.ui.settings.SettingSwitchRow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.sanobld.suite.SuiteContainer
import com.sanobld.suite.SuiteSettingsPage
import com.sanobld.suite.core.tx
import com.sanobld.suite.data.collectAsState
import com.sanobld.suite.recorder.Quality
import com.sanobld.suite.recorder.RecorderPrefs
import com.sanobld.suite.recorder.RecorderServices
import com.sanobld.suite.recorder.speech.SpeechModel
import com.sanobld.suite.recorder.speechLanguage
import com.sanobld.suite.recorder.speechLanguages
import com.sanobld.suite.ui.navigation.NavController
import com.sanobld.suite.ui.settings.SettingHourFormatRow
import com.sanobld.suite.ui.settings.ChoiceOption
import com.sanobld.suite.ui.settings.SettingActionRow
import com.sanobld.suite.ui.settings.SettingChoiceRow
import com.sanobld.suite.ui.settings.SettingsPageFrame
import com.sanobld.suite.ui.settings.SettingsSection

val RecorderSettingsPage = SuiteSettingsPage(
    "recorder", Icons.Rounded.Mic, { tx("recorder_app") }, { tx("recorder_settings_s") },
) { nav -> RecorderSettings(nav) }

@Composable
private fun RecorderSettings(nav: NavController) {
    val settings = SuiteContainer.instance.settings
    val speech = RecorderServices.instance.speech
    val quality by settings.collectAsState(RecorderPrefs.quality)
    val countdown by settings.collectAsState(RecorderPrefs.countdown)
    val model by settings.collectAsState(RecorderPrefs.model)
    val askName by settings.collectAsState(RecorderPrefs.askName)
    val language by settings.collectAsState(RecorderPrefs.language)
    val models by speech.models.collectAsState()
    val work by speech.work.collectAsState()
    SettingsPageFrame(nav, tx("recorder_app")) {
        SettingsSection(tx("recorder_recording"), footer = tx("recorder_quality_s")) {
            row {
                SettingChoiceRow(
                    Icons.Rounded.GraphicEq, tx("recorder_quality"),
                    Quality.entries.map { ChoiceOption(it.key, tx("recorder_q_${it.key}")) }, quality, { settings.put(RecorderPrefs.quality, it) },
                    description = qualityText(Quality.of(quality)) + " · " + tx("recorder_per_hour", mapOf("size" to megabytes(Quality.of(quality).bytesPerHour))),
                )
            }
            row {
                SettingChoiceRow(
                    Icons.Rounded.Timer, tx("recorder_countdown"),
                    listOf("0", "3", "10").map { ChoiceOption(it, if (it == "0") tx("recorder_countdown_off") else tx("recorder_seconds", mapOf("seconds" to it))) },
                    countdown, { settings.put(RecorderPrefs.countdown, it) },
                )
            }
            row {
                SettingSwitchRow(
                    Icons.Rounded.Edit, tx("recorder_ask_name"), askName, { settings.put(RecorderPrefs.askName, it) },
                    subtitle = tx("recorder_ask_name_s"),
                )
            }
        }
        SettingsSection(tx("recorder_tab_library")) {
            row { SettingHourFormatRow() }
        }
        if (speech.available) SettingsSection(tx("recorder_transcript"), footer = if (speech.needsModel) tx("recorder_model_s") else tx("recorder_transcript_s")) {
            row {
                SettingChoiceRow(
                    Icons.Rounded.Language, tx("recorder_language"), speechLanguages.map { ChoiceOption(it.first, it.second) },
                    language.ifEmpty { settings.speechLanguage() }, { settings.put(RecorderPrefs.language, it) },
                )
            }
            if (speech.needsModel) {
                row {
                    SettingChoiceRow(
                        Icons.Rounded.Psychology, tx("recorder_model"), SpeechModel.entries.map { ChoiceOption(it.key, tx("recorder_m_${it.key}")) },
                        model, { settings.put(RecorderPrefs.model, it) },
                    )
                }
                SpeechModel.entries.forEach { m ->
                    row {
                        val here = m in models
                        val coming = work?.takeIf { it.downloading && it.recordingId == null && it.model == m }
                        SettingActionRow(
                            Icons.Rounded.Download, tx("recorder_m_${m.key}"),
                            subtitle = when {
                                coming != null -> tx("recorder_downloading", mapOf("percent" to (coming.progress * 100).toInt().toString()))
                                here -> tx("recorder_installed", mapOf("size" to megabytes(m.bytes)))
                                else -> tx("recorder_to_download", mapOf("size" to megabytes(m.bytes)))
                            },
                            onClick = if (here || work != null) null else ({ speech.downloadModel(m) }),
                            trailing = {
                                if (coming != null) IconButton(speech::cancel) { Icon(Icons.Rounded.Close, tx("recorder_cancel")) }
                                else if (here) IconButton({ speech.deleteModel(m) }) { Icon(Icons.Rounded.Delete, tx("recorder_delete")) }
                            },
                        )
                    }
                }
            }
        }
    }
}
