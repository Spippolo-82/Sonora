package io.ymusic.ui.tags

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.ymusic.ui.AppGraph
import io.ymusic.ui.AppTextField
import io.ymusic.ui.ArtImage
import io.ymusic.ui.DesignColors
import io.ymusic.ui.DialogSecondaryButton
import io.ymusic.ui.ElevatedBarDialog
import io.ymusic.ui.LocalSnackbar
import io.ymusic.ui.PageLoadingIndicator
import io.ymusic.ui.errorText
import io.ymusic.ui.files.RemoteChangedException
import io.ymusic.ui.files.RemoteDeniedException
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.load
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.dialog_cancel
import io.ymusic.ui.resources.download_save
import io.ymusic.ui.resources.nd_bad_credentials
import io.ymusic.ui.resources.tag_album
import io.ymusic.ui.resources.tag_album_artist
import io.ymusic.ui.resources.tag_artist
import io.ymusic.ui.resources.tag_cover_none_online
import io.ymusic.ui.resources.tag_cover_pick
import io.ymusic.ui.resources.tag_cover_remove
import io.ymusic.ui.resources.tag_cover_unsupported
import io.ymusic.ui.resources.tag_edit
import io.ymusic.ui.resources.tag_genre
import io.ymusic.ui.resources.tag_lookup
import io.ymusic.ui.resources.tag_lookup_busy
import io.ymusic.ui.resources.tag_lookup_hint
import io.ymusic.ui.resources.tag_lookup_none
import io.ymusic.ui.resources.tag_network
import io.ymusic.ui.resources.tag_read_only
import io.ymusic.ui.resources.tag_remote_changed
import io.ymusic.ui.resources.tag_remote_denied
import io.ymusic.ui.resources.tag_saved
import io.ymusic.ui.resources.tag_title
import io.ymusic.ui.resources.tag_track
import io.ymusic.ui.resources.tag_year
import io.ymusic.ui.server.ServerAuthException
import kmpcommon.log.Logger
import kmpcommon.uri.fileUri
import kmphttp.HttpStatusException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import okio.IOException
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import projectcommon.error.errorCode

