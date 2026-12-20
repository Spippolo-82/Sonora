package io.sonora.source.server

import androidx.compose.runtime.Composable
import io.sonora.core.design.SettingsSearchItem
import io.sonora.core.spi.server.ServerAccount
import io.sonora.core.spi.server.ServerKind
import io.sonora.source.server.resources.Res
import io.sonora.source.server.resources.nd_password
import io.sonora.source.server.resources.nd_server_url
import io.sonora.source.server.resources.nd_username
import io.sonora.source.server.resources.server_cert_only
import io.sonora.source.server.resources.server_cert_only_hint
import io.sonora.source.server.resources.server_cert_title
import io.sonora.source.server.resources.server_cleartext_title
import io.sonora.source.server.resources.server_home_auto
import io.sonora.source.server.resources.server_home_auto_hint
import io.sonora.source.server.resources.server_home_networks
import io.sonora.source.server.resources.server_home_networks_hint
import io.sonora.source.server.resources.server_home_title
import io.sonora.source.server.resources.server_home_url
import io.sonora.source.server.resources.server_name_optional
import io.sonora.source.server.resources.server_password_row
import io.sonora.source.server.resources.server_password_row_hint
import io.sonora.source.server.resources.server_security
import io.sonora.source.server.resources.server_share_url
import io.sonora.source.server.resources.server_share_url_hint
import org.jetbrains.compose.resources.stringResource
import projectcommon.net.ServerTrust

/** What [ServerAccountForm] shows when it edits [account], as a search of the settings finds it. */
@Composable
internal fun serverSearchItems(account: ServerAccount): List<SettingsSearchItem> {
    val home = stringResource(Res.string.server_home_title)
    val security = stringResource(Res.string.server_security)
    return buildList {
        add(SettingsSearchItem(stringResource(Res.string.nd_server_url)))
        add(SettingsSearchItem(stringResource(Res.string.nd_username)))
        add(SettingsSearchItem(stringResource(Res.string.nd_password)))
        add(SettingsSearchItem(stringResource(Res.string.server_name_optional)))
        if (account.kind != ServerKind.WebDav) {
            add(SettingsSearchItem(stringResource(Res.string.server_share_url), stringResource(Res.string.server_share_url_hint)))
        }
        add(SettingsSearchItem(stringResource(Res.string.server_home_auto), stringResource(Res.string.server_home_auto_hint), listOf(home)))
        if (account.autoLocal) {
            add(SettingsSearchItem(stringResource(Res.string.server_home_url), keywords = listOf(home)))
            add(SettingsSearchItem(stringResource(Res.string.server_home_networks), stringResource(Res.string.server_home_networks_hint), listOf(home)))
        }
        if (ServerTrust.endpointOf(account.baseUrl) != null) {
            add(SettingsSearchItem(stringResource(Res.string.server_cert_title), keywords = listOf(security)))
            add(SettingsSearchItem(stringResource(Res.string.server_cert_only), stringResource(Res.string.server_cert_only_hint), listOf(security)))
        }
        if (account.usesPublicHttp()) add(SettingsSearchItem(stringResource(Res.string.server_cleartext_title), keywords = listOf(security)))
        if (account.kind == ServerKind.Subsonic) {
            add(SettingsSearchItem(stringResource(Res.string.server_password_row), stringResource(Res.string.server_password_row_hint), listOf(security)))
        }
    }
}
