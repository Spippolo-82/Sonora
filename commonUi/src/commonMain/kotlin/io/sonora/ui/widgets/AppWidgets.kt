package io.sonora.ui.widgets

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.VisualTransformation
import io.sonora.core.design.SonoraColors
import io.sonora.core.design.SonoraWidgets
import io.ymusic.ui.AppAlertDialog
import io.ymusic.ui.AppTextField
import io.ymusic.ui.CompactSwitch
import io.ymusic.ui.DesignColors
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
    ) = AppTextField(value, onValueChange, label, modifier, keyboardOptions = keyboardOptions, visualTransformation = visualTransformation)

    @Composable
    override fun AlertDialog(
        onDismissRequest: () -> Unit,
        confirmButton: @Composable () -> Unit,
        dismissButton: (@Composable () -> Unit)?,
        title: (@Composable () -> Unit)?,
        text: (@Composable () -> Unit)?,
    ) = AppAlertDialog(onDismissRequest, confirmButton, dismissButton = dismissButton, title = title, text = text)

    @Composable
    override fun CancelButton(onClick: () -> Unit) {
        TextButton(onClick = onClick) { Text(stringResource(Res.string.dialog_cancel)) }
    }

    @Composable
    override fun Switch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?) = CompactSwitch(checked, onCheckedChange)

    override suspend fun errorMessage(code: String): String = errorText(code).load()
}

/** The palette [DesignColors] reads, for the same colors outside `:commonUi`. */
@Composable
internal fun appColors(): SonoraColors = SonoraColors(DesignColors.Ink, DesignColors.InkSecondary, DesignColors.Accent)
