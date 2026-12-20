package io.sonora.source.server

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import io.sonora.core.design.LocalSonoraPages
import io.sonora.core.design.LocalSonoraWidgets
import io.sonora.core.design.ServerAccountFormSlot
import io.sonora.core.design.SettingsSearchItem
import io.sonora.core.design.settingsHighlight
import io.sonora.core.spi.server.ServerAccount
import io.sonora.core.spi.server.ServerKind
import io.sonora.core.spi.server.ServerSource
import io.sonora.source.server.resources.Res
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
import org.jetbrains.compose.resources.stringResource
import projectcommon.net.ServerTrust
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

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

    @Composable
    override fun searchItems(account: ServerAccount): List<SettingsSearchItem> = serverSearchItems(account)
}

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
    var cleartextSince by remember { mutableStateOf(editing?.cleartextSince ?: 0L) }
    var cleartextFor by remember { mutableStateOf(editing?.cleartextKey().orEmpty()) }
    var plainPassword by remember { mutableStateOf(editing?.plainPassword == true) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var question by remember { mutableStateOf<SecurityQuestion?>(null) }
    val scope = rememberCoroutineScope()

    fun draft(): ServerAccount {
        val account = ServerAccount(
            kind, normalizeBaseUrl(url), user, password,
            id = editing?.id.orEmpty(),
            name = name.trim(),
            localUrl = localUrl.takeIf { it.isNotBlank() }?.let(::normalizeBaseUrl).orEmpty(),
            homeWifi = homeNetworks(homeWifi),
            autoLocal = autoLocal && localUrl.isNotBlank(),
            shareUrl = shareUrl.takeIf { it.isNotBlank() && kind != ServerKind.WebDav }?.let(::normalizeBaseUrl).orEmpty(),
            plainPassword = kind == ServerKind.Subsonic && plainPassword,
        )
        return if (account.usesPublicHttp() && cleartextFor == account.cleartextKey()) account.copy(cleartextSince = cleartextSince) else account
    }

    fun agreeToCleartext(account: ServerAccount): ServerAccount {
        cleartextSince = nowMs()
        cleartextFor = account.cleartextKey()
        return account.copy(cleartextSince = cleartextSince)
    }

    fun submit(account: ServerAccount) {
        question = null
        if (account.usesPublicHttp() && account.cleartextSince == 0L) {
            question = SecurityQuestion.Cleartext(account)
            return
        }
        busy = true
        error = null
        scope.launch {
            try {
                directory.signIn(account)
                onSignedIn(account)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                question = securityQuestion(account, e)
                if (question == null) error = signInErrorText(e)
            } finally {
                busy = false
            }
        }
    }

    fun submitOverHttps(account: ServerAccount) {
        val secure = account.withHttps()
        url = secure.baseUrl
        if (localUrl.isNotBlank()) localUrl = secure.localUrl
        submit(secure)
    }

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
        widgets.TextField(
            value = url,
            onValueChange = { url = it.trim() },
            label = stringResource(Res.string.nd_server_url),
            modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            visualTransformation = VisualTransformation.None,
            placeholder = stringResource(Res.string.nd_server_url_hint),
            supporting = null,
            enabled = true,
        )
        widgets.TextField(
            value = user,
            onValueChange = { user = it.trim() },
            label = stringResource(Res.string.nd_username),
            modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions.Default,
            visualTransformation = VisualTransformation.None,
            placeholder = null,
            supporting = null,
            enabled = true,
        )
        widgets.TextField(
            value = password,
            onValueChange = { password = it },
            label = stringResource(Res.string.nd_password),
            modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            visualTransformation = PasswordVisualTransformation(),
            placeholder = null,
            supporting = null,
            enabled = true,
        )
        widgets.TextField(
            value = name,
            onValueChange = { name = it },
            label = stringResource(Res.string.server_name_optional),
            modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions.Default,
            visualTransformation = VisualTransformation.None,
            placeholder = null,
            supporting = null,
            enabled = true,
        )
        if (kind != ServerKind.WebDav) {
            widgets.TextField(
                value = shareUrl,
                onValueChange = { shareUrl = it.trim() },
                label = stringResource(Res.string.server_share_url),
                modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                visualTransformation = VisualTransformation.None,
                placeholder = stringResource(Res.string.server_share_url_placeholder),
                supporting = stringResource(Res.string.server_share_url_hint),
                enabled = true,
            )
        }
        Text(stringResource(Res.string.server_home_title), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
        Row(
            Modifier.fillMaxWidth().settingsHighlight(stringResource(Res.string.server_home_auto))
                .toggleable(value = autoLocal, role = Role.Switch) { autoLocal = it },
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
            widgets.TextField(
                value = localUrl,
                onValueChange = { localUrl = it.trim() },
                label = stringResource(Res.string.server_home_url),
                modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                visualTransformation = VisualTransformation.None,
                placeholder = stringResource(Res.string.server_home_url_hint),
                supporting = null,
                enabled = true,
            )
            HomeNetworkFields(homeWifi) { homeWifi = it }
            Text(stringResource(Res.string.server_home_probe_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (editing != null && url.isNotBlank()) {
            val current = draft()
            ServerSecuritySection(
                url = current.baseUrl,
                publicHttp = current.usesPublicHttp(),
                cleartextSince = current.cleartextSince,
                onCleartext = { allowed -> if (allowed) agreeToCleartext(current) else cleartextSince = 0L },
                takesPassword = kind == ServerKind.Subsonic,
                plainPassword = plainPassword,
                onPlainPassword = { plainPassword = it },
            )
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        widgets.FormActions(
            confirmLabel = stringResource(if (editing == null) Res.string.nd_sign_in else Res.string.server_edit_save),
            onCancel = onCancel,
            busy = busy,
            enabled = !busy && url.isNotEmpty() && (kind == ServerKind.WebDav || (user.isNotEmpty() && password.isNotEmpty())),
            onConfirm = { submit(draft()) },
        )
    }

    when (val asked = question) {
        null -> Unit
        is SecurityQuestion.Cleartext -> CleartextSheet(
            asked.account.baseUrl,
            onDismiss = { question = null },
            onHttps = { submitOverHttps(asked.account) },
            onConnect = { submit(agreeToCleartext(asked.account)) },
        )
        is SecurityQuestion.Certificate -> CertificateSheet(
            asked.presented,
            asked.known,
            onDismiss = { question = null },
            onTrust = {
                ServerTrust.trust(asked.presented, only = asked.known?.only == true)
                submit(asked.account)
            },
        )
        is SecurityQuestion.Password -> PasswordSheet(
            asked.account.baseUrl,
            asked.allowedHere,
            onDismiss = { question = null },
            onHttps = { submitOverHttps(asked.account) },
            onSend = {
                plainPassword = true
                submit(asked.account.copy(plainPassword = true))
            },
        )
    }
}

@OptIn(ExperimentalTime::class)
private fun nowMs(): Long = Clock.System.now().toEpochMilliseconds()
