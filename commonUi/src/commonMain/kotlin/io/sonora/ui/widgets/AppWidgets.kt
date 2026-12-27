package io.sonora.ui.widgets

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.window.DialogProperties
import io.sonora.core.design.SonoraColors
import io.sonora.core.design.SonoraWidgets
import io.sonora.core.design.WIDE_DIALOG_FRACTION
import io.sonora.core.design.WIDE_DIALOG_MAX
import io.sonora.core.design.settingsHighlight
import io.sonora.ui.library.PlaylistNameDialog
import io.ymusic.ui.AppAlertDialog
import io.ymusic.ui.AppChip
import io.ymusic.ui.AppTextField
import io.ymusic.ui.ArtImage
import io.ymusic.ui.CompactSwitch
import io.ymusic.ui.DesignColors
import io.ymusic.ui.DialogPrimaryButton
import io.ymusic.ui.DialogSecondaryButton
import io.ymusic.ui.ElevatedBarDialog
import io.ymusic.ui.LocalSnackbar
import io.ymusic.ui.PageLoadingIndicator
import io.ymusic.ui.errorText
import io.ymusic.ui.load
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.dialog_cancel
import org.jetbrains.compose.resources.stringResource

/** The app's own controls, for what the sources and features draw. */
internal object AppWidgets : SonoraWidgets {
    @Composable
    override fun TextField(
        value: String,
        onValueChange: (String) -> Unit,
        label: String,
        modifier: Modifier,
        keyboardOptions: KeyboardOptions,
        visualTransformation: VisualTransformation,
    ) = AppTextField(value, onValueChange, label, modifier.settingsHighlight(label), keyboardOptions = keyboardOptions, visualTransformation = visualTransformation)

    @Composable
    override fun TextField(
        value: String,
        onValueChange: (String) -> Unit,
        label: String,
        modifier: Modifier,
        keyboardOptions: KeyboardOptions,
        visualTransformation: VisualTransformation,
        placeholder: String?,
        supporting: String?,
        enabled: Boolean,
    ) = AppTextField(
        value,
        onValueChange,
        label,
        modifier.settingsHighlight(label),
        enabled = enabled,
        placeholder = placeholder,
        supportingText = supporting,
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
    ) = AppAlertDialog(onDismissRequest, confirmButton, dismissButton = dismissButton, title = title, text = text)

    @Composable
    override fun WideAlertDialog(
        onDismissRequest: () -> Unit,
        confirmButton: @Composable () -> Unit,
        dismissButton: (@Composable () -> Unit)?,
        title: (@Composable () -> Unit)?,
        text: (@Composable () -> Unit)?,
    ) = AppAlertDialog(
        onDismissRequest,
        confirmButton,
        Modifier.fillMaxWidth(WIDE_DIALOG_FRACTION).widthIn(max = WIDE_DIALOG_MAX),
        dismissButton = dismissButton,
        title = title,
        text = text,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    )

    @Composable
    override fun CancelButton(onClick: () -> Unit) = DialogSecondaryButton(stringResource(Res.string.dialog_cancel), onClick = onClick)

