package io.ymusic.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import io.ymusic.dynamicengine.yt.ytLoginStatus
import io.ymusic.ui.connect.AccountInbox
import io.ymusic.ui.connect.ConnectException
import io.ymusic.ui.connect.DeviceConnect
import io.ymusic.ui.connect.errorText
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.device_transfer_bad_code
import io.ymusic.ui.resources.device_transfer_not_offering
import io.ymusic.ui.resources.device_transfer_receive_hint
import io.ymusic.ui.resources.device_transfer_receive_title
import io.ymusic.ui.resources.device_transfer_received
import io.ymusic.ui.resources.device_transfer_scan_sender
import io.ymusic.ui.resources.dialog_ok_done
import io.ymusic.ui.resources.settings_receive_accounts
import io.ymusic.ui.resources.settings_receive_accounts_hint
import io.ymusic.ui.resources.signin_cookies_rejected
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/** Settings › Receive from a phone, where nothing scans: opens the row's dialog. */
@Composable
internal fun ReceiveAccountsRow(graph: AppGraph, connect: DeviceConnect) {
    var open by remember { mutableStateOf(false) }
    SettingsLinkRow(Res.string.settings_receive_accounts, Res.string.settings_receive_accounts_hint) { open = true }
    if (open) ReceiveAccountsDialog(graph, connect) { open = false }
}

/**
 * Shows this device's Sonora Connect pairing code and takes the accounts a phone sends after scanning it: the
 * YouTube sign-in, music servers, scrobbling and podcasts.
 */
@Composable
private fun ReceiveAccountsDialog(graph: AppGraph, connect: DeviceConnect, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var invite by remember { mutableStateOf<String?>(null) }
    var missing by remember { mutableStateOf(false) }
    var received by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    val log = remember(graph) { graph.logger?.fork("receive-accounts") }
    var busy by remember { mutableStateOf(false) }
    val connectOn by connect.transport.enabled.collectAsState()
    val inbox = remember(connect) {
        AccountInbox(
            youtube = { cookies ->
                val import = graph.importSessionCookies
                val ok = import != null && cookies.looksSignedIn() && run {
                    import(cookies)
                    graph.engines.ytLoginStatus()
                }
                if (!ok) error = getString(Res.string.signin_cookies_rejected)
                ok
            },
            received = {
                received = true
                attempt++
            },
        )
    }
    DisposableEffect(connect, inbox) {
        connect.accountInbox = inbox
        onDispose { connect.accountInbox = null }
    }

    suspend fun scanAndTake() {
        error = null
        val raw = graph.scanQrCode?.invoke() ?: return
        if (!raw.startsWith("sonora-pair:")) {
            error = getString(Res.string.device_transfer_bad_code)
            return
        }
        busy = true
        try {
            if (!connect.transport.enabled.value) connect.transport.setEnabled(true)
            val id = connect.transport.pairWithQr(raw)
            connect.pullAccounts(id, inbox)
        } catch (c: CancellationException) {
            throw c
        } catch (t: Throwable) {
            log?.log(Logger.Level.WARN, "taking accounts from a scanned device failed", t)
            error = when {
                t is ConnectException && t.reason == ConnectException.Reason.Refused -> getString(Res.string.device_transfer_not_offering)
                t is ConnectException -> errorText(t)
                else -> deviceLinkErrorText(t)
            }
        } finally {
            busy = false
        }
    }
    LaunchedEffect(connect, connectOn, attempt) {
        invite = null
        missing = false
        if (!connectOn) return@LaunchedEffect
        invite = connect.transport.newQrInvite()
        missing = invite == null
    }
    AppAlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.dialog_ok_done)) } },
        title = { Text(stringResource(Res.string.settings_receive_accounts)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(DesignSpacing.Space8)) {
                LinkedDeviceSignIn(
                    connectOff = !connectOn,
                    onUsePhone = { scope.launch { connect.transport.setEnabled(true) } },
                    invite = invite,
                    missing = missing,
                    received = received,
                    error = error,
                    onRetry = { attempt++ },
                    title = stringResource(Res.string.device_transfer_receive_title),
                    hint = stringResource(Res.string.device_transfer_receive_hint),
                    receivedText = stringResource(Res.string.device_transfer_received),
                )
                if (graph.scanQrCode != null) {
                    AccentButton(stringResource(Res.string.device_transfer_scan_sender), enabled = !busy) { scope.launch { scanAndTake() } }
                }
            }
        },
    )
}
