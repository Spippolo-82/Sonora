package io.ymusic.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import io.sonora.ui.widgets.SonoraSheet

/** The app's sheet from the bottom, standing in for a dialog on touch screens: a [SonoraSheet] with [buttons] at its foot. */
@Composable
internal fun AppSheet(
    title: String?,
    onDismiss: () -> Unit,
    buttons: (@Composable RowScope.() -> Unit)?,
    titleAction: (@Composable () -> Unit)? = null,
    dismissible: Boolean = true,
    body: @Composable ColumnScope.() -> Unit,
) = SonoraSheet(onDismiss, title = title, titleAction = titleAction, dismissible = dismissible, actions = buttons, body = body)

/** [AlertDialog] on pointer platforms and TV, an [AppSheet] on touch screens. */
@Composable
internal fun AppAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    properties: DialogProperties = DialogProperties(),
) {
    if (!sheetMenus) {
        AlertDialog(
            onDismissRequest = onDismissRequest,
            confirmButton = confirmButton,
            modifier = modifier,
            dismissButton = dismissButton,
            title = title,
            text = text,
            properties = properties,
        )
        return
    }
    AppSheet(
        title = null,
        onDismiss = onDismissRequest,
        buttons = {
            dismissButton?.invoke()
            confirmButton()
        },
        dismissible = properties.dismissOnClickOutside,
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (title != null) {
                ProvideTextStyle(MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)) {
                    Box(Modifier.semantics { heading() }) { title() }
                }
            }
            if (text != null) {
                CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurfaceVariant) {
                    ProvideTextStyle(MaterialTheme.typography.bodyMedium) { text() }
                }
            }
        }
    }
}

/** An anchored [DropdownMenu] on pointer platforms and TV; on touch screens its items in a sheet from the bottom. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AppDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (!sheetMenus) {
        if (containerColor != null) {
            DropdownMenu(expanded, onDismissRequest, modifier, containerColor = containerColor, content = content)
        } else {
            DropdownMenu(expanded, onDismissRequest, modifier, content = content)
        }
        return
    }
    if (!expanded) return
    SonoraSheet(onDismiss = onDismissRequest) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            content = content,
        )
    }
}
