package io.sonora.feature.connect

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.sonora.core.design.ConnectPlacement
import io.sonora.core.design.ConnectSectionSlot
import io.sonora.core.design.LocalMiniPlayerInset
import io.sonora.core.design.LocalSonoraWidgets
import io.sonora.core.design.LocalUiExtensions
import io.sonora.core.design.collectSlots
import io.sonora.core.spi.ConnectException
import io.sonora.feature.connect.resources.Res
import io.sonora.feature.connect.resources.connect_add_device
import io.sonora.feature.connect.resources.connect_name_label
import io.sonora.feature.connect.resources.connect_nearby
import io.sonora.feature.connect.resources.connect_paired
import io.sonora.feature.connect.resources.connect_rename
import io.sonora.feature.connect.resources.connect_settings
import io.sonora.feature.connect.resources.connect_this_device
import io.ymusic.settings.SettingsStore
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * The Connect page: this device, the linked devices, those on this Wi-Fi, the parts the app adds
 * ([ConnectSectionSlot]) and how the other devices find this one. [stayReachable] offers the shell's
 * "Stay reachable" switch.
 */
@Composable
internal fun ConnectPage(connect: DeviceConnect, settings: SettingsStore, stayReachable: Boolean) {
    val transport = connect.transport
    val enabled by transport.enabled.collectAsState()
    val name by transport.deviceName.collectAsState()
    val peers by transport.peers.collectAsState()
    val internet by transport.internet.collectAsState()
    val sections by LocalUiExtensions.current.collectSlots<ConnectSectionSlot>()
    var editingRelay by remember { mutableStateOf(false) }
    var linking by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val widgets = LocalSonoraWidgets.current
    val snackbar = widgets.rememberSnackbar()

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

    /** Linking with a code goes through the relay, so it turns "Over the internet" on. */
    fun linkWithCode() = act {
        if (!internet) transport.setInternet(true)
        linking = true
    }

    val paired = peers.filter { it.paired }
    val firstUse = paired.isEmpty() && !enabled
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 8.dp, bottom = 16.dp + LocalMiniPlayerInset.current)) {
        if (firstUse) {
            item(key = "intro") { ConnectIntro(onSearch = { act { transport.setEnabled(true) } }, onLinkCode = ::linkWithCode) }
            item(key = "this-label") { widgets.SectionLabel(stringResource(Res.string.connect_this_device)) }
        }
        item(key = "this") { ThisDeviceTile(name, transport.deviceKind) { renaming = true } }
        if (paired.isNotEmpty()) {
            item(key = "paired-label") { widgets.SectionLabel(stringResource(Res.string.connect_paired)) }
            items(paired, key = { "paired-${it.id}" }) { peer ->
                LinkedDevice(connect, peer, ::act)
                Spacer(Modifier.height(8.dp))
            }
        }
        if (enabled) {
            item(key = "nearby-label") { widgets.SectionLabel(stringResource(Res.string.connect_nearby)) }
            item(key = "nearby") {
                NearbyDevices(peers.filter { !it.paired && it.online }, internet, onPair = { id -> act { transport.pair(id) } }, onLinkCode = ::linkWithCode)
            }
        } else if (!firstUse) {
            item(key = "add-label") { widgets.SectionLabel(stringResource(Res.string.connect_add_device)) }
            item(key = "add") { NearbyDevices(null, internet, onPair = {}, onLinkCode = ::linkWithCode) }
        }
        items(sections.filter { it.placement == ConnectPlacement.Section }, key = { "section-${it.id}" }) { it.Content() }
        item(key = "settings-label") { widgets.SectionLabel(stringResource(Res.string.connect_settings)) }
        item(key = "settings") {
            ConnectSettings(transport, settings, stayReachable, sections.filter { it.placement == ConnectPlacement.Settings }) { editingRelay = true }
        }
    }

    if (editingRelay) {
        val relayServer by transport.relayServer.collectAsState()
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
        widgets.NameDialog(
            title = stringResource(Res.string.connect_name_label),
            confirmLabel = stringResource(Res.string.connect_rename),
            initial = name,
            existingNames = emptyList(),
            onDismiss = { renaming = false },
            maxLength = DEVICE_NAME_MAX,
        ) { newName -> scope.launch { transport.setDeviceName(newName) } }
    }
}
