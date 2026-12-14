package io.sonora.core.design

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.VisualTransformation

/** The app palette's text and accent colors; unspecified ones fall back to the content color. */
@Immutable
data class SonoraColors(
    val ink: Color = Color.Unspecified,
    val inkSecondary: Color = Color.Unspecified,
    val accent: Color = Color.Unspecified,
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

    @Composable
    fun AlertDialog(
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
    override fun CancelButton(onClick: () -> Unit) {
        TextButton(onClick) { Text("✕") }
    }

    @Composable
    override fun Switch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?) =
        androidx.compose.material3.Switch(checked, onCheckedChange)

    override suspend fun errorMessage(code: String): String = code
}

val LocalSonoraColors = compositionLocalOf { SonoraColors() }
val LocalSonoraWidgets = staticCompositionLocalOf<SonoraWidgets> { MaterialWidgets }
