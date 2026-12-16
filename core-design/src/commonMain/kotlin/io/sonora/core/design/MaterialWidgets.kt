package io.sonora.core.design

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch

object MaterialWidgets : SonoraWidgets {
    @Composable
    override fun TextField(
        value: String,
        onValueChange: (String) -> Unit,
        label: String,
        modifier: Modifier,
        keyboardOptions: KeyboardOptions,
        visualTransformation: VisualTransformation,
    ) = androidx.compose.material3.TextField(
        value,
        onValueChange,
        modifier,
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = keyboardOptions,
        visualTransformation = visualTransformation,
    )

    @Composable
    override fun AlertDialog(
        onDismissRequest: () -> Unit,
        confirmButton: @Composable () -> Unit,
        dismissButton: (@Composable () -> Unit)?,
        title: (@Composable () -> Unit)?,
        text: (@Composable () -> Unit)?,
    ) = androidx.compose.material3.AlertDialog(onDismissRequest, confirmButton, dismissButton = dismissButton, title = title, text = text)

    @Composable
    override fun WideAlertDialog(
        onDismissRequest: () -> Unit,
        confirmButton: @Composable () -> Unit,
        dismissButton: (@Composable () -> Unit)?,
        title: (@Composable () -> Unit)?,
        text: (@Composable () -> Unit)?,
    ) = androidx.compose.material3.AlertDialog(
        onDismissRequest,
        confirmButton,
        Modifier.fillMaxWidth(WIDE_DIALOG_FRACTION).widthIn(max = WIDE_DIALOG_MAX),
        dismissButton = dismissButton,
        title = title,
        text = text,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    )

    @Composable
    override fun CancelButton(onClick: () -> Unit) {
        TextButton(onClick) { Text("✕") }
    }

    @Composable
    override fun Switch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?) =
        androidx.compose.material3.Switch(checked, onCheckedChange)

    override suspend fun errorMessage(code: String): String = code

    @Composable
    override fun BarDialog(
        title: String,
        onDismiss: () -> Unit,
        canScrollBackward: Boolean,
        canScrollForward: Boolean,
        buttons: @Composable RowScope.() -> Unit,
        body: @Composable () -> Unit,
    ) = androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { Row(content = buttons) },
        title = { Text(title) },
        text = body,
    )

    @Composable
    override fun SecondaryButton(text: String, enabled: Boolean, onClick: () -> Unit) {
        TextButton(onClick, enabled = enabled) { Text(text) }
    }

    @Composable
    override fun Artwork(url: String?, shape: Shape, modifier: Modifier, placeholder: @Composable BoxScope.() -> Unit) {
        Box(modifier.clip(shape), contentAlignment = Alignment.Center, content = placeholder)
    }

    @Composable
    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    override fun LoadingIndicator(modifier: Modifier) = androidx.compose.material3.LoadingIndicator(modifier)

    @Composable
    override fun rememberSnackbar(): (String) -> Unit = {}

    @Composable
    override fun Chip(label: String, selected: Boolean, icon: ImageVector?, onClick: () -> Unit) {
        FilterChip(selected, onClick, label = { Text(label) }, leadingIcon = icon?.let { { Icon(it, null) } })
    }

    @Composable
    override fun FormActions(confirmLabel: String, onConfirm: () -> Unit, onCancel: (() -> Unit)?, enabled: Boolean, busy: Boolean) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            if (onCancel != null) TextButton(onCancel, enabled = !busy) { Text("✕") }
            Button(onConfirm, enabled = enabled && !busy) { if (busy) LoadingIndicator(Modifier.size(24.dp)) else Text(confirmLabel) }
        }
    }

    @Composable
    override fun NameDialog(
        title: String,
        confirmLabel: String,
        initial: String,
        existingNames: List<String>,
        onDismiss: () -> Unit,
        maxLength: Int,
        onConfirm: suspend (String) -> Unit,
    ) {
        val scope = rememberCoroutineScope()
        var name by remember { mutableStateOf(initial.take(maxLength)) }
        var busy by remember { mutableStateOf(false) }
        val trimmed = name.trim()
        val canSubmit = !busy && trimmed.isNotEmpty() && existingNames.none { it.equals(trimmed, ignoreCase = true) }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { if (!busy) onDismiss() },
            confirmButton = {
                TextButton(
                    enabled = canSubmit,
                    onClick = {
                        busy = true
                        scope.launch {
                            try {
                                onConfirm(trimmed)
                                onDismiss()
                            } finally {
                                busy = false
                            }
                        }
                    },
                ) { Text(confirmLabel) }
            },
            title = { Text(title) },
            text = { androidx.compose.material3.TextField(name, { name = it.take(maxLength) }, singleLine = true) },
        )
    }
}