/** Edits a song's tags and cover, with MusicBrainz and the Cover Art Archive to fill them in. */
@Composable
internal fun TagEditorDialog(graph: AppGraph, editor: TagEditor, target: TagTarget, onDismiss: () -> Unit) {
    val snackbar = LocalSnackbar.current
    val scope = rememberCoroutineScope()
    val log = remember(target.key) { graph.logger?.fork("tag-editor", target.logProps) }
    var snapshot by remember(target.key) { mutableStateOf<TagSnapshot?>(null) }
    var currentArt by remember(target.key) { mutableStateOf<String?>(null) }
    var tags by remember(target.key) { mutableStateOf(TrackTags()) }
    var cover by remember(target.key) { mutableStateOf<CoverChange>(CoverChange.Keep) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var matches by remember { mutableStateOf<List<LookupMatch>?>(null) }
    var searching by remember { mutableStateOf(false) }

    suspend fun failure(e: Throwable, fallbackCode: String, what: String): String {
        log?.log(Logger.Level.WARN, what, e)
        when (e) {
            is RemoteChangedException -> return getString(Res.string.tag_remote_changed)
            is RemoteDeniedException -> return getString(Res.string.tag_remote_denied)
            is ServerAuthException -> return getString(Res.string.nd_bad_credentials)
            is IOException -> return getString(Res.string.tag_network)
        }
        return errorText(e.errorCode() ?: fallbackCode).load()
    }

    DisposableEffect(target.key) {
        onDispose { graph.processScope.launch { target.close() } }
    }
    LaunchedEffect(target.key) {
        try {
            val read = target.read()
            if (read.hasCover) currentArt = target.artUrl()
            snapshot = read
            tags = read.tags.copy(title = read.tags.title.ifEmpty { target.fallbackTitle })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            snackbar(failure(e, "E94002", "reading a file's tags failed"))
            onDismiss()
        }
    }
    val read = snapshot
    val dismiss = { if (!busy) onDismiss() }
    val scroll = rememberScrollState()
    ElevatedBarDialog(
        title = stringResource(Res.string.tag_edit),
        onDismiss = dismiss,
        canScrollBackward = scroll.canScrollBackward,
        canScrollForward = scroll.canScrollForward,
        buttons = {
            DialogSecondaryButton(stringResource(Res.string.dialog_cancel), enabled = !busy, onClick = dismiss)
            TextButton(
                enabled = read != null && read.writable && !busy,
                onClick = {
                    busy = true
                    error = null
                    scope.launch {
                        try {
                            target.write(tags, cover)
                            snackbar(getString(Res.string.tag_saved))
                            onDismiss()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            error = failure(e, "E94003", "rewriting a file's tags failed")
                        } finally {
                            busy = false
                        }
                    }
                },
            ) { Text(stringResource(Res.string.download_save), color = if (read != null && read.writable && !busy) DesignColors.Accent else DesignColors.InkFaint) }
        },
    ) {
        if (read == null) {
            Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { PageLoadingIndicator() }
            return@ElevatedBarDialog
        }
        Column(Modifier.verticalScroll(scroll).padding(horizontal = 24.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!read.writable) {
                Text(stringResource(Res.string.tag_read_only), style = TextStyle(fontSize = 13.sp, color = MaterialTheme.colorScheme.error))
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Box(Modifier.size(96.dp).clip(RoundedCornerShape(12.dp))) {
                    val url = when (val c = cover) {
                        CoverChange.Keep -> currentArt
                        CoverChange.Remove -> null
                        is CoverChange.Replace -> fileUri(c.path.toString()).toString()
                    }
                    ArtImage(url, RoundedCornerShape(12.dp)) {
                        Icon(Symbols.Outlined.Album, null, tint = DesignColors.InkSecondary, modifier = Modifier.size(40.dp))
                    }
                }
                Column(Modifier.weight(1f)) {
                    if (read.coverSupported) {
                        val open = graph.openDocument
                        if (open != null) {
                            TextButton(enabled = !busy, onClick = {
                                scope.launch {
                                    try {
                                        val picked = open(listOf("image/jpeg", "image/png")) ?: return@launch
                                        cover = CoverChange.Replace(editor.stageCover(picked))
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (e: Exception) {
                                        error = failure(e, "E94004", "reading a picked cover failed")
                                    }
                                }
                            }) { Text(stringResource(Res.string.tag_cover_pick), color = DesignColors.Accent) }
                        }
                        if (cover != CoverChange.Remove && (read.hasCover || cover is CoverChange.Replace)) {
                            TextButton(enabled = !busy, onClick = { cover = CoverChange.Remove }) {
                                Text(stringResource(Res.string.tag_cover_remove), color = DesignColors.InkSecondary)
                            }
                        }
                    } else {
                        Text(stringResource(Res.string.tag_cover_unsupported), style = TextStyle(fontSize = 13.sp, color = DesignColors.InkSecondary))
                    }
                }
            }
            Field(tags.title, Res.string.tag_title) { tags = tags.copy(title = it) }
            Field(tags.artist, Res.string.tag_artist) { tags = tags.copy(artist = it) }
            Field(tags.album, Res.string.tag_album) { tags = tags.copy(album = it) }
            Field(tags.albumArtist, Res.string.tag_album_artist) { tags = tags.copy(albumArtist = it) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Field(tags.year, Res.string.tag_year, Modifier.weight(1f), number = true) { tags = tags.copy(year = it.filter(Char::isDigit).take(4)) }
                Field(tags.track, Res.string.tag_track, Modifier.weight(1f), number = true) { tags = tags.copy(track = it.filter(Char::isDigit).take(3)) }
            }
            Field(tags.genre, Res.string.tag_genre) { tags = tags.copy(genre = it) }
            error?.let { Text(it, style = TextStyle(fontSize = 13.sp, color = MaterialTheme.colorScheme.error)) }

            TextButton(enabled = !busy && !searching, onClick = {
                searching = true
                error = null
                matches = null
                scope.launch {
                    try {
                        matches = MetadataLookup.search(tags.title, tags.artist, tags.album)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        error = if (e is HttpStatusException && e.code == 503) {
                            log?.log(Logger.Level.WARN, "MusicBrainz stayed busy", e)
                            getString(Res.string.tag_lookup_busy)
                        } else {
                            failure(e, "E94005", "MusicBrainz lookup failed")
                        }
                    } finally {
                        searching = false
                    }
                }
            }) { Text(stringResource(Res.string.tag_lookup), color = DesignColors.Accent) }
            if (searching) PageLoadingIndicator(Modifier.size(40.dp).align(Alignment.CenterHorizontally))
            matches?.let { found ->
                Text(
                    stringResource(if (found.isEmpty()) Res.string.tag_lookup_none else Res.string.tag_lookup_hint),
                    style = TextStyle(fontSize = 13.sp, color = DesignColors.InkSecondary),
                )
                found.forEach { match ->
                    MatchRow(match, enabled = !busy) {
                        tags = match.tags
                        matches = null
                        if (!read.coverSupported) return@MatchRow
                        scope.launch {
                            busy = true
                            try {
                                val image = MetadataLookup.cover(match)
                                if (image == null) {
                                    snackbar(getString(Res.string.tag_cover_none_online))
                                } else {
                                    cover = CoverChange.Replace(editor.stageCover(image))
                                }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                error = failure(e, "E94006", "Cover Art Archive download failed")
                            } finally {
                                busy = false
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Field(
    value: String,
    label: org.jetbrains.compose.resources.StringResource,
    modifier: Modifier = Modifier.fillMaxWidth(),
    number: Boolean = false,
    onChange: (String) -> Unit,
) {
    AppTextField(
        value = value,
        onValueChange = onChange,
        label = stringResource(label),
        modifier = modifier,
        keyboardOptions = if (number) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default,
    )
}

@Composable
private fun MatchRow(match: LookupMatch, enabled: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 8.dp),
    ) {
        val t = match.tags
        Text(
            "${t.title} — ${t.artist}",
            style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = DesignColors.Ink),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        val detail = listOf(t.album, t.year, t.genre).filter { it.isNotBlank() }.joinToString(" · ")
        if (detail.isNotEmpty()) {
            Text(detail, style = TextStyle(fontSize = 12.sp, color = DesignColors.InkSecondary), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
