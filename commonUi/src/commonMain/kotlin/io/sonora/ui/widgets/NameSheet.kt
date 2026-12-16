package io.sonora.ui.widgets

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import io.ymusic.ui.DialogPrimaryButton
import io.ymusic.ui.DialogSecondaryButton
import io.ymusic.ui.ElevatedBarDialog
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.dialog_cancel
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** What a [NameSheet] says of a draft: whether it can be saved, the line under the field, and whether that line is an error. */
internal class NameCheck(val valid: Boolean, val message: String? = null, val error: Boolean = !valid && message != null)

/**
 * Asks for a name, the current one selected: [clean] runs on every edit (dropping what the name cannot hold), [check]
 * judges the draft, and confirm stays off while it is invalid or [onConfirm] runs; [below] sits under the field. The caller closes it.
 */
@Composable
internal fun NameSheet(
    title: String,
    label: String,
    confirmLabel: String,
    initial: String,
    onDismiss: () -> Unit,
    check: @Composable (String) -> NameCheck,
    clean: (String) -> String = { it },
    suffix: String? = null,
    busy: Boolean = false,
    below: (@Composable () -> Unit)? = null,
    onConfirm: suspend (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var draft by remember { mutableStateOf(TextFieldValue(initial, TextRange(0, initial.length))) }
    var running by remember { mutableStateOf(false) }
    val locked = busy || running
    val verdict = check(draft.text)
    val canSubmit = verdict.valid && !locked
    val dismiss = { if (!locked) onDismiss() }
    val submit = {
        if (canSubmit) {
            running = true
            scope.launch {
                try {
                    onConfirm(draft.text)
                } finally {
                    running = false
                }
            }
        }
        Unit
    }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    ElevatedBarDialog(
        title = title,
        onDismiss = dismiss,
        canScrollBackward = false,
        canScrollForward = false,
        icon = rememberVectorPainter(Symbols.Default.Edit),
        buttons = {
            DialogSecondaryButton(stringResource(Res.string.dialog_cancel), enabled = !locked, onClick = dismiss)
            DialogPrimaryButton(confirmLabel, enabled = canSubmit, onClick = submit)
        },
    ) {
        OutlinedTextField(
            value = draft,
            onValueChange = { next -> draft = next.copy(text = clean(next.text)) },
            label = { Text(label) },
            singleLine = true,
            enabled = !locked,
            isError = verdict.error,
            supportingText = verdict.message?.let { { Text(it) } },
            suffix = suffix?.let { { Text(it) } },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { submit() }),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp).focusRequester(focus),
        )
        below?.invoke()
    }
}
