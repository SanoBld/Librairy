package com.sanobld.suite.files.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.unit.dp
import com.sanobld.suite.core.IoDispatcher
import com.sanobld.suite.core.tx
import com.sanobld.suite.files.Files
import com.sanobld.suite.files.data.Entry
import com.sanobld.suite.files.mediaFacts
import kotlinx.coroutines.withContext
import kotlin.math.abs

/**
 * One finger dragged mostly along one axis. A second finger (a pinch) or a move along the other axis leaves the
 * touch to whoever else wants it. [onDrag] gets the distance from the start, [onEnd] the last one.
 */
fun Modifier.swipe(vertical: Boolean, enabled: Boolean = true, onDrag: (Float) -> Unit = {}, onEnd: (Float) -> Unit): Modifier = composed {
    val drag by rememberUpdatedState(onDrag)
    val end by rememberUpdatedState(onEnd)
    if (!enabled) Modifier else Modifier.pointerInput(vertical) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            var total = Offset.Zero
            var dragging = false
            while (true) {
                val event = awaitPointerEvent()
                val finger = event.changes.firstOrNull { it.id == down.id } ?: break
                if (!dragging && (event.changes.count { it.pressed } > 1 || finger.isConsumed)) break
                if (!finger.pressed) break
                total += finger.positionChange()
                val along = if (vertical) abs(total.y) else abs(total.x)
                val across = if (vertical) abs(total.x) else abs(total.y)
                if (!dragging) {
                    if (along > viewConfiguration.touchSlop && along > across * 1.5f) dragging = true
                    else if (across > viewConfiguration.touchSlop) break
                }
                if (dragging) {
                    finger.consume()
                    drag(if (vertical) total.y else total.x)
                }
            }
            if (dragging) end(if (vertical) total.y else total.x)
        }
    }
}

/** What is known about a file, sliding up from the bottom: the swipe up of the photo apps. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InfoSheet(e: Entry, onDismiss: () -> Unit) {
    val explorer = Files.explorer
    val more by produceState(emptyList<Pair<String, String>>(), e.path) { value = withContext(IoDispatcher) { mediaFacts(e.path, e.kind) } }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        SelectionContainer {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(e.name, style = MaterialTheme.typography.titleLarge)
                if (e.modified > 0) Fact(tx("files_d_modified"), dateText(e.modified))
                Fact(tx("files_d_size"), explorer.size(e.size))
                for ((key, value) in more) Fact(factName(key), value)
                Fact(tx("files_d_place"), explorer.displayPath(explorer.engine.parent(e.path).orEmpty()))
            }
        }
    }
}

internal fun factName(key: String): String = when (key) {
    "size" -> tx("files_i_dimensions")
    "camera" -> tx("files_i_camera")
    "settings" -> tx("files_i_settings")
    "taken" -> tx("files_i_taken")
    "position" -> tx("files_i_position")
    "duration" -> tx("files_i_duration")
    "artist" -> tx("files_i_artist")
    "album" -> tx("files_i_album")
    else -> key
}
