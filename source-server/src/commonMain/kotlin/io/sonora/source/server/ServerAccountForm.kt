package io.sonora.source.server

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import io.sonora.core.design.LocalSonoraPages
import io.sonora.core.design.LocalSonoraWidgets
import io.sonora.core.design.ServerAccountFormSlot
import io.sonora.core.spi.server.ServerAccount
import io.sonora.core.spi.server.ServerAuthException
import io.sonora.core.spi.server.ServerKind
import io.sonora.core.spi.server.ServerSource
import io.sonora.source.server.resources.Res
import io.sonora.source.server.resources.nd_bad_credentials
import io.sonora.source.server.resources.nd_connection_error
import io.sonora.source.server.resources.nd_password
import io.sonora.source.server.resources.nd_server_url
import io.sonora.source.server.resources.nd_server_url_hint
import io.sonora.source.server.resources.nd_sign_in
import io.sonora.source.server.resources.nd_username
import io.sonora.source.server.resources.server_edit_save
import io.sonora.source.server.resources.server_edit_title
import io.sonora.source.server.resources.server_home_auto
import io.sonora.source.server.resources.server_home_auto_hint
import io.sonora.source.server.resources.server_home_probe_hint
import io.sonora.source.server.resources.server_home_title
import io.sonora.source.server.resources.server_home_url
import io.sonora.source.server.resources.server_home_url_hint
import io.sonora.source.server.resources.server_home_wifi
import io.sonora.source.server.resources.server_home_wifi_current
import io.sonora.source.server.resources.server_home_wifi_hint
import io.sonora.source.server.resources.server_home_wifi_unreadable
import io.sonora.source.server.resources.server_kind
import io.sonora.source.server.resources.server_login_title
import io.sonora.source.server.resources.server_name_optional
import io.sonora.source.server.resources.server_plex_hint
import io.sonora.source.server.resources.server_share_url
import io.sonora.source.server.resources.server_share_url_hint
import io.sonora.source.server.resources.server_share_url_placeholder
import io.sonora.source.server.resources.server_webdav_hint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

internal class ServerAccountFormSlotImpl(private val directory: ServerDirectory) : ServerAccountFormSlot {
    override val id: String = "server.account-form"
    override val ownerId: String = ServerSource.SOURCE_TYPE

    @Composable
    override fun Content(
        editing: ServerAccount?,
        newKind: ServerKind?,
        kindIcon: (ServerKind) -> ImageVector,
        onCancel: (() -> Unit)?,
        onSignedIn: suspend (ServerAccount) -> Unit,
    ) = ServerAccountForm(directory, editing, newKind, kindIcon, onCancel, onSignedIn)
}

