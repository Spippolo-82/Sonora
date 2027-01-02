package io.sonora.ui.settings.search

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.vector.ImageVector
import io.sonora.core.design.ExtensionOption
import io.sonora.core.design.ExtensionSlot
import io.sonora.core.design.LinkedServiceSlot
import io.sonora.core.design.ServerAccountFormSlot
import io.sonora.core.design.collectSlots
import io.sonora.core.spi.server.ServerAccount
import io.ymusic.settings.flow
import io.ymusic.settings.put
import io.ymusic.ui.AppGraph
import io.ymusic.ui.DrawerSource
import io.ymusic.ui.SettingsPage
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.section_settings
import io.ymusic.ui.resources.section_sources
import io.ymusic.ui.resources.settings_page_extensions
import io.ymusic.ui.resources.source_add_title
import io.ymusic.ui.resources.sources_linked
import io.ymusic.ui.resources.sources_music
import io.ymusic.ui.serverSourceKey
import kotlinx.coroutines.flow.StateFlow
import org.jetbrains.compose.resources.stringResource

/** Where a result leads: a Settings page, the Sources page, or a server's form; [highlight] is the row to point out. */
internal sealed interface SettingsTarget {
    val highlight: String?

    data class Page(val page: SettingsPage, override val highlight: String?) : SettingsTarget

    data class Sources(override val highlight: String?) : SettingsTarget

    data class Server(val accountId: String, override val highlight: String?) : SettingsTarget
}

/** A switch a result flips in place. */
internal class HitToggle(val checked: StateFlow<Boolean>, val set: suspend (Boolean) -> Unit)

/** One result: [path] is where the row lives, [fromSources] puts it under "In sources". */
internal class SettingsHit(
    val path: String,
    val title: String,
    val summary: String?,
    val icon: ImageVector,
    val target: SettingsTarget,
    val fromSources: Boolean = false,
    val toggle: HitToggle? = null,
    val keywords: List<String> = emptyList(),
) {
    internal val titleText = searchable(title)
    internal val text = searchable(listOfNotNull(title, summary, path, *keywords.toTypedArray()).joinToString(" "))
}

/** Everything a search of the settings can find, for the pages, the features and the sources the app has now. */
@Composable
internal fun rememberSettingsHits(graph: AppGraph, sources: List<DrawerSource>, servers: List<ServerAccount>): List<SettingsHit> = buildList {
    val sep = " › "
    val pageTitles = SettingsPage.entries.associateWith { stringResource(it.title) }
    val settings = stringResource(Res.string.section_settings)
    SettingsPage.entries.forEach { page ->
        add(SettingsHit(settings, pageTitles.getValue(page), stringResource(page.hint), page.icon, SettingsTarget.Page(page, null)))
    }
    SettingsCatalog.filter { it.shown(graph) }.forEach { row ->
        val title = stringResource(row.title)
        val section = row.section?.let { stringResource(it) }?.takeIf { it != title }
        add(
            SettingsHit(
                path = listOfNotNull(pageTitles.getValue(row.page), section).joinToString(sep),
                title = title,
                summary = row.hint?.let { stringResource(it) },
                icon = row.page.icon,
                target = SettingsTarget.Page(row.page, title),
                toggle = row.toggle?.let { setting -> HitToggle(graph.settings.flow(setting)) { graph.settings.put(setting, it) } },
            ),
        )
    }
    val extensionsPage = stringResource(Res.string.settings_page_extensions)
    val extensions by graph.core.uiExtensions.collectSlots<ExtensionSlot>()
    extensions.forEach { extension ->
        val name = stringResource(extension.title)
        val icon = extension.icon ?: SettingsPage.Extensions.icon
        add(
            SettingsHit(
                extensionsPage,
                name,
                stringResource(extension.summary),
                icon,
                SettingsTarget.Page(SettingsPage.Extensions, name),
                toggle = HitToggle(extension.enabled) { extension.setEnabled(it) },
            ),
        )
        val on by extension.enabled.collectAsState()
        if (on) extension.options.forEach { option ->
            val title = stringResource(option.title)
            val switch = option as? ExtensionOption.Switch
            add(
                SettingsHit(
                    extensionsPage + sep + name,
                    title,
                    switch?.summary?.let { stringResource(it) },
                    icon,
                    SettingsTarget.Page(SettingsPage.Extensions, title),
                    toggle = switch?.let { HitToggle(it.checked, it.onChange) },
                ),
            )
        }
    }
    addAll(sourceHits(graph, sources, servers, sep))
}

@Composable
private fun sourceHits(graph: AppGraph, sources: List<DrawerSource>, servers: List<ServerAccount>, sep: String): List<SettingsHit> = buildList {
    val page = stringResource(Res.string.section_sources)
    val sourcesIcon = Symbols.Default.Tune
    val music = stringResource(Res.string.sources_music)
    sources.forEach { source ->
        add(SettingsHit(page + sep + music, source.title, source.subtitle, source.icon, SettingsTarget.Sources(source.title), fromSources = true))
    }
    val addSource = stringResource(Res.string.source_add_title)
    add(SettingsHit(page, addSource, null, sourcesIcon, SettingsTarget.Sources(addSource), fromSources = true))
    val linked = stringResource(Res.string.sources_linked)
    val services by graph.core.uiExtensions.collectSlots<LinkedServiceSlot>()
    services.forEach { slot ->
        slot.searchItems().forEach { item ->
            add(SettingsHit(page + sep + linked, item.title, item.summary, sourcesIcon, SettingsTarget.Sources(item.title), true, keywords = item.keywords))
        }
    }
    val form = graph.core.uiExtensions.collectSlots<ServerAccountFormSlot>().value.firstOrNull()
    if (form != null) {
        servers.forEach { account ->
            val source = sources.firstOrNull { it.key == serverSourceKey(account) }
            val name = source?.title ?: account.name.ifBlank { account.baseUrl }
            form.searchItems(account).forEach { item ->
                add(
                    SettingsHit(
                        page + sep + name,
                        item.title,
                        item.summary,
                        source?.icon ?: sourcesIcon,
                        SettingsTarget.Server(account.id, item.title),
                        fromSources = true,
                        keywords = item.keywords + name,
                    ),
                )
            }
        }
    }
    addAll(sourcesPageHits(graph, page, sourcesIcon, sep))
}

/** The hits whose every word of [query] is in their text, those with it all in the title first. */
internal fun List<SettingsHit>.matching(query: String): List<SettingsHit> {
    val words = searchable(query).split(' ').filter { it.isNotEmpty() }.map { it.compact() }
    if (words.isEmpty()) return emptyList()
    val found = filter { hit -> words.all { it in hit.text.compact() } }.distinctBy { it.path to it.title }
    return found.sortedBy { hit -> if (words.all { it in hit.titleText.compact() }) 0 else 1 }
}

private fun String.compact() = replace(" ", "")

/** Lower case, accents and punctuation gone, so "Wi-Fi", "wifi" and "WiFi" read alike. */
internal fun searchable(text: String): String = buildString(text.length) {
    text.lowercase().forEach { c ->
        val plain = ACCENTS[c] ?: c
        append(if (plain.isLetterOrDigit()) plain else ' ')
    }
}

private val ACCENTS: Map<Char, Char> = buildMap {
    "àáâäãå".forEach { put(it, 'a') }
    "èéêë".forEach { put(it, 'e') }
    "ìíîï".forEach { put(it, 'i') }
    "òóôöõ".forEach { put(it, 'o') }
    "ùúûü".forEach { put(it, 'u') }
    put('ç', 'c')
    put('ñ', 'n')
}
