package com.sanobld.suite.recorder.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.sanobld.suite.SuiteContainer
import com.sanobld.suite.core.tx
import com.sanobld.suite.data.collectAsState
import com.sanobld.suite.recorder.RecorderPrefs
import com.sanobld.suite.recorder.RecorderServices
import com.sanobld.suite.recorder.data.Recording
import com.sanobld.suite.recorder.data.Segment
import com.sanobld.suite.recorder.speech.SpeechModel
import com.sanobld.suite.recorder.speechLanguage
import com.sanobld.suite.recorder.speechLanguages
import com.sanobld.suite.ui.components.M3BubbleMenu
import com.sanobld.suite.ui.components.M3Chip
import com.sanobld.suite.ui.components.M3LinearProgress
import com.sanobld.suite.ui.components.M3Overlay
import com.sanobld.suite.ui.theme.m3Clickable

/** The words of a recording: asked for, being written, then read, corrected and followed while it plays. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TranscriptCard(r: Recording, position: () -> Long) {
    val services = remember { RecorderServices.instance }
    val speech = services.speech
    val settings = SuiteContainer.instance.settings
    val work by speech.work.collectAsState()
    val models by speech.models.collectAsState()
    val modelKey by settings.collectAsState(RecorderPrefs.model)
    val chosen by settings.collectAsState(RecorderPrefs.language)
    val language = chosen.ifEmpty { settings.speechLanguage() }
    val model = SpeechModel.of(modelKey)
    var again by remember(r.id) { mutableStateOf(false) }
    var correcting by remember(r.id) { mutableStateOf(false) }
    var languages by remember { mutableStateOf(false) }
    val s = MaterialTheme.colorScheme
    val mine = work?.takeIf { it.recordingId == r.id }
    val transcript = r.transcript

    Column(
        Modifier.fillMaxWidth().background(s.surfaceContainer, MaterialTheme.shapes.large).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(tx("recorder_transcript"), style = MaterialTheme.typography.titleMedium)
        if (mine != null) {
            val percent = (mine.progress * 100).toInt().toString()
            Text(
                tx(if (mine.downloading) "recorder_downloading" else "recorder_transcribing", mapOf("percent" to percent)),
                style = MaterialTheme.typography.bodyMedium, color = s.onSurfaceVariant,
            )
            M3LinearProgress(value = mine.progress)
            M3Chip(tx("recorder_cancel"), false, { speech.cancel() }, icon = Icons.Rounded.Close)
        } else if (transcript != null && !again) {
            if (transcript.segments.isEmpty()) Text(tx("recorder_no_speech"), color = s.onSurfaceVariant)
            if (correcting) Text(tx("recorder_correct_s"), style = MaterialTheme.typography.bodySmall, color = s.onSurfaceVariant)
            var editing by remember { mutableStateOf<Int?>(null) }
            transcript.segments.forEachIndexed { i, segment ->
                SegmentText(segment, position, onSeek = { services.player.open(r.id); services.player.seek(it) }, onEdit = if (correcting) ({ editing = i }) else null)
            }
            editing?.let { i ->
                val old = transcript.segments.getOrNull(i) ?: return@let
                TextDialog(Icons.Rounded.Edit, tx("recorder_correct"), old.text, { editing = null }, singleLine = false) { text ->
                    services.library.update(r.id) { rec ->
                        rec.copy(transcript = rec.transcript?.let { t -> t.copy(segments = t.segments.map { if (it == old) it.copy(text = text) else it }) })
                    }
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (transcript.segments.isNotEmpty()) {
                    M3Chip(tx("recorder_correct"), correcting, { correcting = it }, icon = Icons.Rounded.Edit)
                    M3Chip(tx("recorder_copy"), false, { M3Overlay.copy(transcript.text, tx("recorder_copied")) }, icon = Icons.Rounded.ContentCopy)
                }
                M3Chip(tx("recorder_again"), false, { again = true }, icon = Icons.Rounded.Refresh)
            }
        } else if (!speech.available) {
            Text(tx("recorder_speech_none"), style = MaterialTheme.typography.bodyMedium, color = s.onSurfaceVariant)
        } else {
            Text(tx("recorder_transcript_s"), style = MaterialTheme.typography.bodyMedium, color = s.onSurfaceVariant)
            if (speech.needsModel && model !in models) {
                Text(tx("recorder_model_first", mapOf("size" to megabytes(model.bytes))), style = MaterialTheme.typography.bodySmall, color = s.onSurfaceVariant)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                M3Chip(tx("recorder_transcribe"), true, {
                    if (work != null) M3Overlay.toast(tx("recorder_speech_busy"))
                    else {
                        again = false
                        speech.transcribe(r.id, language, model)
                    }
                }, icon = Icons.Rounded.Subtitles)
                Box {
                    M3Chip(speechLanguages.firstOrNull { it.first == language }?.second ?: language, false, { languages = true }, icon = Icons.Rounded.Language)
                    M3BubbleMenu(
                        languages, { languages = false }, speechLanguages.map { it.first }, language, { settings.put(RecorderPrefs.language, it) },
                        { code -> speechLanguages.first { it.first == code }.second },
                    )
                }
                if (again) M3Chip(tx("recorder_cancel"), false, { again = false }, icon = Icons.Rounded.Close)
            }
        }
    }
}

/** A sentence. The word being said is lit, and a tap on a word goes to it. */
@Composable
private fun SegmentText(segment: Segment, position: () -> Long, onSeek: (Long) -> Unit, onEdit: (() -> Unit)?) {
    val s = MaterialTheme.colorScheme
    val words = remember(segment) { segment.words() }
    val now by rememberUpdatedState(position())
    // Only the sentence being said is drawn again
    val said by remember(segment) { derivedStateOf { words.indexOfFirst { now >= it.start && now < it.end } } }
    val seek by rememberUpdatedState(onSeek)
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val text = remember(words, said, s) {
        buildAnnotatedString {
            words.forEachIndexed { i, w ->
                if (i > 0) append(' ')
                if (i == said) withStyle(SpanStyle(color = s.onPrimary, background = s.primary)) { append(w.text) } else append(w.text)
            }
        }
    }
    Row(Modifier.fillMaxWidth().then(if (onEdit != null) Modifier.m3Clickable(onEdit) else Modifier), verticalAlignment = Alignment.Top) {
        Text(clock(segment.start), Modifier.width(56.dp).padding(top = 3.dp), style = MaterialTheme.typography.labelMedium, color = s.onSurfaceVariant)
        Text(
            text, style = MaterialTheme.typography.bodyLarge, onTextLayout = { layout = it },
            modifier = Modifier.weight(1f).then(
                if (onEdit != null) Modifier else Modifier
                    .semantics { onClick { seek(segment.start); true } }
                    .pointerInput(words) {
                        detectTapGestures { at ->
                            val offset = layout?.getOffsetForPosition(at) ?: return@detectTapGestures
                            var end = 0
                            words.firstOrNull { end += it.text.length + 1; offset < end }?.let { seek(it.start) }
                        }
                    },
            ),
        )
    }
}
