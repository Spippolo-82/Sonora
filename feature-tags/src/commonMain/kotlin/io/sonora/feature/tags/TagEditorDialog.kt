package io.sonora.feature.tags

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.sonora.core.design.SonoraTheme
import io.sonora.core.spi.CoverChange
import io.sonora.core.spi.TagSnapshot
import io.sonora.core.spi.TagTarget
import io.sonora.core.spi.TrackTags
import io.sonora.feature.tags.resources.Res
import io.sonora.feature.tags.resources.dialog_cancel
import io.sonora.feature.tags.resources.download_save
import io.sonora.feature.tags.resources.tag_album
import io.sonora.feature.tags.resources.tag_album_artist
import io.sonora.feature.tags.resources.tag_artist
import io.sonora.feature.tags.resources.tag_cover_none_online
import io.sonora.feature.tags.resources.tag_cover_pick
import io.sonora.feature.tags.resources.tag_cover_remove
import io.sonora.feature.tags.resources.tag_cover_search
import io.sonora.feature.tags.resources.tag_cover_unsupported
import io.sonora.feature.tags.resources.tag_details_search
import io.sonora.feature.tags.resources.tag_edit
import io.sonora.feature.tags.resources.tag_genre
import io.sonora.feature.tags.resources.tag_lookup_busy
import io.sonora.feature.tags.resources.tag_network
import io.sonora.feature.tags.resources.tag_read_only
import io.sonora.feature.tags.resources.tag_saved
import io.sonora.feature.tags.resources.tag_title
import io.sonora.feature.tags.resources.tag_track
import io.sonora.feature.tags.resources.tag_year
import kmpcommon.log.Logger
import kmpcommon.uri.fileUri
import kmphttp.HttpStatusException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import okio.IOException
import okio.Source
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import projectcommon.error.errorCode

