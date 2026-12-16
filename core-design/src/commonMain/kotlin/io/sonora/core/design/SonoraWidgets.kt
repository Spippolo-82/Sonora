package io.sonora.core.design

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch

/** The app palette's text and accent colors; unspecified ones fall back to the content color. */
@Immutable
data class SonoraColors(
    val ink: Color = Color.Unspecified,
    val inkSecondary: Color = Color.Unspecified,
    val accent: Color = Color.Unspecified,
    val inkStrong: Color = Color.Unspecified,
    val inkFaint: Color = Color.Unspecified,
    val surface: Color = Color.Unspecified,
    val divider: Color = Color.Unspecified,
)

/**
 * The app's own controls, so what a source or a feature draws looks like the app's own screens.
 * The app provides its implementation; [MaterialWidgets] stands in where none is.
 */
interface SonoraWidgets {
    @Composable
    fun TextField(
        value: String,
        onValueChange: (String) -> Unit,
        label: String,
        modifier: Modifier,
        keyboardOptions: KeyboardOptions,
        visualTransformation: VisualTransformation,
    )

    /** A [TextField] that shows [placeholder] while empty, [supporting] under it, and can be turned off. */
    @Composable
    fun TextField(
        value: String,
        onValueChange: (String) -> Unit,
        label: String,
        modifier: Modifier,
        keyboardOptions: KeyboardOptions,
        visualTransformation: VisualTransformation,
        placeholder: String?,
        supporting: String?,
        enabled: Boolean,
    ) = TextField(value, onValueChange, label, modifier, keyboardOptions, visualTransformation)

    @Composable
    fun AlertDialog(
        onDismissRequest: () -> Unit,
        confirmButton: @Composable () -> Unit,
        dismissButton: (@Composable () -> Unit)?,
        title: (@Composable () -> Unit)?,
        text: (@Composable () -> Unit)?,
    )

    /** An [AlertDialog] as wide as most of the window, for content a dialog's own width cuts. */
    @Composable
    fun WideAlertDialog(
        onDismissRequest: () -> Unit,
        confirmButton: @Composable () -> Unit,
        dismissButton: (@Composable () -> Unit)?,
        title: (@Composable () -> Unit)?,
        text: (@Composable () -> Unit)?,
    )

    /** A dialog's dismiss button with the app's own "Cancel". */
    @Composable
    fun CancelButton(onClick: () -> Unit)

    @Composable
    fun Switch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?)

    /** The message the user sees for a failure known only by its error code. */
    suspend fun errorMessage(code: String): String

    /**
     * A dialog with a title bar and a bottom bar of [buttons] around a scrolling [body]; pass the
     * body's scroll edges so the bars' shadows follow it.
     */
    @Composable
    fun BarDialog(
        title: String,
        onDismiss: () -> Unit,
        canScrollBackward: Boolean,
        canScrollForward: Boolean,
        buttons: @Composable RowScope.() -> Unit,
        body: @Composable () -> Unit,
    )

    /** The app's sheet headed by [title] around [body]; a drag down, a tap outside or Back closes it. */
    @Composable
    fun Sheet(title: String, onDismiss: () -> Unit, body: @Composable () -> Unit) =
        BarDialog(title, onDismiss, canScrollBackward = false, canScrollForward = false, buttons = {}, body = body)

    /** A dialog's secondary action, which leaves the accent to the primary one. */
    @Composable
    fun SecondaryButton(text: String, enabled: Boolean, onClick: () -> Unit)

    /** A dialog's main action. */
    @Composable
    fun PrimaryButton(text: String, enabled: Boolean, onClick: () -> Unit) {
        TextButton(onClick, enabled = enabled) { Text(text) }
    }

    /** The app's logo. */
    @Composable
    fun AppMark(modifier: Modifier) = Unit

    /** The dominant color of the picture at [url], once it is loaded; null without one. */
    @Composable
    fun rememberArtworkColor(url: String?): Color? = null

    /** A cover or thumbnail from [url], cut to [shape]; [placeholder] shows while there is none. */
    @Composable
    fun Artwork(url: String?, shape: Shape, modifier: Modifier, placeholder: @Composable BoxScope.() -> Unit)

    @Composable
    fun LoadingIndicator(modifier: Modifier)

    /** Shows a short message in the app's snackbar. */
    @Composable
    fun rememberSnackbar(): (String) -> Unit

    /** The app's filter chip; it leads with [icon], or with a check while [selected] when it has none. */
    @Composable
    fun Chip(label: String, selected: Boolean, icon: ImageVector?, onClick: () -> Unit)

    /** A form's closing actions at its end: Cancel unless [onCancel] is null, then [confirmLabel]; [busy] spins. */
    @Composable
    fun FormActions(confirmLabel: String, onConfirm: () -> Unit, onCancel: (() -> Unit)?, enabled: Boolean, busy: Boolean)

    /** One row of a grouped list, as the app's Settings and sheets draw it, its [icon] in a tonal circle. */
    @Composable
    fun ListTile(title: String, supporting: String?, icon: ImageVector?, trailing: (@Composable () -> Unit)?, onClick: (() -> Unit)?) {
        androidx.compose.material3.ListItem(
            headlineContent = { Text(title) },
            modifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier,
            supportingContent = supporting?.let { { Text(it) } },
            leadingContent = icon?.let { { Icon(it, null) } },
            trailingContent = trailing,
        )
    }

    /** The trailing mark of a [ListTile] that opens a page. */
    @Composable
    fun ListTileChevron() = Unit

    /** [ListTile]s drawn as one group, each its own tile. */
    @Composable
    fun SegmentedList(modifier: Modifier, content: @Composable () -> Unit) = androidx.compose.foundation.layout.Column(modifier) { content() }

    /** The heading of a group of [ListTile]s in a sheet. */
    @Composable
    fun SectionLabel(text: String) = Text(text, Modifier.padding(start = 28.dp, end = 28.dp, top = 16.dp, bottom = 8.dp))

    /**
     * Asks for a name of at most [maxLength] characters, refused while blank or one of
     * [existingNames] (case aside); it closes once [onConfirm] returns, or on cancel.
     */
    @Composable
    fun NameDialog(
        title: String,
        confirmLabel: String,
        initial: String,
        existingNames: List<String>,
        onDismiss: () -> Unit,
        maxLength: Int = Int.MAX_VALUE,
        onConfirm: suspend (String) -> Unit,
    )
}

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

const val WIDE_DIALOG_FRACTION = 0.94f
val WIDE_DIALOG_MAX = 560.dp

val LocalSonoraColors = compositionLocalOf { SonoraColors() }
val LocalSonoraWidgets = staticCompositionLocalOf<SonoraWidgets> { MaterialWidgets }
