package io.sonora.source.server

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import io.sonora.core.design.LocalSonoraWidgets
import io.sonora.source.server.resources.Res
import io.sonora.source.server.resources.server_home_networks
import io.sonora.source.server.resources.server_home_networks_hint
import io.sonora.source.server.resources.server_home_open_settings
import io.sonora.source.server.resources.server_home_subnet_current
import io.sonora.source.server.resources.server_home_subnet_unknown
import io.sonora.source.server.resources.server_home_use_subnet
import io.sonora.source.server.resources.server_home_wifi_now
import io.sonora.source.server.resources.server_home_wifi_unreadable_body
import io.sonora.source.server.resources.server_home_wifi_unreadable_title
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** The home networks of a server account: Wi-Fi names and IPv4 subnets, in one comma-separated [text]. */
@Composable
internal fun HomeNetworkFields(text: String, onText: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    val widgets = LocalSonoraWidgets.current
    var wifiUnreadable by remember { mutableStateOf(false) }
    var subnetUnknown by remember { mutableStateOf(false) }
    val add = { entry: String ->
        val entries = homeNetworks(text)
        if (entry !in entries) onText((entries + entry).joinToString(", "))
    }
    widgets.TextField(
        value = text,
        onValueChange = onText,
        label = stringResource(Res.string.server_home_networks),
        modifier = Modifier.fillMaxWidth(),
        keyboardOptions = KeyboardOptions.Default,
        visualTransformation = VisualTransformation.None,
        placeholder = null,
        supporting = stringResource(Res.string.server_home_networks_hint),
        enabled = true,
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (HomeNetwork.namesWifi) {
            OutlinedButton(onClick = {
                scope.launch {
                    val current = if (HomeNetwork.requestAccess()) HomeNetwork.wifiName() else null
                    wifiUnreadable = current == null
                    current?.let(add)
                }
            }) {
                Icon(WifiIcon, null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(Res.string.server_home_wifi_now))
            }
        }
        OutlinedButton(onClick = {
            val subnet = currentHomeSubnet()
            subnetUnknown = subnet == null
            if (subnet != null) {
                wifiUnreadable = false
                add(subnet.toString())
            }
        }) {
            Icon(HomeIcon, null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(Res.string.server_home_subnet_current))
        }
    }
    if (subnetUnknown) {
        Text(stringResource(Res.string.server_home_subnet_unknown), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
    }
    if (wifiUnreadable) {
        WifiUnreadableCard(onUseSubnet = { subnet ->
            wifiUnreadable = false
            add(subnet)
        })
    }
}

@Composable
private fun WifiUnreadableCard(onUseSubnet: (String) -> Unit) {
    val subnet = remember { currentHomeSubnet()?.toString() }
    val openSettings = HomeNetwork.openSettings
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(start = 16.dp, top = 16.dp, end = 8.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(Res.string.server_home_wifi_unreadable_title), style = MaterialTheme.typography.titleSmall)
            Text(stringResource(Res.string.server_home_wifi_unreadable_body), style = MaterialTheme.typography.bodySmall)
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                if (openSettings != null) TextButton(onClick = openSettings) { Text(stringResource(Res.string.server_home_open_settings)) }
                if (subnet != null) TextButton(onClick = { onUseSubnet(subnet) }) { Text(stringResource(Res.string.server_home_use_subnet, subnet)) }
            }
        }
    }
}

internal fun homeNetworks(text: String): List<String> = text.split(',').map { it.trim() }.filter { it.isNotEmpty() }.distinct()
