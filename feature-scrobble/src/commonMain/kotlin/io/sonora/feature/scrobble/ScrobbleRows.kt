package io.sonora.feature.scrobble

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import io.sonora.core.design.LinkedServiceSlot
import io.sonora.core.design.SettingsSearchItem
import io.sonora.core.design.SonoraTheme
import io.sonora.core.design.settingsHighlight
import io.sonora.core.spi.ScrobbleAccount
import io.sonora.core.spi.ScrobbleService
import io.sonora.feature.scrobble.resources.Res
import io.sonora.feature.scrobble.resources.scrobble_api_key
import io.sonora.feature.scrobble.resources.scrobble_api_secret
import io.sonora.feature.scrobble.resources.scrobble_bad_key
import io.sonora.feature.scrobble.resources.scrobble_connect
import io.sonora.feature.scrobble.resources.scrobble_connected
import io.sonora.feature.scrobble.resources.scrobble_disconnect
import io.sonora.feature.scrobble.resources.scrobble_expired
import io.sonora.feature.scrobble.resources.scrobble_extension
import io.sonora.feature.scrobble.resources.scrobble_lastfm_key_hint
import io.sonora.feature.scrobble.resources.scrobble_lastfm_key_link
import io.sonora.feature.scrobble.resources.scrobble_network
import io.sonora.feature.scrobble.resources.scrobble_not_connected
import io.sonora.feature.scrobble.resources.scrobble_password
import io.sonora.feature.scrobble.resources.scrobble_token
import io.sonora.feature.scrobble.resources.scrobble_token_hint
import io.sonora.feature.scrobble.resources.scrobble_token_link
import io.sonora.feature.scrobble.resources.scrobble_username
import io.sonora.feature.scrobble.resources.scrobble_waiting
import io.sonora.feature.scrobble.resources.scrobble_wrong_credentials
import io.sonora.feature.scrobble.resources.scrobble_youtube
import io.sonora.feature.scrobble.resources.scrobble_youtube_hint
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import okio.IOException
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import projectcommon.error.errorCode

/** The Sources page's scrobbling rows. */
internal class ScrobbleRowsSlot(private val scrobbling: Scrobbling, private val log: Logger?) : LinkedServiceSlot {
    override val id = "scrobble"
    override val ownerId = SCROBBLE_FEATURE

    @Composable
    override fun Content() = ScrobbleRows(scrobbling, log)

    @Composable
    override fun searchItems(): List<SettingsSearchItem> {
        val scrobble = stringResource(Res.string.scrobble_extension)
        return ScrobbleService.entries.map { SettingsSearchItem(it.label, keywords = listOf(scrobble)) } +
            SettingsSearchItem(stringResource(Res.string.scrobble_youtube), stringResource(Res.string.scrobble_youtube_hint), listOf(scrobble))
    }
}

/** One row per service, and whether YouTube videos count. */
@Composable
private fun ScrobbleRows(scrobbling: Scrobbling, log: Logger?) {
    val spacing = SonoraTheme.spacing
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
            Modifier.fillMaxWidth().settingsHighlight(service.label).padding(start = spacing.settingsRowHorizontal, end = 8.dp, top = 6.dp, bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ServiceBadge(service)
            Column(Modifier.weight(1f)) {
                Text(service.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                Text(
                    status,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (service in expired) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = spacing.xxs),
                )
            }
            if (account != null && service !in expired) {
                TextButton(onClick = { scope.launch { scrobbling.disconnect(service) } }) {
                    Text(stringResource(Res.string.scrobble_disconnect), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                TextButton(onClick = { connecting = service }) { Text(stringResource(Res.string.scrobble_connect)) }
            }
        }
    }
    val youtube by scrobbling.youtube.collectAsState()
    Row(
        Modifier.fillMaxWidth().settingsHighlight(stringResource(Res.string.scrobble_youtube)).clickable { scope.launch { scrobbling.setYoutube(!youtube) } }
            .padding(horizontal = spacing.settingsRowHorizontal, vertical = spacing.settingsRowVertical),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(Res.string.scrobble_youtube), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
            Text(
                stringResource(Res.string.scrobble_youtube_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = spacing.xxs),
            )
        }
        SonoraTheme.widgets.Switch(youtube, null)
    }
    connecting?.let { service ->
        ConnectDialog(scrobbling, service, previous = accounts[service], log = log, onDone = { connecting = null })
    }
}

