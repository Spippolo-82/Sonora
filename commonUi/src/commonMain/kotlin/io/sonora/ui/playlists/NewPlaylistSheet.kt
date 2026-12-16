package io.sonora.ui.playlists

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.sonora.core.spi.PlaylistWriteCapability
import io.sonora.core.spi.YouTubeSource
import io.sonora.ui.widgets.ListTileSupportingStyle
import io.sonora.ui.widgets.NameCheck
import io.sonora.ui.widgets.NameSheet
import io.ymusic.ui.LocalYtPlaylistActions
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.picker_section_sonora
import io.ymusic.ui.resources.playlist_create_confirm
import io.ymusic.ui.resources.playlist_create_title
import io.ymusic.ui.resources.playlist_home_label
import io.ymusic.ui.resources.playlist_home_sonora_hint
import io.ymusic.ui.resources.playlist_home_source_hint
import io.ymusic.ui.resources.playlist_name_hint
import org.jetbrains.compose.resources.stringResource

/** Where a new playlist is kept: among Sonora's own, which take songs of any source, or on one source. */
internal sealed class PlaylistHome {
    abstract val key: String

    data object Sonora : PlaylistHome() {
        override val key get() = "sonora"
    }

    data class Source(val sourceType: String, val instanceId: String, val name: String) : PlaylistHome() {
        override val key get() = "$sourceType/$instanceId"
    }
}

/** The homes a new playlist of [songs] (none for an empty one) can have, Sonora first. */
@Composable
internal fun playlistHomes(adder: PlaylistAdder, songs: PlaylistSongs?): List<PlaylistHome> {
    val graph = adder.graph
    val signedInToYoutube = LocalYtPlaylistActions.current != null
    return remember(graph, songs, signedInToYoutube) {
        buildList {
            if (graph.mixedPlaylists != null) add(PlaylistHome.Sonora)
            graph.core.sources.sourcesWith<PlaylistWriteCapability>()
                .filter { it.sourceType != YouTubeSource.SOURCE_TYPE || signedInToYoutube }
                .filter { songs == null || songs.commonSource == "${it.sourceType}/${it.id}" }
                .forEach { add(PlaylistHome.Source(it.sourceType, it.id, it.displayName)) }
        }
    }
}

/** A new playlist's name and home; it is made holding [songs], or empty when there are none. */
@Composable
internal fun NewPlaylistSheet(adder: PlaylistAdder, songs: PlaylistSongs?, onDismiss: () -> Unit, onCreated: (PlaylistTarget) -> Unit = {}) {
    val homes = playlistHomes(adder, songs)
    var home by remember(homes) { mutableStateOf(homes.firstOrNull()) }
    NameSheet(
        title = stringResource(Res.string.playlist_create_title),
        label = stringResource(Res.string.playlist_name_hint),
        confirmLabel = stringResource(Res.string.playlist_create_confirm),
        initial = "",
        onDismiss = onDismiss,
        check = { NameCheck(it.isNotBlank() && home != null) },
        below = {
            if (homes.size > 1) {
                HomeChoice(homes, home) { home = it }
            }
        },
    ) { name ->
        val chosen = home ?: return@NameSheet
        val created = adder.create(chosen, name.trim(), songs) ?: return@NameSheet
        onDismiss()
        onCreated(created)
    }
}

@Composable
private fun HomeChoice(homes: List<PlaylistHome>, selected: PlaylistHome?, onPick: (PlaylistHome) -> Unit) {
    val sonora = stringResource(Res.string.picker_section_sonora)
    Column(Modifier.padding(horizontal = 24.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(Res.string.playlist_home_label), style = ListTileSupportingStyle)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            homes.forEach { home ->
                val picked = home == selected
                FilterChip(
                    selected = picked,
                    onClick = { onPick(home) },
                    label = { Text(if (home is PlaylistHome.Source) home.name else sonora) },
                    leadingIcon = if (picked) {
                        { Icon(Symbols.Default.Check, null, Modifier.size(FilterChipDefaults.IconSize)) }
                    } else {
                        null
                    },
                )
            }
        }
        Text(
            if (selected is PlaylistHome.Source) {
                stringResource(Res.string.playlist_home_source_hint, selected.name)
            } else {
                stringResource(Res.string.playlist_home_sonora_hint)
            },
            style = ListTileSupportingStyle,
        )
    }
}
