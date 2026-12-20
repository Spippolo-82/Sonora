package io.sonora.ui.settings.search

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.graphics.vector.ImageVector
import io.ymusic.ui.AppGraph
import io.ymusic.ui.backup.backupCipher
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.backup_export
import io.ymusic.ui.resources.backup_export_hint
import io.ymusic.ui.resources.backup_restore
import io.ymusic.ui.resources.backup_restore_hint
import io.ymusic.ui.resources.backup_section
import io.ymusic.ui.resources.settings_link_devices
import io.ymusic.ui.resources.settings_link_devices_hint
import io.ymusic.ui.resources.settings_receive_accounts
import io.ymusic.ui.resources.settings_receive_accounts_hint
import io.ymusic.ui.resources.settings_section_devices
import io.ymusic.ui.resources.settings_send_accounts
import io.ymusic.ui.resources.settings_send_accounts_hint
import io.ymusic.ui.resources.sync_now
import io.ymusic.ui.resources.sync_now_hint
import io.ymusic.ui.resources.sync_section
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** The Sources page's own groups under its sources (sync, devices, backup), shown as that page shows them. */
@Composable
internal fun sourcesPageHits(graph: AppGraph, page: String, icon: ImageVector, sep: String): List<SettingsHit> = buildList {
    @Composable
    fun group(section: StringResource, rows: List<Pair<StringResource, StringResource>>) {
        val name = stringResource(section)
        add(SettingsHit(page, name, null, icon, SettingsTarget.Sources(name), fromSources = true))
        rows.forEach { (title, hint) ->
            val text = stringResource(title)
            add(SettingsHit(page + sep + name, text, stringResource(hint), icon, SettingsTarget.Sources(text), fromSources = true))
        }
    }
    group(Res.string.sync_section, listOf(Res.string.sync_now to Res.string.sync_now_hint))
    val connect = graph.accountLink.collectAsState().value
    if (graph.api != null && graph.exportSessionCookies != null && graph.confirmDeviceOwner != null && graph.scanQrCode != null) {
        group(Res.string.settings_section_devices, listOf(Res.string.settings_link_devices to Res.string.settings_link_devices_hint))
    } else if (connect != null) {
        group(
            Res.string.settings_section_devices,
            listOf(
                Res.string.settings_send_accounts to Res.string.settings_send_accounts_hint,
                Res.string.settings_receive_accounts to Res.string.settings_receive_accounts_hint,
            ),
        )
    }
    if (backupCipher != null && (graph.createDocument != null || graph.openDocument != null)) {
        group(
            Res.string.backup_section,
            listOf(Res.string.backup_export to Res.string.backup_export_hint, Res.string.backup_restore to Res.string.backup_restore_hint),
        )
    }
}
