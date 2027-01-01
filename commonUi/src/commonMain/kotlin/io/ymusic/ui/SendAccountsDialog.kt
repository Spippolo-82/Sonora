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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import io.sonora.core.spi.ConnectException
import io.sonora.core.spi.ConnectFeature
import io.sonora.core.spi.PodcastFeature
import io.ymusic.dynamicengine.yt.ytLoginStatus
import io.ymusic.ui.accounts.AccountLink
import io.ymusic.ui.accounts.AccountOutbox
import io.ymusic.ui.accounts.SavedMark
import io.ymusic.ui.accounts.SettingsTransfer
import io.ymusic.ui.accounts.SharedAccounts
import io.ymusic.ui.accounts.savedMarks
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.cd_close
import io.ymusic.ui.resources.device_link_pick_podcasts
import io.ymusic.ui.resources.device_link_pick_youtube
import io.ymusic.ui.resources.device_link_sending
import io.ymusic.ui.resources.device_link_sent
import io.ymusic.ui.resources.device_link_unlock_title
import io.ymusic.ui.resources.device_transfer_bad_code
import io.ymusic.ui.resources.device_transfer_empty_cookies
import io.ymusic.ui.resources.device_transfer_not_signed_in
import io.ymusic.ui.resources.device_transfer_nothing
import io.ymusic.ui.resources.device_transfer_pick
import io.ymusic.ui.resources.device_transfer_pick_marks
import io.ymusic.ui.resources.device_transfer_pick_settings
import io.ymusic.ui.resources.device_transfer_refused
import io.ymusic.ui.resources.device_transfer_same_network
import io.ymusic.ui.resources.device_transfer_scan
import io.ymusic.ui.resources.device_transfer_show
import io.ymusic.ui.resources.device_transfer_show_hint
import io.ymusic.ui.resources.device_transfer_show_title
import io.ymusic.ui.resources.device_transfer_unlock_hint
import io.ymusic.ui.resources.dialog_cancel
import io.ymusic.ui.resources.settings_send_accounts
import io.ymusic.ui.resources.settings_send_accounts_hint
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import projectcommon.error.runSuspendCatching

private const val YOUTUBE = "youtube"
private const val PODCASTS = "podcasts"
private const val SETTINGS = "settings"
private const val MARKS = "marks"

@Composable
internal fun SendAccountsRow(graph: AppGraph, connect: AccountLink, signedIn: Boolean) {
    var open by remember { mutableStateOf(false) }
    SettingsLinkRow(Res.string.settings_send_accounts, Res.string.settings_send_accounts_hint) { open = true }
    if (open) SendAccountsDialog(graph, connect, signedIn) { open = false }
}

/**
 * Settings › Send to another device: the user ticks the accounts, then either scans the other device's Receive code
 * or shows a code here for the other device to scan. Both pair the two over Sonora Connect on this network.
 */
