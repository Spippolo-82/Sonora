package io.sonora.ui.library

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.ymusic.ui.ActionIcon
import io.ymusic.ui.DesignColors
import io.ymusic.ui.RescanAction
import io.ymusic.ui.ScanController
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.library_filter
import io.ymusic.ui.resources.library_filter_clear
import io.ymusic.ui.resources.library_scan
import io.ymusic.ui.resources.library_scanning
import io.ymusic.ui.resources.library_scanning_count
import org.jetbrains.compose.resources.stringResource

/** Scans every folder of the device's library again; while a scan runs it tells how far it is. */
@Composable
internal fun LibraryScanButton(scans: ScanController, rescan: RescanAction) {
    val count = scans.scanned
    FilledTonalButton(onClick = { scans.start { onProgress -> rescan(null, onProgress) } }, enabled = !scans.running) {
        Text(
            when {
                scans.running && count != null -> stringResource(Res.string.library_scanning_count, count)
                scans.running -> stringResource(Res.string.library_scanning)
                else -> stringResource(Res.string.library_scan)
            },
            maxLines = 1,
        )
    }
}

/** The pill narrowing the list shown by name, with a ✕ once it holds text. */
@Composable
internal fun LibraryFilterField(value: String, onValue: (String) -> Unit, modifier: Modifier = Modifier, focus: Boolean = false, hint: String? = null) {
    val focusRequester = remember { FocusRequester() }
    if (focus) LaunchedEffect(Unit) { focusRequester.requestFocus() }
    Row(
        modifier.height(36.dp).border(1.dp, DesignColors.OutlineSoft, CircleShape).padding(start = 12.dp, end = if (value.isEmpty()) 12.dp else 0.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Symbols.Default.Search, null, Modifier.size(16.dp), tint = DesignColors.InkSecondary)
        BasicTextField(
            value = value,
            onValueChange = onValue,
            singleLine = true,
            textStyle = TextStyle(fontSize = 14.sp, color = DesignColors.Ink),
            cursorBrush = SolidColor(DesignColors.Accent),
            modifier = Modifier.weight(1f).fillMaxHeight().padding(start = 8.dp).focusRequester(focusRequester),
            decorationBox = { inner ->
                Box(Modifier.fillMaxHeight(), contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) Text(hint ?: stringResource(Res.string.library_filter), style = TextStyle(fontSize = 14.sp, color = DesignColors.InkFaint), maxLines = 1)
                    inner()
                }
            },
        )
        if (value.isNotEmpty()) ActionIcon(Symbols.Default.Close, stringResource(Res.string.library_filter_clear), iconSize = 18.dp, hitSize = 36.dp) { onValue("") }
    }
}
