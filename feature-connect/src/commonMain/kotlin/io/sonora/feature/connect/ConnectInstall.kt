package io.sonora.feature.connect

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.vector.ImageVector
import io.sonora.core.design.DevicesSheetSlot
import io.sonora.core.design.FeatureExtension
import io.sonora.core.design.LocalSonoraWidgets
import io.sonora.core.design.OverlaySlot
import io.sonora.core.design.SettingsSectionSlot
import io.sonora.core.design.UiExtensionRegistry
import io.sonora.core.spi.ConnectFeature
import io.sonora.core.spi.FeatureRegistry
import io.sonora.feature.connect.resources.Res
import io.sonora.feature.connect.resources.connect_extension
import io.sonora.feature.connect.resources.connect_extension_hint
import io.sonora.feature.connect.resources.connect_outdated_asked
import io.sonora.feature.connect.resources.section_connect
import io.ymusic.settings.AppSettings
import io.ymusic.settings.SettingsStore
import io.ymusic.settings.flow
import io.ymusic.settings.put
import kotlinx.coroutines.CoroutineScope
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString

private const val OWNER = "feature.connect"

/** The Connect page's id, which the shell shows as its Devices section. */
const val CONNECT_PAGE = "connect"

/**
 * Installs Sonora Connect over [transport]: [ConnectFeature] in [features], answering linked devices from now on,
 * and its page, its pairing dialog and its rows of the Devices sheet in [extensions]. [stayReachable] offers the
 * shell's "Stay reachable" setting on the page. Turned off in Extensions, it hides and stops talking to other devices.
 */
fun installConnect(
    features: FeatureRegistry,
    extensions: UiExtensionRegistry,
    transport: ConnectTransport,
    settings: SettingsStore,
    scope: CoroutineScope,
    stayReachable: Boolean = false,
): ConnectFeature {
    val connect = DeviceConnect(transport, features)
    features.install<ConnectFeature>(connect)
    extensions.register(ConnectPageSlot(connect, settings, stayReachable))
    extensions.register(PairingOverlay(transport))
    extensions.register(ConnectDevicesSlot(connect))
    val enabled = settings.flow(AppSettings.connectEnabled)
    extensions.register(
        FeatureExtension(OWNER, Res.string.connect_extension, Res.string.connect_extension_hint, enabled, icon = DevicesIcon, order = 30) { on ->
            settings.put(AppSettings.connectEnabled, on)
            if (!on) {
                transport.setEnabled(false)
                transport.setInternet(false)
                settings.put(AppSettings.connectStayReachable, false)
            }
        },
    )
    extensions.showWhile(OWNER, enabled, scope)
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
        val snackbar = LocalSonoraWidgets.current.rememberSnackbar()
        LaunchedEffect(transport) {
            transport.outdatedAsks.collect { name -> snackbar(getString(Res.string.connect_outdated_asked, name)) }
        }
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
