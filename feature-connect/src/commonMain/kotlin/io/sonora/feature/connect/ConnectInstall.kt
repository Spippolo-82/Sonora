package io.sonora.feature.connect

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.vector.ImageVector
import io.sonora.core.design.DevicesSheetSlot
import io.sonora.core.design.OverlaySlot
import io.sonora.core.design.SettingsSectionSlot
import io.sonora.core.design.UiExtensionRegistry
import io.sonora.core.spi.ConnectFeature
import io.sonora.core.spi.FeatureRegistry
import io.sonora.feature.connect.resources.Res
import io.sonora.feature.connect.resources.section_connect
import io.ymusic.settings.SettingsStore
import org.jetbrains.compose.resources.StringResource

private const val OWNER = "feature.connect"

/** The Connect page's id, which the shell shows as its Devices section. */
const val CONNECT_PAGE = "connect"

/**
 * Installs Sonora Connect over [transport]: [ConnectFeature] in [features], answering linked devices from now on,
 * and its page, its pairing dialog and its rows of the Devices sheet in [extensions]. [stayReachable] offers the
 * shell's "Stay reachable" setting on the page.
 */
fun installConnect(
    features: FeatureRegistry,
    extensions: UiExtensionRegistry,
    transport: ConnectTransport,
    settings: SettingsStore,
    stayReachable: Boolean = false,
): ConnectFeature {
    val connect = DeviceConnect(transport, features)
    features.install<ConnectFeature>(connect)
    extensions.register(ConnectPageSlot(connect, settings, stayReachable))
    extensions.register(PairingOverlay(transport))
    extensions.register(ConnectDevicesSlot(connect))
    return connect
}

private class ConnectPageSlot(
    private val connect: DeviceConnect,
    private val settings: SettingsStore,
    private val stayReachable: Boolean,
) : SettingsSectionSlot {
    override val id = CONNECT_PAGE
    override val ownerId = OWNER
    override val title: StringResource = Res.string.section_connect
    override val icon: ImageVector get() = DevicesIcon

    @Composable
    override fun Content(onBack: () -> Unit) = ConnectPage(connect, settings, stayReachable)
}

private class PairingOverlay(private val transport: ConnectTransport) : OverlaySlot {
    override val id = "connect.pairing"
    override val ownerId = OWNER

    @Composable
    override fun Content() {
        val pairing by transport.pairing.collectAsState()
        pairing?.let { PairingDialog(it, transport) }
    }
}

private class ConnectDevicesSlot(private val connect: DeviceConnect) : DevicesSheetSlot {
    override val id = "connect.devices"
    override val ownerId = OWNER

    @Composable
    override fun Linked(onDone: () -> Unit, openPage: () -> Unit) = LinkedDevicesRows(connect, onDone, openPage)

    @Composable
    override fun Other(openPage: () -> Unit) = OtherDevicesRows(connect, openPage)
}