/** What went wrong, in the words the form shows. */
private fun errorText(error: Throwable): StringResource =
    if (error is ServerAuthException) Res.string.nd_bad_credentials else Res.string.nd_connection_error

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ServerAccountForm(
    directory: ServerDirectory,
    editing: ServerAccount?,
    newKind: ServerKind?,
    kindIcon: (ServerKind) -> ImageVector,
    onCancel: (() -> Unit)?,
    onSignedIn: suspend (ServerAccount) -> Unit,
) {
    val widgets = LocalSonoraWidgets.current
    val last = remember(directory) { directory.store.lastServer() }
    var kind by remember { mutableStateOf(editing?.kind ?: newKind ?: last.first) }
    var url by remember { mutableStateOf(editing?.baseUrl ?: last.second) }
    var user by remember { mutableStateOf(editing?.username ?: last.third) }
    var password by remember { mutableStateOf(editing?.password.orEmpty()) }
    var name by remember { mutableStateOf(editing?.name.orEmpty()) }
    var autoLocal by remember { mutableStateOf(editing?.autoLocal == true) }
    var localUrl by remember { mutableStateOf(editing?.localUrl.orEmpty()) }
    var shareUrl by remember { mutableStateOf(editing?.shareUrl.orEmpty()) }
    var homeWifi by remember { mutableStateOf(editing?.homeWifi.orEmpty().joinToString(", ")) }
    var wifiUnreadable by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<StringResource?>(null) }
    val scope = rememberCoroutineScope()

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp).padding(bottom = LocalSonoraPages.current.miniPlayerInset()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            stringResource(if (editing == null) Res.string.server_login_title else Res.string.server_edit_title),
            style = MaterialTheme.typography.headlineSmall,
        )
        Text(stringResource(Res.string.server_kind), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ServerKind.entries.forEach { k -> widgets.Chip(k.label, selected = k == kind, icon = kindIcon(k)) { kind = k } }
        }
        if (kind == ServerKind.Plex) {
            Text(stringResource(Res.string.server_plex_hint), style = MaterialTheme.typography.bodySmall)
        }
        if (kind == ServerKind.WebDav) {
            Text(stringResource(Res.string.server_webdav_hint), style = MaterialTheme.typography.bodySmall)
        }
        OutlinedTextField(
            value = url,
            onValueChange = { url = it.trim() },
            label = { Text(stringResource(Res.string.nd_server_url)) },
            placeholder = { Text(stringResource(Res.string.nd_server_url_hint)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = user,
            onValueChange = { user = it.trim() },
            label = { Text(stringResource(Res.string.nd_username)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text(stringResource(Res.string.nd_password)) },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text(stringResource(Res.string.server_name_optional)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        if (kind != ServerKind.WebDav) {
            OutlinedTextField(
                value = shareUrl,
                onValueChange = { shareUrl = it.trim() },
                label = { Text(stringResource(Res.string.server_share_url)) },
                placeholder = { Text(stringResource(Res.string.server_share_url_placeholder)) },
                supportingText = { Text(stringResource(Res.string.server_share_url_hint)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Text(stringResource(Res.string.server_home_title), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
        Row(
            Modifier.fillMaxWidth().toggleable(value = autoLocal, role = Role.Switch) { autoLocal = it },
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(Res.string.server_home_auto), style = MaterialTheme.typography.bodyLarge)
                Text(stringResource(Res.string.server_home_auto_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            widgets.Switch(autoLocal, null)
        }
        if (autoLocal) {
            OutlinedTextField(
                value = localUrl,
                onValueChange = { localUrl = it.trim() },
                label = { Text(stringResource(Res.string.server_home_url)) },
                placeholder = { Text(stringResource(Res.string.server_home_url_hint)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                modifier = Modifier.fillMaxWidth(),
            )
            if (HomeNetwork.namesWifi) {
                OutlinedTextField(
                    value = homeWifi,
                    onValueChange = { homeWifi = it },
                    label = { Text(stringResource(Res.string.server_home_wifi)) },
                    supportingText = { Text(stringResource(Res.string.server_home_wifi_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedButton(onClick = {
                    scope.launch {
                        val current = if (HomeNetwork.requestAccess()) HomeNetwork.wifiName() else null
                        wifiUnreadable = current == null
                        if (current != null && current !in homeWifiNames(homeWifi)) {
                            homeWifi = (homeWifiNames(homeWifi) + current).joinToString(", ")
                        }
                    }
                }) {
                    Icon(HomeIcon, null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(Res.string.server_home_wifi_current))
                }
                if (wifiUnreadable) {
                    Text(stringResource(Res.string.server_home_wifi_unreadable), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
            Text(stringResource(Res.string.server_home_probe_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        error?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
        widgets.FormActions(
            confirmLabel = stringResource(if (editing == null) Res.string.nd_sign_in else Res.string.server_edit_save),
            onCancel = onCancel,
            busy = busy,
            enabled = !busy && url.isNotEmpty() && (kind == ServerKind.WebDav || (user.isNotEmpty() && password.isNotEmpty())),
            onConfirm = {
                busy = true
                error = null
                val account = ServerAccount(
                    kind, normalizeBaseUrl(url), user, password,
                    id = editing?.id.orEmpty(),
                    name = name.trim(),
                    localUrl = localUrl.takeIf { it.isNotBlank() }?.let(::normalizeBaseUrl).orEmpty(),
                    homeWifi = homeWifiNames(homeWifi),
                    autoLocal = autoLocal && localUrl.isNotBlank(),
                    shareUrl = shareUrl.takeIf { it.isNotBlank() && kind != ServerKind.WebDav }?.let(::normalizeBaseUrl).orEmpty(),
                )
                scope.launch {
                    try {
                        directory.signIn(account)
                        onSignedIn(account)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        error = errorText(e)
                    } finally {
                        busy = false
                    }
                }
            },
        )
    }
}

private fun homeWifiNames(text: String): List<String> = text.split(',').map { it.trim() }.filter { it.isNotEmpty() }.distinct()