    @Composable
    override fun Switch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?) = CompactSwitch(checked, onCheckedChange = onCheckedChange)

    @Composable
    override fun ListTile(title: String, supporting: String?, icon: ImageVector?, trailing: (@Composable () -> Unit)?, onClick: (() -> Unit)?) =
        io.sonora.ui.widgets.ListTile(title, supporting = supporting, icon = icon, trailing = trailing, onClick = onClick)

    @Composable
    override fun CodeTile(title: String, code: String, icon: ImageVector?, copyable: Boolean) =
        io.sonora.ui.widgets.CodeTile(title, code, icon = icon, copyable = copyable)

    @Composable
    override fun ToggleTile(title: String, supporting: String?, icon: ImageVector?, checked: Boolean, enabled: Boolean, onCheckedChange: (Boolean) -> Unit) =
        io.sonora.ui.widgets.ToggleTile(title, checked, onCheckedChange, supporting = supporting, icon = icon, enabled = enabled)

    @Composable
    override fun CheckTile(title: String, overline: String?, supporting: String?, checked: Boolean, enabled: Boolean, onCheckedChange: (Boolean) -> Unit) =
        io.sonora.ui.widgets.CheckTile(title, checked, onCheckedChange, overline = overline, supporting = supporting, enabled = enabled)

    @Composable
    override fun ListTileChevron() = io.sonora.ui.widgets.ListTileChevron()

    @Composable
    override fun SegmentedList(modifier: Modifier, content: @Composable () -> Unit) = io.ymusic.ui.SegmentedList(modifier, content = content)

    @Composable
    override fun SectionLabel(text: String) = SheetSectionLabel(text)

    override suspend fun errorMessage(code: String): String = errorText(code).load()

    @Composable
    override fun BarDialog(
        title: String,
        onDismiss: () -> Unit,
        canScrollBackward: Boolean,
        canScrollForward: Boolean,
        buttons: @Composable RowScope.() -> Unit,
        body: @Composable () -> Unit,
    ) = ElevatedBarDialog(title, onDismiss, canScrollBackward, canScrollForward, buttons, body = body)

    @Composable
    override fun Sheet(title: String, onDismiss: () -> Unit, body: @Composable () -> Unit) = SonoraSheet(onDismiss, title = title) { body() }

    @Composable
    override fun Sheet(
        title: String,
        subtitle: String?,
        icon: ImageVector?,
        onDismiss: () -> Unit,
        actions: @Composable RowScope.() -> Unit,
        body: @Composable () -> Unit,
    ) = SonoraSheet(onDismiss, title = title, subtitle = subtitle, icon = icon?.let { rememberVectorPainter(it) }, actions = actions) {
        Column(Modifier.verticalScroll(rememberScrollState())) { body() }
    }

    @Composable
    override fun SecondaryButton(text: String, enabled: Boolean, onClick: () -> Unit) = DialogSecondaryButton(text, enabled, onClick)

    @Composable
    override fun PrimaryButton(text: String, enabled: Boolean, onClick: () -> Unit) = DialogPrimaryButton(text, enabled, onClick)

    @Composable
    override fun Artwork(url: String?, shape: Shape, modifier: Modifier, placeholder: @Composable BoxScope.() -> Unit) {
        Box(modifier) { ArtImage(url, shape, placeholder) }
    }

    @Composable
    override fun AppMark(modifier: Modifier) = AppLogoMark(modifier)

    @Composable
    override fun rememberArtworkColor(url: String?): Color? = rememberSeedOf(url)

    @Composable
    override fun LoadingIndicator(modifier: Modifier) = PageLoadingIndicator(modifier)

    @Composable
    override fun rememberSnackbar(): (String) -> Unit = LocalSnackbar.current

    @Composable
    override fun Chip(label: String, selected: Boolean, icon: ImageVector?, onClick: () -> Unit) = AppChip(label, selected, icon, onClick = onClick)

    @Composable
    override fun FormActions(confirmLabel: String, onConfirm: () -> Unit, onCancel: (() -> Unit)?, enabled: Boolean, busy: Boolean) =
        io.ymusic.ui.FormActions(confirmLabel, onConfirm, onCancel, enabled = enabled, busy = busy)

    @Composable
    override fun NameDialog(
        title: String,
        confirmLabel: String,
        initial: String,
        existingNames: List<String>,
        onDismiss: () -> Unit,
        maxLength: Int,
        onConfirm: suspend (String) -> Unit,
    ) = PlaylistNameDialog(title, confirmLabel, initial, existingNames, onDismiss, maxLength, onConfirm)
}

/** The palette [DesignColors] reads, for the same colors outside `:commonUi`. */
@Composable
internal fun appColors(): SonoraColors = SonoraColors(
    ink = DesignColors.Ink,
    inkSecondary = DesignColors.InkSecondary,
    accent = DesignColors.Accent,
    inkStrong = DesignColors.InkStrong,
    inkFaint = DesignColors.InkFaint,
    surface = DesignColors.Surface,
    divider = DesignColors.Divider,
)