/** Edits a song's tags and cover, with MusicBrainz and the Cover Art Archive to fill them in. */
@Composable
internal fun TagEditorDialog(
    editor: TagEditor,
    target: TagTarget,
    openDocument: (suspend (mimeTypes: List<String>) -> Source?)?,
    closeScope: CoroutineScope,
    logger: Logger?,
    onDismiss: () -> Unit,
) {
    val widgets = SonoraTheme.widgets
    val colors = SonoraTheme.colors
    val snackbar = widgets.rememberSnackbar()
    val scope = rememberCoroutineScope()
    val log = remember(target.key) { logger?.fork("tag-editor", target.logProps) }
    var snapshot by remember(target.key) { mutableStateOf<TagSnapshot?>(null) }
    var currentArt by remember(target.key) { mutableStateOf<String?>(null) }
    var tags by remember(target.key) { mutableStateOf(TrackTags()) }
    var cover by remember(target.key) { mutableStateOf<CoverChange>(CoverChange.Keep) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var details by remember(target.key) { mutableStateOf<OnlineSearch<List<LookupMatch>>?>(null) }
    var match by remember(target.key) { mutableStateOf<LookupMatch?>(null) }
    var covers by remember(target.key) { mutableStateOf<OnlineSearch<CoverResults>?>(null) }

    suspend fun failure(e: Throwable, fallbackCode: String, what: String): String {
        log?.log(Logger.Level.WARN, what, e)
        target.failureMessage(e)?.let { return it }
        if (e is IOException) return getString(Res.string.tag_network)
        return widgets.errorMessage(e.errorCode() ?: fallbackCode)
    }

    suspend fun lookupFailure(e: Exception, fallbackCode: String, what: String): String {
        if (e !is HttpStatusException || e.code != 503) return failure(e, fallbackCode, what)
        log?.log(Logger.Level.WARN, what, e)
        return getString(Res.string.tag_lookup_busy)
    }

    DisposableEffect(target.key) {
        onDispose { closeScope.launch { target.close() } }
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
    val pickFile: (() -> Unit)? = openDocument?.let { open ->
        {
            scope.launch {
                try {
                    val picked = open(listOf("image/jpeg", "image/png")) ?: return@launch
                    cover = CoverChange.Replace(editor.stageCover(picked))
                    covers?.close()
                    covers = null
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    error = failure(e, "E94004", "reading a picked cover failed")
                }
            }
        }
    }
    match?.let { found ->
        CompareDetailsDialog(
            current = tags,
            guessed = target.fallbackTitle.takeIf { read?.tags?.title.isNullOrEmpty() },
            found = found.tags,
            onUse = {
                tags = it
                match = null
                details = null
            },
            onBack = { match = null },
        )
        return
    }
    details?.let { search ->
        DetailsSearchDialog(search, onPick = { match = it }, onBack = {
            search.close()
            details = null
        })
        return
    }
    covers?.let { search ->
        CoverSearchDialog(search, busy, error, onPickFile = pickFile, onBack = {
            search.close()
            covers = null
            error = null
        }, onUse = { chosen ->
            busy = true
            error = null
            scope.launch {
                try {
                    val image = CoverSearch.download(chosen)
                    if (image == null) {
                        error = getString(Res.string.tag_cover_none_online)
                    } else {
                        cover = CoverChange.Replace(editor.stageCover(image))
                        covers = null
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    error = lookupFailure(e, "E94006", "Cover Art Archive download failed")
                } finally {
                    busy = false
                }
            }
        })
        return
    }
    val dismiss = { if (!busy) onDismiss() }
    val scroll = rememberScrollState()
    widgets.BarDialog(
        title = stringResource(Res.string.tag_edit),
        onDismiss = dismiss,
        canScrollBackward = scroll.canScrollBackward,
        canScrollForward = scroll.canScrollForward,
        buttons = {
            widgets.SecondaryButton(stringResource(Res.string.dialog_cancel), enabled = !busy, onClick = dismiss)
            widgets.PrimaryButton(stringResource(Res.string.download_save), enabled = read != null && read.writable && !busy, onClick = {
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
            })
        },
    ) {
        if (read == null) {
            Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { widgets.LoadingIndicator(Modifier) }
            return@BarDialog
        }
        Column(Modifier.verticalScroll(scroll).padding(horizontal = 24.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!read.writable) {
                Text(stringResource(Res.string.tag_read_only), style = TextStyle(fontSize = 13.sp, color = MaterialTheme.colorScheme.error))
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                val url = when (val c = cover) {
                    CoverChange.Keep -> currentArt
                    CoverChange.Remove -> null
                    is CoverChange.Replace -> fileUri(c.path.toString()).toString()
                }
                widgets.Artwork(url, RoundedCornerShape(12.dp), Modifier.size(96.dp).clip(RoundedCornerShape(12.dp))) {
                    Icon(AlbumIcon, null, tint = colors.inkSecondary, modifier = Modifier.size(40.dp))
                }
                Column(Modifier.weight(1f)) {
                    if (read.coverSupported) {
                        FilledTonalButton(enabled = !busy, onClick = {
                            error = null
                            covers = OnlineSearch(
                                initial = listOf(tags.albumArtist.ifBlank { tags.artist }, tags.album.ifBlank { tags.title }).filter { it.isNotBlank() }.joinToString(" "),
                                scope = scope,
                                bySong = { CoverSearch.search(tags.title, tags.artist, tags.album, tags.albumArtist).also { logUnanswered(log, it) } },
                                byText = { text -> CoverSearch.search(text).also { logUnanswered(log, it) } },
                                describe = { lookupFailure(it, "E94009", "cover search failed") },
                            )
                        }) { ButtonLabel(SearchIcon, stringResource(Res.string.tag_cover_search)) }
                        if (pickFile != null) {
                            OutlinedButton(enabled = !busy, onClick = pickFile) { ButtonLabel(FolderIcon, stringResource(Res.string.tag_cover_pick)) }
                        }
                        if (cover != CoverChange.Remove && (read.hasCover || cover is CoverChange.Replace)) {
                            TextButton(enabled = !busy, onClick = { cover = CoverChange.Remove }) { Text(stringResource(Res.string.tag_cover_remove)) }
                        }
                    } else {
                        Text(stringResource(Res.string.tag_cover_unsupported), style = TextStyle(fontSize = 13.sp, color = SonoraTheme.colors.inkSecondary))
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

            FilledTonalButton(enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), onClick = {
                error = null
                details = OnlineSearch(
                    initial = listOf(tags.artist, tags.title).filter { it.isNotBlank() }.joinToString(" "),
                    scope = scope,
                    bySong = { MetadataLookup.search(tags.title, tags.artist, tags.album) },
                    byText = { text -> MetadataLookup.search(text) },
                    describe = { lookupFailure(it, "E94005", "MusicBrainz lookup failed") },
                )
            }) { ButtonLabel(SearchIcon, stringResource(Res.string.tag_details_search)) }
        }
    }
}

private fun logUnanswered(log: Logger?, results: CoverResults) =
    results.failures.forEach { log?.log(Logger.Level.WARN, "the Cover Art Archive did not say whether it has a cover", it) }

@Composable
private fun ButtonLabel(icon: ImageVector, text: String) {
    Icon(icon, null, Modifier.size(ButtonDefaults.IconSize))
    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
    Text(text)
}

@Composable
private fun Field(
    value: String,
    label: org.jetbrains.compose.resources.StringResource,
    modifier: Modifier = Modifier.fillMaxWidth(),
    number: Boolean = false,
    onChange: (String) -> Unit,
) {
    SonoraTheme.widgets.TextField(
        value = value,
        onValueChange = onChange,
        label = stringResource(label),
        modifier = modifier,
        keyboardOptions = if (number) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default,
        visualTransformation = VisualTransformation.None,
    )
}
