package io.ymusic.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties

/**
 * The app's sheet from the bottom, standing in for a dialog on touch screens as in Rufin: a title, the [body] taking
 * what height is left, and the [buttons] at the end of a bar under it. With [dismissible] false (a draft) neither a
 * tap outside nor a swipe down closes it; Back still does.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AppSheet(
    title: String?,
    onDismiss: () -> Unit,
    buttons: (@Composable RowScope.() -> Unit)?,
    titleAction: (@Composable () -> Unit)? = null,
    dismissible: Boolean = true,
    body: @Composable ColumnScope.() -> Unit,
) {
    val state = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { dismissible || it != SheetValue.Hidden },
    )
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state, containerColor = DesignColors.Surface) {
        Column(Modifier.fillMaxWidth()) {
            if (title != null) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 24.dp, end = if (titleAction != null) 16.dp else 24.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        title,
                        style = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.Bold, color = DesignColors.Ink),
                        modifier = Modifier.weight(1f).semantics { heading() },
                    )
                    titleAction?.invoke()
                }
                HorizontalDivider(color = DesignColors.Divider)
            }
            Column(Modifier.weight(1f, fill = false)) { body() }
            if (buttons != null) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                    content = buttons,
                )
            }
        }
    }
}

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
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (title != null) {
                ProvideTextStyle(TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold, color = DesignColors.Ink)) {
                    Box(Modifier.semantics { heading() }) { title() }
                }
            }
            if (text != null) {
                CompositionLocalProvider(LocalContentColor provides DesignColors.InkSecondary) {
                    ProvideTextStyle(TextStyle(fontSize = 14.sp, color = DesignColors.InkSecondary)) { text() }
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
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = DesignColors.Surface,
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(bottom = 8.dp), content = content)
    }
}
