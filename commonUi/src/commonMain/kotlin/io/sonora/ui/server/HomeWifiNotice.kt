package io.sonora.ui.server

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import io.sonora.core.spi.server.MusicServers
import io.sonora.ui.widgets.ShelfNotice
import io.ymusic.ui.LocalSnackbar
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.sources_wifi_unreadable_body
import io.ymusic.ui.resources.sources_wifi_unreadable_grant
import io.ymusic.ui.resources.sources_wifi_unreadable_subnet
import io.ymusic.ui.resources.sources_wifi_unreadable_subnet_none
import io.ymusic.ui.resources.sources_wifi_unreadable_title
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/**
 * Said over the sources while a server's home Wi-Fi is listed by name and the device cannot read the name: the home
 * address would never be picked. Offers the subnet the device is on now in its place, or the permission.
 */
@Composable
internal fun HomeWifiNotice(servers: MusicServers) {
    val flow = remember(servers) { servers.unreadableHomeWifi() }
    val accounts by flow.collectAsState(emptyList())
    if (accounts.isEmpty()) return
    val scope = rememberCoroutineScope()
    val snackbar = LocalSnackbar.current
    ShelfNotice(
        icon = Symbols.Outlined.Sensors,
        title = stringResource(Res.string.sources_wifi_unreadable_title),
        detail = stringResource(Res.string.sources_wifi_unreadable_body, accounts.joinToString { it.name.ifBlank { it.baseUrl.substringAfter("://") } }),
        action = stringResource(Res.string.sources_wifi_unreadable_grant),
        onClick = { scope.launch { servers.requestWifiAccess() } },
        second = stringResource(Res.string.sources_wifi_unreadable_subnet) to {
            scope.launch {
                val added = accounts.map { servers.addCurrentSubnet(it) }
                if (!added.all { it }) snackbar(getString(Res.string.sources_wifi_unreadable_subnet_none))
            }
        },
    )
}