@Composable
internal fun SendAccountsDialog(graph: AppGraph, connect: AccountLink, signedIn: Boolean, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    val log = remember(graph) { graph.logger?.fork("send-accounts") }
    val picks = rememberAccountPicks(graph, signedIn)
    var showing by remember { mutableStateOf<SharedAccounts?>(null) }
    var invite by remember { mutableStateOf<String?>(null) }
    var missing by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var sentTo by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val connectOn by connect.transport.enabled.collectAsState()
    val scroll = rememberScrollState()

    suspend fun fail(t: Throwable, what: String) {
        log?.log(Logger.Level.WARN, "$what failed", t)
        error = when {
            t is ConnectException && t.reason == ConnectException.Reason.Refused -> getString(Res.string.device_transfer_refused)
            t is ConnectException -> connect.errorText(t)
            else -> deviceLinkErrorText(t)
        }
    }

    suspend fun collect(): SharedAccounts? =
        picks.collect(graph, getString(Res.string.device_transfer_unlock_hint)) { error = it }

    suspend fun scanAndSend() {
        error = null
        busy = true
        try {
            val accounts = collect() ?: return
            val raw = graph.scanQrCode?.invoke() ?: return
            if (!raw.startsWith("sonora-pair:")) {
                error = getString(Res.string.device_transfer_bad_code)
                return
            }
            if (!connect.transport.enabled.value) connect.transport.setEnabled(true)
            val id = connect.transport.pairWithQr(raw)
            connect.sendAccounts(id, accounts)
            sentTo = connect.transport.peers.value.firstOrNull { it.id == id }?.name ?: id
        } catch (c: CancellationException) {
            throw c
        } catch (t: Throwable) {
            fail(t, "sending accounts")
        } finally {
            busy = false
        }
    }

    suspend fun showCode() {
        error = null
        busy = true
        try {
            showing = collect() ?: return
        } catch (c: CancellationException) {
            throw c
        } catch (t: Throwable) {
            fail(t, "reading the accounts to send")
        } finally {
            busy = false
        }
    }

    val offered = showing
    if (offered != null && sentTo == null) {
        DisposableEffect(connect, offered) {
            connect.accountOutbox = AccountOutbox(offered) { name -> sentTo = name }
            onDispose { connect.accountOutbox = null }
        }
        LaunchedEffect(connect, connectOn, attempt) {
            invite = null
            missing = false
            if (!connectOn) {
                connect.transport.setEnabled(true)
                return@LaunchedEffect
            }
            while (true) {
                invite = connect.transport.newQrInvite()
                missing = invite == null
                if (missing) break
                delay(ConnectFeature.QR_INVITE_LIFE_MS)
            }
        }
    }

    ElevatedBarDialog(
        title = stringResource(Res.string.settings_send_accounts),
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
            when {
                sentTo != null -> Text(
                    stringResource(Res.string.device_link_sent, sentTo!!),
                    style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = DesignColors.Ink),
                    modifier = inset,
                )
                offered != null -> Column(inset, verticalArrangement = Arrangement.spacedBy(DesignSpacing.Space8)) {
                    LinkedDeviceSignIn(
                        connectOff = false,
                        onUsePhone = {},
                        invite = invite,
                        missing = missing,
                        received = false,
                        error = null,
                        onRetry = { attempt++ },
                        title = stringResource(Res.string.device_transfer_show_title),
                        hint = stringResource(Res.string.device_transfer_show_hint),
                    )
                }
                else -> {
                    Text(
                        stringResource(Res.string.device_transfer_pick),
                        style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = DesignColors.Ink),
                        modifier = inset,
                    )
                    AccountPickList(picks)
                    Text(stringResource(Res.string.device_transfer_same_network), style = TextStyle(fontSize = 13.sp, color = DesignColors.InkMuted), modifier = inset)
                    val ready = !busy && picks.any
                    Column(inset.padding(top = DesignSpacing.Space8), verticalArrangement = Arrangement.spacedBy(DesignSpacing.Space8)) {
                        if (graph.scanQrCode != null) {
                            AccentButton(stringResource(Res.string.device_transfer_scan), enabled = ready) { scope.launch { scanAndSend() } }
                        }
                        AccentButton(stringResource(Res.string.device_transfer_show), enabled = ready) { scope.launch { showCode() } }
                    }
                }
            }
            if (busy) {
                Row(inset, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DesignSpacing.Space8)) {
                    PageLoadingIndicator(Modifier.size(18.dp), color = DesignColors.Accent)
                    Text(stringResource(Res.string.device_link_sending), style = TextStyle(fontSize = 13.sp, color = DesignColors.InkMuted))
                }
            }
            error?.let { Text(it, style = TextStyle(fontSize = 13.sp, color = MaterialTheme.colorScheme.error), modifier = inset) }
        }
    }
}

