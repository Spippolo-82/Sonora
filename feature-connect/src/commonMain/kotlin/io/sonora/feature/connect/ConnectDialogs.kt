package io.sonora.feature.connect

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.sonora.core.design.LocalSonoraWidgets
import io.sonora.core.spi.ConnectException
import io.sonora.feature.connect.resources.Res
import io.sonora.feature.connect.resources.connect_confirm
import io.sonora.feature.connect.resources.connect_link_code
import io.sonora.feature.connect.resources.connect_link_code_label
import io.sonora.feature.connect.resources.connect_link_enter
import io.sonora.feature.connect.resources.connect_link_enter_hint
import io.sonora.feature.connect.resources.connect_link_show
import io.sonora.feature.connect.resources.connect_link_show_hint
import io.sonora.feature.connect.resources.connect_pair
import io.sonora.feature.connect.resources.connect_pairing_hint
import io.sonora.feature.connect.resources.connect_pairing_title
import io.sonora.feature.connect.resources.connect_pairing_waiting
import io.sonora.feature.connect.resources.connect_relay
import io.sonora.feature.connect.resources.connect_relay_hint
import io.sonora.feature.connect.resources.connect_save
import org.jetbrains.compose.resources.stringResource

/** The pairing dialog, over whichever screen is open when another device asks to pair. */
@Composable
internal fun PairingDialog(pairing: ConnectPairing, transport: ConnectTransport) {
    val widgets = LocalSonoraWidgets.current
    widgets.WideAlertDialog(
        onDismissRequest = {},
        title = { Text(stringResource(Res.string.connect_pairing_title, pairing.peerName)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                // Rows of three, each with its own line height: wrapped emoji at this size overlap the line above.
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    pairing.code.split(' ').filter { it.isNotEmpty() }.chunked(3).forEach { row ->
                        Text(
                            row.joinToString("   "),
                            Modifier.fillMaxWidth(),
                            fontSize = 44.sp,
                            lineHeight = 60.sp,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                        )
                    }
                }
                Text(
                    stringResource(
                        if (pairing.confirmedHere) Res.string.connect_pairing_waiting else Res.string.connect_pairing_hint,
                        pairing.peerName,
                    ),
                )
            }
        },
        confirmButton = {
            if (!pairing.confirmedHere) {
                widgets.PrimaryButton(stringResource(Res.string.connect_confirm), enabled = true, onClick = transport::confirmPairing)
            }
        },
        dismissButton = { widgets.CancelButton(transport::cancelPairing) },
    )
}

@Composable
internal fun RelayDialog(current: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var text by remember { mutableStateOf(current) }
    val widgets = LocalSonoraWidgets.current
    widgets.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.connect_relay)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(Res.string.connect_relay_hint), style = MaterialTheme.typography.bodySmall)
                widgets.TextField(
                    value = text,
                    onValueChange = { text = it },
                    label = stringResource(Res.string.connect_relay),
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    visualTransformation = VisualTransformation.None,
                    placeholder = "https://ntfy.sh",
                    supporting = null,
                    enabled = true,
                )
            }
        },
        confirmButton = { widgets.PrimaryButton(stringResource(Res.string.connect_save), enabled = true) { onSave(text) } },
        dismissButton = { widgets.CancelButton(onDismiss) },
    )
}

/**
 * Pairing over the internet: this device shows a code to enter on the other one, or takes the other one's code.
 * The emoji check then follows in the pairing dialog. [onDone] gets the failure, or null once paired.
 */
@Composable
internal fun LinkCodeDialog(transport: ConnectTransport, onDismiss: () -> Unit, onDone: (ConnectException?) -> Unit) {
    var showing by remember { mutableStateOf(true) }
    val code = remember { transport.newLinkCode() }
    var entered by remember { mutableStateOf("") }
    var submitted by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(showing, submitted) {
        val target = if (showing) code else submitted ?: return@LaunchedEffect
        try {
            transport.pairWithCode(target, showing)
            onDone(null)
        } catch (e: ConnectException) {
            onDone(e)
        }
    }
    val widgets = LocalSonoraWidgets.current
    widgets.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.connect_link_code)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(showing, onClick = { showing = true; submitted = null }, label = { Text(stringResource(Res.string.connect_link_show)) })
                    FilterChip(!showing, onClick = { showing = false }, label = { Text(stringResource(Res.string.connect_link_enter)) })
                }
                if (showing) {
                    Text(stringResource(Res.string.connect_link_show_hint), style = MaterialTheme.typography.bodyMedium)
                    Text(code, Modifier.fillMaxWidth(), style = MaterialTheme.typography.headlineLarge, textAlign = TextAlign.Center, letterSpacing = 2.sp)
                    Text(
                        stringResource(Res.string.connect_pairing_waiting),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Text(stringResource(Res.string.connect_link_enter_hint), style = MaterialTheme.typography.bodyMedium)
                    widgets.TextField(
                        value = entered,
                        onValueChange = { entered = it.uppercase().take(9) },
                        label = stringResource(Res.string.connect_link_code_label),
                        modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                        visualTransformation = VisualTransformation.None,
                        placeholder = "ABCD-EFGH",
                        supporting = null,
                        enabled = submitted == null,
                    )
                }
            }
        },
        confirmButton = {
            if (!showing && submitted == null) {
                widgets.PrimaryButton(
                    stringResource(Res.string.connect_pair),
                    enabled = entered.count { it in 'A'..'Z' || it in '0'..'9' } == 8,
                ) { submitted = entered }
            }
        },
        dismissButton = { widgets.CancelButton(onDismiss) },
    )
}

internal const val DEVICE_NAME_MAX = 40
