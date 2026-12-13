package io.ymusic.ui.scrobble

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.ymusic.ui.AppAlertDialog
import io.ymusic.ui.AppGraph
import io.ymusic.ui.AppTextField
import io.ymusic.ui.BadgeFamily
import io.ymusic.ui.CompactSwitch
import io.ymusic.ui.DesignColors
import io.ymusic.ui.DesignSpacing
import io.ymusic.ui.SourceBadge
import io.ymusic.ui.errorText
import io.ymusic.ui.icons.BrandIcon
import io.ymusic.ui.icons.BrandIcons
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.load
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.dialog_cancel
import io.ymusic.ui.resources.scrobble_api_key
import io.ymusic.ui.resources.scrobble_api_secret
import io.ymusic.ui.resources.scrobble_bad_key
import io.ymusic.ui.resources.scrobble_connect
import io.ymusic.ui.resources.scrobble_connected
import io.ymusic.ui.resources.scrobble_disconnect
import io.ymusic.ui.resources.scrobble_expired
import io.ymusic.ui.resources.scrobble_lastfm_key_hint
import io.ymusic.ui.resources.scrobble_lastfm_key_link
import io.ymusic.ui.resources.scrobble_network
import io.ymusic.ui.resources.scrobble_not_connected
import io.ymusic.ui.resources.scrobble_password
import io.ymusic.ui.resources.scrobble_token
import io.ymusic.ui.resources.scrobble_token_hint
import io.ymusic.ui.resources.scrobble_token_link
import io.ymusic.ui.resources.scrobble_username
import io.ymusic.ui.resources.scrobble_waiting
import io.ymusic.ui.resources.scrobble_wrong_credentials
import io.ymusic.ui.resources.scrobble_youtube
import io.ymusic.ui.resources.scrobble_youtube_hint
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import okio.IOException
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import projectcommon.error.errorCode

/** Settings › Scrobbling: one row per service, and whether YouTube videos count. */
@Composable
internal fun ScrobbleRows(graph: AppGraph, scrobbling: Scrobbling) {
    val accounts by scrobbling.accounts.collectAsState(emptyMap())
    val expired by scrobbling.expired.collectAsState()
    var connecting by remember { mutableStateOf<ScrobbleService?>(null) }
    val scope = rememberCoroutineScope()
    ScrobbleService.entries.forEach { service ->
        val account = accounts[service]
        val pending by remember(service) { scrobbling.pending(service) }.collectAsState(0)
        val status = when {
            account == null -> stringResource(Res.string.scrobble_not_connected)
            service in expired -> stringResource(Res.string.scrobble_expired)
            pending > 0 -> stringResource(Res.string.scrobble_connected, account.user) + " · " + stringResource(Res.string.scrobble_waiting, pending)
            else -> stringResource(Res.string.scrobble_connected, account.user)
        }
        Row(
            Modifier.fillMaxWidth().padding(start = DesignSpacing.SettingsRowHorizontal, end = 8.dp, top = 6.dp, bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SourceBadge(service.brand, Symbols.Outlined.GraphicEq, BadgeFamily.Service)
            Column(Modifier.weight(1f)) {
                Text(service.label, style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = DesignColors.Ink))
                Text(
                    status,
                    style = TextStyle(fontSize = 12.sp, color = if (service in expired) DesignColors.Accent else DesignColors.InkSecondary),
                    modifier = Modifier.padding(top = DesignSpacing.Space2),
                )
            }
            if (account != null && service !in expired) {
                TextButton(onClick = { scope.launch { scrobbling.disconnect(service) } }) {
                    Text(stringResource(Res.string.scrobble_disconnect), color = DesignColors.InkSecondary)
                }
            } else {
                TextButton(onClick = { connecting = service }) { Text(stringResource(Res.string.scrobble_connect), color = DesignColors.Accent) }
            }
        }
    }
    val youtube by scrobbling.youtube.collectAsState()
    Row(
        Modifier.fillMaxWidth().clickable { scope.launch { scrobbling.setYoutube(!youtube) } }
            .padding(horizontal = DesignSpacing.SettingsRowHorizontal, vertical = DesignSpacing.SettingsRowVertical),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(Res.string.scrobble_youtube), style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = DesignColors.Ink))
            Text(
                stringResource(Res.string.scrobble_youtube_hint),
                style = TextStyle(fontSize = 12.sp, color = DesignColors.InkSecondary),
                modifier = Modifier.padding(top = DesignSpacing.Space2),
            )
        }
        CompactSwitch(youtube)
    }
    connecting?.let { service ->
        ConnectDialog(graph, scrobbling, service, previous = accounts[service], onDone = { connecting = null })
    }
}