/** What this device can hand over (to another device or a backup file), and which of it the user ticked. */
internal class AccountPicks(graph: AppGraph, signedIn: Boolean) {
    val servers = graph.servers.storedAccounts()
    val scrobbles = graph.scrobble?.storedAccounts()?.values?.toList().orEmpty()
    val podcasts = graph.core.features.get<PodcastFeature>()?.subscriptionsNow().orEmpty()
    val prefs = SettingsTransfer.collect(graph.settings)
    val canSendYoutube = signedIn && graph.exportSessionCookies != null
    val picked = mutableStateMapOf<String, Boolean>().apply {
        if (canSendYoutube) put(YOUTUBE, true)
        servers.forEach { put("server:${it.id}", true) }
        scrobbles.forEach { put("scrobble:${it.service.id}", true) }
        if (podcasts.isNotEmpty()) put(PODCASTS, true)
        if (prefs.isNotEmpty()) put(SETTINGS, true)
    }
    var marks by mutableStateOf<List<SavedMark>>(emptyList())
        private set

    /** Reads the hearts and stars, offered once there are any. */
    suspend fun loadMarks(graph: AppGraph) {
        marks = savedMarks(graph)
        if (marks.isNotEmpty() && MARKS !in picked) picked[MARKS] = true
    }

    val any: Boolean get() = picked.values.any { it }

    /** What the user ticked, once they unlocked the device; null when they backed out or it could not be read. */
    suspend fun collect(graph: AppGraph, unlockHint: String, onError: (String) -> Unit): SharedAccounts? {
        graph.confirmDeviceOwner?.let { unlock ->
            if (!unlock(getString(Res.string.device_link_unlock_title), unlockHint)) return null
        }
        val youtube = if (picked[YOUTUBE] == true) {
            if (!graph.engines.ytLoginStatus()) {
                onError(getString(Res.string.device_transfer_not_signed_in))
                return null
            }
            graph.exportSessionCookies!!().also {
                if (!it.looksSignedIn()) {
                    onError(getString(Res.string.device_transfer_empty_cookies))
                    return null
                }
            }
        } else {
            emptyList()
        }
        return SharedAccounts(
            youtube = youtube,
            servers = servers.filter { picked["server:${it.id}"] == true },
            scrobbles = scrobbles.filter { picked["scrobble:${it.service.id}"] == true },
            podcasts = if (picked[PODCASTS] == true) podcasts else emptyList(),
            settings = if (picked[SETTINGS] == true) prefs else emptyMap(),
            marks = if (picked[MARKS] == true) marks else emptyList(),
        )
    }
}

/** What this device can hand over, its hearts and stars joining as soon as they are read. */
@Composable
internal fun rememberAccountPicks(graph: AppGraph, signedIn: Boolean): AccountPicks {
    val picks = remember(graph) { AccountPicks(graph, signedIn) }
    LaunchedEffect(picks) {
        runSuspendCatching { picks.loadMarks(graph) }
            .onFailure { graph.logger?.fork("account-picks")?.log(Logger.Level.WARN, "the hearts and stars could not be read; not offered", it) }
    }
    return picks
}

/** One checkbox row per thing [picks] can hand over. */
@Composable
internal fun AccountPickList(picks: AccountPicks) {
    val picked = picks.picked
    if (picks.canSendYoutube) PickRow(YOUTUBE, stringResource(Res.string.device_link_pick_youtube), picked)
    picks.servers.forEach { PickRow("server:${it.id}", "${it.kind.label} · ${it.username}@${it.baseUrl.substringAfter("://")}", picked) }
    picks.scrobbles.forEach { PickRow("scrobble:${it.service.id}", "${it.service.label} · ${it.user}", picked) }
    if (picks.podcasts.isNotEmpty()) PickRow(PODCASTS, stringResource(Res.string.device_link_pick_podcasts, picks.podcasts.size), picked)
    if (picks.marks.isNotEmpty()) PickRow(MARKS, stringResource(Res.string.device_transfer_pick_marks, picks.marks.size), picked)
    if (picks.prefs.isNotEmpty()) PickRow(SETTINGS, stringResource(Res.string.device_transfer_pick_settings), picked)
    if (picked.isEmpty()) {
        Text(
            stringResource(Res.string.device_transfer_nothing),
            style = TextStyle(fontSize = 13.sp, color = DesignColors.InkMuted),
            modifier = Modifier.padding(horizontal = DesignSpacing.DialogRowHorizontal),
        )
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
