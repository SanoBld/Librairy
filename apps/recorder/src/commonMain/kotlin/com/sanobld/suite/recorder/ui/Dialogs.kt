package com.sanobld.suite.recorder.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.sanobld.suite.core.L
import com.sanobld.suite.ui.components.M3DialogButtons

/** A question before something that cannot be undone. */
@Composable
fun ConfirmDialog(icon: ImageVector, title: String, text: String, confirm: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(icon, null) },
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            M3DialogButtons(L.commonCancel, onDismiss, confirm, onConfirm = { onDismiss(); onConfirm() }, destructive = true)
        },
    )
}

/** Edits one text. Nothing is saved when it is left empty. */
@Composable
fun TextDialog(icon: ImageVector, title: String, value: String, onDismiss: () -> Unit, singleLine: Boolean = true, onSave: (String) -> Unit) {
    var text by remember { mutableStateOf(TextFieldValue(value, TextRange(if (singleLine) 0 else value.length, value.length))) }
    val focus = remember { FocusRequester() }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(icon, null) },
        title = { Text(title) },
        text = {
            OutlinedTextField(
                text, { text = it }, Modifier.fillMaxWidth().heightIn(max = 280.dp).focusRequester(focus),
                singleLine = singleLine, shape = RoundedCornerShape(20.dp),
            )
            LaunchedEffect(Unit) { focus.requestFocus() }
        },
        confirmButton = {
            M3DialogButtons(
                L.commonCancel, onDismiss, L.commonSave,
                onConfirm = { onDismiss(); onSave(text.text.trim()) },
                confirmEnabled = text.text.isNotBlank(),
            )
        },
    )
}
