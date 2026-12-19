package io.sonora.feature.connect

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import io.sonora.core.design.ConnectSectionSlot
import io.sonora.core.design.LocalSonoraPages
import io.sonora.core.design.LocalSonoraWidgets
import io.sonora.core.design.ShowcaseButton
import io.sonora.core.spi.ConnectPeer
import io.sonora.core.spi.DeviceKind
import io.sonora.feature.connect.resources.Res
import io.sonora.feature.connect.resources.connect_enable
import io.sonora.feature.connect.resources.connect_enable_hint
import io.sonora.feature.connect.resources.connect_error_outdated
import io.sonora.feature.connect.resources.connect_internet
import io.sonora.feature.connect.resources.connect_internet_hint
import io.sonora.feature.connect.resources.connect_intro
import io.sonora.feature.connect.resources.connect_intro_title
import io.sonora.feature.connect.resources.connect_link_code
import io.sonora.feature.connect.resources.connect_link_code_hint
import io.sonora.feature.connect.resources.connect_link_code_turns_on
import io.sonora.feature.connect.resources.connect_none_nearby
import io.sonora.feature.connect.resources.connect_none_nearby_hint
import io.sonora.feature.connect.resources.connect_on_this_network
import io.sonora.feature.connect.resources.connect_outdated_badge
import io.sonora.feature.connect.resources.connect_pair
import io.sonora.feature.connect.resources.connect_relay
import io.sonora.feature.connect.resources.connect_rename
import io.sonora.feature.connect.resources.connect_search_wifi
import io.sonora.feature.connect.resources.connect_stay_reachable
import io.sonora.feature.connect.resources.connect_stay_reachable_hint
import io.sonora.feature.connect.resources.connect_this_device
import io.ymusic.settings.AppSettings
import io.ymusic.settings.SettingsStore
import io.ymusic.settings.flow
import io.ymusic.settings.put
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

internal val ConnectGroup = Modifier.fillMaxWidth().padding(horizontal = 16.dp)

internal fun DeviceKind.icon(): ImageVector = when (this) {
    DeviceKind.Phone -> PhoneIcon
    DeviceKind.Tablet -> TabletIcon
    DeviceKind.Computer -> ComputerIcon
    DeviceKind.Tv -> TvIcon
    DeviceKind.Unknown -> DevicesIcon
}

/** The page before anything is linked and while the network search is off. */
@Composable
internal fun ConnectIntro(onSearch: () -> Unit, onLinkCode: () -> Unit) {
    LocalSonoraPages.current.PageNotice(
        icon = DevicesIcon,
        title = stringResource(Res.string.connect_intro_title),
        detail = stringResource(Res.string.connect_intro),
        primary = ShowcaseButton(WifiIcon, stringResource(Res.string.connect_search_wifi), onSearch),
        tertiary = ShowcaseButton(PinIcon, stringResource(Res.string.connect_link_code), onLinkCode),
        modifier = Modifier,
    )
}

@Composable
internal fun ThisDeviceTile(name: String, kind: DeviceKind, onRename: () -> Unit) {
    val widgets = LocalSonoraWidgets.current
    widgets.SegmentedList(ConnectGroup) {
        widgets.ListTile(
            name,
            stringResource(Res.string.connect_this_device),
            kind.icon(),
            { IconButton(onClick = onRename) { Icon(EditIcon, stringResource(Res.string.connect_rename)) } },
            onRename,
        )
    }
}

/**
 * The devices on this network that are not linked, then linking with a code; [nearby] is null while the network
 * search is off, which leaves the code alone.
 */
@Composable
internal fun NearbyDevices(nearby: List<ConnectPeer>?, internet: Boolean, onPair: (String) -> Unit, onLinkCode: () -> Unit) {
    val widgets = LocalSonoraWidgets.current
    val snackbar = widgets.rememberSnackbar()
    val outdated = stringResource(Res.string.connect_error_outdated)
    widgets.SegmentedList(ConnectGroup) {
        if (nearby != null && nearby.isEmpty()) {
            widgets.ListTile(stringResource(Res.string.connect_none_nearby), stringResource(Res.string.connect_none_nearby_hint), WifiIcon, null, null)
        }
        nearby?.forEach { peer ->
            widgets.ListTile(
                peer.name,
                stringResource(Res.string.connect_on_this_network),
                peer.kind.icon(),
                {
                    if (peer.outdated) {
                        OutdatedBadge()
                    } else {
                        FilledTonalButton(onClick = { onPair(peer.id) }) { Text(stringResource(Res.string.connect_pair)) }
                    }
                },
                if (peer.outdated) ({ snackbar(outdated) }) else null,
            )
        }
        widgets.ListTile(
            stringResource(Res.string.connect_link_code),
            stringResource(if (internet) Res.string.connect_link_code_hint else Res.string.connect_link_code_turns_on),
            PinIcon,
            { widgets.ListTileChevron() },
            onLinkCode,
        )
    }
}

@Composable
private fun OutdatedBadge() {
    val scheme = MaterialTheme.colorScheme
    Surface(shape = CircleShape, color = scheme.tertiaryContainer, contentColor = scheme.onTertiaryContainer) {
        Box(Modifier.padding(horizontal = 10.dp, vertical = 4.dp)) {
            Text(stringResource(Res.string.connect_outdated_badge), style = MaterialTheme.typography.labelMedium)
        }
    }
}

/** How the other devices find this one, with the switches the app adds ([slots]). */
@Composable
internal fun ConnectSettings(
    transport: ConnectTransport,
    settings: SettingsStore,
    stayReachable: Boolean,
    slots: List<ConnectSectionSlot>,
    onEditRelay: () -> Unit,
) {
    val widgets = LocalSonoraWidgets.current
    val enabled by transport.enabled.collectAsState()
    val internet by transport.internet.collectAsState()
    val relayServer by transport.relayServer.collectAsState()
    val keepReachable by remember(settings) { settings.flow(AppSettings.connectStayReachable) }.collectAsState()
    val scope = rememberCoroutineScope()
    widgets.SegmentedList(ConnectGroup) {
        widgets.ToggleTile(stringResource(Res.string.connect_enable), stringResource(Res.string.connect_enable_hint), WifiIcon, enabled, true) { on ->
            scope.launch { transport.setEnabled(on) }
        }
        widgets.ToggleTile(stringResource(Res.string.connect_internet), stringResource(Res.string.connect_internet_hint), PublicIcon, internet, true) { on ->
            scope.launch { transport.setInternet(on) }
        }
        if (internet) {
            widgets.ListTile(stringResource(Res.string.connect_relay), relayServer, DnsIcon, { widgets.ListTileChevron() }, onEditRelay)
        }
        if (stayReachable && (enabled || internet)) {
            widgets.ToggleTile(
                stringResource(Res.string.connect_stay_reachable),
                stringResource(Res.string.connect_stay_reachable_hint),
                ReachableIcon,
                keepReachable,
                true,
            ) { on -> scope.launch { settings.put(AppSettings.connectStayReachable, on) } }
        }
        slots.forEach { it.Content() }
    }
}