/** The service's logo in its own colors on the organic shape that marks a service. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ServiceBadge(service: ScrobbleService) {
    val size = 40.dp
    Box(
        Modifier.size(size).clip(SonoraTheme.shapes.organic.service.toShape()).background(MaterialTheme.colorScheme.secondaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        val logo = service.logo
        if (logo != null) {
            Image(logo, null, Modifier.size(size * LOGO_SCALE))
        } else {
            Icon(GraphicEq, null, Modifier.size(size * LOGO_SCALE), tint = MaterialTheme.colorScheme.onSecondaryContainer)
        }
    }
}

@Composable
private fun ConnectDialog(scrobbling: Scrobbling, service: ScrobbleService, previous: ScrobbleAccount?, log: Logger?, onDone: () -> Unit) {
    val widgets = SonoraTheme.widgets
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
                log?.fork("scrobbling", mapOf("service" to service.id))?.log(Logger.Level.WARN, "connecting a scrobbling account failed", e)
                error = when (e) {
                    is ScrobbleAuthException -> getString(if (e.keyRejected) Res.string.scrobble_bad_key else Res.string.scrobble_wrong_credentials)
                    is IOException -> getString(Res.string.scrobble_network)
                    else -> widgets.errorMessage(e.errorCode() ?: CONNECT_FAILED)
                }
            } finally {
                busy = false
            }
        }
    }

    @Composable
    fun field(value: String, onChange: (String) -> Unit, label: String, secret: Boolean = false) = widgets.TextField(
        value,
        onChange,
        label,
        Modifier.fillMaxWidth(),
        if (secret) KeyboardOptions(keyboardType = KeyboardType.Password) else KeyboardOptions.Default,
        if (secret) PasswordVisualTransformation() else VisualTransformation.None,
    )

    widgets.AlertDialog(
        onDismissRequest = onDone,
        confirmButton = {
            widgets.PrimaryButton(stringResource(Res.string.scrobble_connect), enabled = ready, onClick = ::submit)
        },
        dismissButton = { widgets.CancelButton(onDone) },
        title = { Text(service.label) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (tokenOnly) {
                    Text(stringResource(Res.string.scrobble_token_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TextButton(onClick = { uriHandler.openUri("https://listenbrainz.org/settings/") }) {
                        Text(stringResource(Res.string.scrobble_token_link))
                    }
                    field(password, { password = it }, stringResource(Res.string.scrobble_token))
                } else {
                    if (service == ScrobbleService.LastFm) {
                        Text(stringResource(Res.string.scrobble_lastfm_key_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        TextButton(onClick = { uriHandler.openUri("https://www.last.fm/api/account/create") }) {
                            Text(stringResource(Res.string.scrobble_lastfm_key_link))
                        }
                        field(apiKey, { apiKey = it }, stringResource(Res.string.scrobble_api_key))
                        field(apiSecret, { apiSecret = it }, stringResource(Res.string.scrobble_api_secret))
                    }
                    field(user, { user = it }, stringResource(Res.string.scrobble_username))
                    field(password, { password = it }, stringResource(Res.string.scrobble_password), secret = true)
                }
                error?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error) }
                if (busy) widgets.LoadingIndicator(Modifier.size(32.dp).align(Alignment.CenterHorizontally))
            }
        },
    )
}

private const val CONNECT_FAILED = "E97001"
private const val LOGO_SCALE = 0.5f
