package io.sonora.feature.connect

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.sonora.core.design.ConnectPlacement
import io.sonora.core.design.ConnectSectionSlot
import io.sonora.core.design.LocalMiniPlayerInset
import io.sonora.core.design.LocalSonoraWidgets
import io.sonora.core.design.LocalUiExtensions
import io.sonora.core.design.collectSlots
import io.sonora.core.spi.ConnectException
import io.sonora.feature.connect.resources.Res
import io.sonora.feature.connect.resources.connect_edit
import io.sonora.feature.connect.resources.connect_enable
import io.sonora.feature.connect.resources.connect_internet
import io.sonora.feature.connect.resources.connect_internet_hint
import io.sonora.feature.connect.resources.connect_intro
import io.sonora.feature.connect.resources.connect_link_code
import io.sonora.feature.connect.resources.connect_name_label
import io.sonora.feature.connect.resources.connect_nearby
import io.sonora.feature.connect.resources.connect_none_nearby
import io.sonora.feature.connect.resources.connect_pair
import io.sonora.feature.connect.resources.connect_paired
import io.sonora.feature.connect.resources.connect_relay
import io.sonora.feature.connect.resources.connect_rename
import io.sonora.feature.connect.resources.connect_stay_reachable
import io.sonora.feature.connect.resources.connect_stay_reachable_hint
import io.sonora.feature.connect.resources.connect_this_device
import io.ymusic.settings.AppSettings
import io.ymusic.settings.SettingsStore
import io.ymusic.settings.flow
import io.ymusic.settings.put
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The Connect page: turning Connect on, this device's name, the linked devices and those on this Wi-Fi, with the
 * parts the app adds ([ConnectSectionSlot]). [stayReachable] offers the shell's "Stay reachable" switch.
 */
@Composable
internal fun ConnectPage(connect: DeviceConnect, settings: SettingsStore, stayReachable: Boolean) {
    val transport = connect.transport
    val enabled by transport.enabled.collectAsState()
    val name by transport.deviceName.collectAsState()
    val peers by transport.peers.collectAsState()
    val internet by transport.internet.collectAsState()
    val relayServer by transport.relayServer.collectAsState()
    val keepReachable by remember(settings) { settings.flow(AppSettings.connectStayReachable) }.collectAsState()
    val sections by LocalUiExtensions.current.collectSlots<ConnectSectionSlot>()
    var editingRelay by remember { mutableStateOf(false) }
    var linking by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val snackbar = LocalSonoraWidgets.current.rememberSnackbar()

    /** Runs [action], showing why it failed. */
    fun act(action: suspend () -> Unit) {
        scope.launch {
            try {
                action()
            } catch (e: ConnectException) {
                snackbar(errorText(e))
            }
        }
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 16.dp + LocalMiniPlayerInset.current),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(Res.string.connect_intro), style = MaterialTheme.typography.bodyMedium)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(Res.string.connect_enable), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    Spacer(Modifier.width(12.dp))
                    Switch(checked = enabled, onCheckedChange = { on -> scope.launch { transport.setEnabled(on) } })
                }
                SwitchRow(Res.string.connect_internet, Res.string.connect_internet_hint, internet) { on -> scope.launch { transport.setInternet(on) } }
                if (stayReachable && (enabled || internet)) {
                    SwitchRow(Res.string.connect_stay_reachable, Res.string.connect_stay_reachable_hint, keepReachable) { on ->
                        scope.launch { settings.put(AppSettings.connectStayReachable, on) }
                    }
                }
                if (internet) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(Res.string.connect_relay), style = MaterialTheme.typography.labelMedium)
                            Text(relayServer, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        TextButton(onClick = { editingRelay = true }) { Text(stringResource(Res.string.connect_edit)) }
                    }
                    OutlinedButton(onClick = { linking = true }) { Text(stringResource(Res.string.connect_link_code)) }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(Res.string.connect_this_device), style = MaterialTheme.typography.labelMedium)
                        Text(name, style = MaterialTheme.typography.titleMedium)
                    }
                    TextButton(onClick = { renaming = true }) { Text(stringResource(Res.string.connect_rename)) }
                }
                sections.filter { it.placement == ConnectPlacement.Settings }.forEach { it.Content() }
            }
            HorizontalDivider()
        }
        items(sections.filter { it.placement == ConnectPlacement.Section }, key = { "section-${it.id}" }) { it.Content() }
        val paired = peers.filter { it.paired }
        if (paired.isNotEmpty()) {
            item { SectionTitle(stringResource(Res.string.connect_paired)) }
            items(paired, key = { "paired-${it.id}" }) { peer ->
                PairedPeerCard(connect, peer, ::act)
            }
        }
        if (enabled) {
            val nearby = peers.filter { !it.paired && it.online }
            item { SectionTitle(stringResource(Res.string.connect_nearby)) }
            if (nearby.isEmpty()) {
                item {
                    Text(
                        stringResource(Res.string.connect_none_nearby),
                        Modifier.padding(horizontal = 16.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(nearby, key = { "nearby-${it.id}" }) { peer ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(peer.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    Button(onClick = { act { transport.pair(peer.id) } }) { Text(stringResource(Res.string.connect_pair)) }
                }
            }
        }
    }

    if (editingRelay) {
        RelayDialog(relayServer, onDismiss = { editingRelay = false }) { url ->
            editingRelay = false
            act { transport.setRelayServer(url) }
        }
    }
    if (linking) {
        LinkCodeDialog(transport, onDismiss = { linking = false }) { failure ->
            linking = false
            if (failure != null) scope.launch { snackbar(errorText(failure)) }
        }
    }
    if (renaming) {
        LocalSonoraWidgets.current.NameDialog(
            title = stringResource(Res.string.connect_name_label),
            confirmLabel = stringResource(Res.string.connect_rename),
            initial = name,
            existingNames = emptyList(),
            onDismiss = { renaming = false },
            maxLength = DEVICE_NAME_MAX,
        ) { newName -> scope.launch { transport.setDeviceName(newName) } }
    }
}

@Composable
private fun SwitchRow(title: StringResource, hint: StringResource, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(title), style = MaterialTheme.typography.bodyLarge)
            Text(stringResource(hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
}
