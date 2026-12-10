package io.ymusic.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.ymusic.dynamicengine.yt.ytLoginStatus
import io.ymusic.ui.connect.ConnectException
import io.ymusic.ui.connect.DeviceConnect
import io.ymusic.ui.connect.SharedAccounts
import io.ymusic.ui.connect.errorText
import io.ymusic.ui.podcast.PodcastStore
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.cd_close
import io.ymusic.ui.resources.device_link_bad_code
import io.ymusic.ui.resources.device_link_empty_cookies
import io.ymusic.ui.resources.device_link_intro_connect
import io.ymusic.ui.resources.device_link_not_signed_in
import io.ymusic.ui.resources.device_link_pick_podcasts
import io.ymusic.ui.resources.device_link_pick_title
import io.ymusic.ui.resources.device_link_pick_youtube
import io.ymusic.ui.resources.device_link_refused
import io.ymusic.ui.resources.device_link_scan
import io.ymusic.ui.resources.device_link_send_selected
import io.ymusic.ui.resources.device_link_sending
import io.ymusic.ui.resources.device_link_sent
import io.ymusic.ui.resources.device_link_title
import io.ymusic.ui.resources.device_link_unlock_hint
import io.ymusic.ui.resources.device_link_unlock_title
import io.ymusic.ui.resources.dialog_cancel
import io.ymusic.ui.scrobble.Scrobbling
import io.ymusic.ui.server.ServerSettings
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

private const val YOUTUBE = "youtube"
private const val PODCASTS = "podcasts"

/**
 * Settings › Link devices without the QR relay: scan the code a computer shows on its Sign in screen, which pairs the
 * two over Sonora Connect on this network, then send the accounts the user ticks.
 */