@Composable
private fun ConnectDialog(graph: AppGraph, scrobbling: Scrobbling, service: ScrobbleService, previous: ScrobbleAccount?, onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current
    var user by remember { mutableStateOf(previous?.user.orEmpty()) }
    var password by remember { mutableStateOf("") }
    var apiKey by remember { mutableStateOf(previous?.apiKey.orEmpty()) }
    var apiSecret by remember { mutableStateOf(previous?.apiSecret.orEmpty()) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val tokenOnly = service == ScrobbleService.ListenBrainz
    val ready = !busy && password.isNotBlank() && (tokenOnly || user.isNotBlank()) &&
        (service != ScrobbleService.LastFm || (apiKey.isNotBlank() && apiSecret.isNotBlank()))

    fun submit() {
        if (!ready) return
        busy = true
        error = null
        scope.launch {
            try {
                scrobbling.connect(service, user.trim(), password.trim(), apiKey.trim(), apiSecret.trim())
                onDone()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                graph.logger?.fork("scrobbling", mapOf("service" to service.id))?.log(Logger.Level.WARN, "connecting a scrobbling account failed", e)
                error = when (e) {
                    is ScrobbleAuthException -> getString(if (e.keyRejected) Res.string.scrobble_bad_key else Res.string.scrobble_wrong_credentials)
                    is IOException -> getString(Res.string.scrobble_network)
                    else -> errorText(e.errorCode() ?: CONNECT_FAILED).load()
                }
            } finally {
                busy = false
            }
        }
    }

    AppAlertDialog(
        onDismissRequest = onDone,
        title = { Text(service.label) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (tokenOnly) {
                    Text(stringResource(Res.string.scrobble_token_hint), style = TextStyle(fontSize = 13.sp, color = DesignColors.InkSecondary))
                    TextButton(onClick = { uriHandler.openUri("https://listenbrainz.org/settings/") }) {
                        Text(stringResource(Res.string.scrobble_token_link), color = DesignColors.Accent)
                    }
                    AppTextField(password, { password = it }, stringResource(Res.string.scrobble_token), Modifier.fillMaxWidth())
                } else {
                    if (service == ScrobbleService.LastFm) {
                        Text(stringResource(Res.string.scrobble_lastfm_key_hint), style = TextStyle(fontSize = 13.sp, color = DesignColors.InkSecondary))
                        TextButton(onClick = { uriHandler.openUri("https://www.last.fm/api/account/create") }) {
                            Text(stringResource(Res.string.scrobble_lastfm_key_link), color = DesignColors.Accent)
                        }
                        AppTextField(apiKey, { apiKey = it }, stringResource(Res.string.scrobble_api_key), Modifier.fillMaxWidth())
                        AppTextField(apiSecret, { apiSecret = it }, stringResource(Res.string.scrobble_api_secret), Modifier.fillMaxWidth())
                    }
                    AppTextField(user, { user = it }, stringResource(Res.string.scrobble_username), Modifier.fillMaxWidth())
                    AppTextField(
                        password,
                        { password = it },
                        stringResource(Res.string.scrobble_password),
                        Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        visualTransformation = PasswordVisualTransformation(),
                    )
                }
                error?.let { Text(it, style = TextStyle(fontSize = 13.sp, color = DesignColors.Accent)) }
            }
        },
        confirmButton = {
            TextButton(enabled = ready, onClick = ::submit) {
                if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text(stringResource(Res.string.scrobble_connect))
            }
        },
        dismissButton = { TextButton(onClick = onDone) { Text(stringResource(Res.string.dialog_cancel)) } },
    )
}

private const val CONNECT_FAILED = "E97001"

private val ScrobbleService.brand: BrandIcon?
    get() = when (this) {
        ScrobbleService.LastFm -> BrandIcons.LastFm
        ScrobbleService.ListenBrainz -> BrandIcons.ListenBrainz
        ScrobbleService.LibreFm -> null
    }
