package io.ymusic.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.dialog_cancel
import org.jetbrains.compose.resources.stringResource

/**
 * The actions closing a form, on one row at its end edge: Cancel as a text button, then the confirming action as a
 * filled button, last. [busy] shows a spinner in the confirming button and disables both.
 */
@Composable
internal fun FormActions(
    confirmLabel: String,
    onConfirm: () -> Unit,
    onCancel: (() -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    busy: Boolean = false,
) {
    Row(
        modifier.fillMaxWidth().padding(top = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onCancel != null) TextButton(onClick = onCancel, enabled = !busy) { Text(stringResource(Res.string.dialog_cancel)) }
        Button(onClick = onConfirm, enabled = enabled && !busy) {
            if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text(confirmLabel)
        }
    }
}