@Composable
internal fun SendAccountsDialog(graph: AppGraph, connect: DeviceConnect, signedIn: Boolean, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    val log = remember(graph) { graph.logger?.fork("send-accounts") }
    val settings = graph.settings
    val servers = remember { ServerSettings.storedAccounts(settings) }
    val scrobbles = remember { Scrobbling.storedAccounts(settings).values.toList() }
    val podcasts = remember { PodcastStore(settings).subscriptionsNow() }
    val picked = remember {
        mutableStateMapOf<String, Boolean>().apply {
            if (signedIn) put(YOUTUBE, true)
            servers.forEach { put("server:${it.id}", true) }
            scrobbles.forEach { put("scrobble:${it.service.id}", true) }
            if (podcasts.isNotEmpty()) put(PODCASTS, true)
        }
    }
    var peer by remember { mutableStateOf<Pair<String, String>?>(null) }
    var busy by remember { mutableStateOf(false) }
    var sentTo by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val scroll = rememberScrollState()

    suspend fun fail(t: Throwable, what: String) {
        when (t) {
            is ConnectException -> {
                log?.log(Logger.Level.WARN, "$what failed", t)
                error = if (t.reason == ConnectException.Reason.Refused) getString(Res.string.device_link_refused) else errorText(t)
            }
            else -> {
                log?.log(Logger.Level.WARN, "$what failed", t)
                error = deviceLinkErrorText(t)
            }
        }
    }

    suspend fun scan() {
        error = null
        val raw = graph.scanQrCode?.invoke() ?: return
        if (!raw.startsWith("sonora-pair:")) {
            error = getString(Res.string.device_link_bad_code)
            return
        }
        busy = true
        try {
            if (!connect.transport.enabled.value) connect.transport.setEnabled(true)
            val id = connect.transport.pairWithQr(raw)
            peer = id to (connect.transport.peers.value.firstOrNull { it.id == id }?.name ?: id)
        } catch (c: CancellationException) {
            throw c
        } catch (t: Throwable) {
            fail(t, "pairing by QR")
        } finally {
            busy = false
        }
    }

    suspend fun send() {
        val (id, name) = peer ?: return
        error = null
        busy = true
        try {
            val unlock = graph.confirmDeviceOwner ?: error("no-lock")
            if (!unlock(getString(Res.string.device_link_unlock_title), getString(Res.string.device_link_unlock_hint))) return
            val youtube = if (picked[YOUTUBE] == true) {
                if (!graph.engines.ytLoginStatus()) {
                    error = getString(Res.string.device_link_not_signed_in)
                    return
                }
                graph.exportSessionCookies!!().also {
                    if (!it.looksSignedIn()) {
                        error = getString(Res.string.device_link_empty_cookies)
                        return
                    }
                }
            } else {
                emptyList()
            }
            connect.sendAccounts(
                id,
                SharedAccounts(
                    youtube = youtube,
                    servers = servers.filter { picked["server:${it.id}"] == true },
                    scrobbles = scrobbles.filter { picked["scrobble:${it.service.id}"] == true },
                    podcasts = if (picked[PODCASTS] == true) podcasts else emptyList(),
                ),
            )
            sentTo = name
        } catch (c: CancellationException) {
            throw c
        } catch (t: Throwable) {
            fail(t, "sending accounts")
        } finally {
            busy = false
        }
    }

    ElevatedBarDialog(
        title = stringResource(Res.string.device_link_title),
        onDismiss = onDismiss,
        canScrollBackward = scroll.canScrollBackward,
        canScrollForward = scroll.canScrollForward,
        buttons = {
            DialogSecondaryButton(stringResource(if (sentTo != null) Res.string.cd_close else Res.string.dialog_cancel), onClick = onDismiss)
        },
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(scroll).padding(vertical = DesignSpacing.Space16),
            verticalArrangement = Arrangement.spacedBy(DesignSpacing.Space8),
        ) {
            val inset = Modifier.padding(horizontal = DesignSpacing.DialogRowHorizontal)
            val current = peer
            when {
                sentTo != null -> Text(
                    stringResource(Res.string.device_link_sent, sentTo!!),
                    style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = DesignColors.Ink),
                    modifier = inset,
                )
                current == null -> {
                    Text(stringResource(Res.string.device_link_intro_connect), style = TextStyle(fontSize = 13.sp, color = DesignColors.InkMuted), modifier = inset)
                    Column(inset.padding(top = DesignSpacing.Space8)) {
                        AccentButton(stringResource(Res.string.device_link_scan), enabled = !busy) { scope.launch { scan() } }
                    }
                }
                else -> {
                    Text(
                        stringResource(Res.string.device_link_pick_title, current.second),
                        style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = DesignColors.Ink),
                        modifier = inset,
                    )
                    if (signedIn) PickRow(YOUTUBE, stringResource(Res.string.device_link_pick_youtube), picked)
                    servers.forEach { PickRow("server:${it.id}", "${it.kind.label} · ${it.username}@${it.baseUrl.substringAfter("://")}", picked) }
                    scrobbles.forEach { PickRow("scrobble:${it.service.id}", "${it.service.label} · ${it.user}", picked) }
                    if (podcasts.isNotEmpty()) PickRow(PODCASTS, stringResource(Res.string.device_link_pick_podcasts, podcasts.size), picked)
                    Column(inset.padding(top = DesignSpacing.Space8)) {
                        AccentButton(stringResource(Res.string.device_link_send_selected), enabled = !busy && picked.values.any { it }) { scope.launch { send() } }
                    }
                }
            }
            if (busy) {
                Row(inset, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DesignSpacing.Space8)) {
                    CircularProgressIndicator(Modifier.size(18.dp), color = DesignColors.Accent, strokeWidth = 2.dp)
                    Text(stringResource(Res.string.device_link_sending), style = TextStyle(fontSize = 13.sp, color = DesignColors.InkMuted))
                }
            }
            error?.let { Text(it, style = TextStyle(fontSize = 13.sp, color = MaterialTheme.colorScheme.error), modifier = inset) }
        }
    }
}

@Composable
private fun PickRow(key: String, label: String, picked: MutableMap<String, Boolean>) {
    val checked = picked[key] == true
    Row(
        Modifier.fillMaxWidth()
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = { picked[key] = it })
            .padding(horizontal = DesignSpacing.Space16, vertical = DesignSpacing.Space4),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DesignSpacing.Space8),
    ) {
        Checkbox(checked = checked, onCheckedChange = null, colors = CheckboxDefaults.colors(checkedColor = DesignColors.Accent))
        Text(label, style = TextStyle(fontSize = 14.sp, color = DesignColors.Ink))
    }
}
