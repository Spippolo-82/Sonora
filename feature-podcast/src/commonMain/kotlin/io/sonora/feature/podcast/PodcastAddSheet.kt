package io.sonora.feature.podcast

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import io.sonora.core.design.SonoraTheme
import io.sonora.feature.podcast.resources.Res
import io.sonora.feature.podcast.resources.podcast_add
import io.sonora.feature.podcast.resources.podcast_add_directory
import io.sonora.feature.podcast.resources.podcast_add_directory_hint
import io.sonora.feature.podcast.resources.podcast_add_feed
import io.sonora.feature.podcast.resources.podcast_add_url
import io.sonora.feature.podcast.resources.podcast_add_url_field
import io.sonora.feature.podcast.resources.podcast_add_url_hint
import io.sonora.feature.podcast.resources.podcast_opml_export
import io.sonora.feature.podcast.resources.podcast_opml_export_hint
import io.sonora.feature.podcast.resources.podcast_opml_import
import io.sonora.feature.podcast.resources.podcast_opml_import_hint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** + by the subscriptions: a sheet to find a podcast, add one by its feed's address, or move subscriptions as OPML. */
@Composable
internal fun PodcastActions(ui: PodcastUi, onSearch: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    var byUrl by remember { mutableStateOf(false) }
    val label = stringResource(Res.string.podcast_add)
    SonoraTheme.pages.ActionIcon(AddIcon, label, SonoraTheme.colors.accent, 24.dp, 40.dp) { menu = true }
    if (menu) {
        PodcastAddSheet(
            ui,
            onDismiss = { menu = false },
            onSearch = {
                menu = false
                onSearch()
            },
            onByUrl = {
                menu = false
                byUrl = true
            },
        )
    }
    if (byUrl) FeedUrlSheet(ui, onDismiss = { byUrl = false })
}

@Composable
private fun PodcastAddSheet(ui: PodcastUi, onDismiss: () -> Unit, onSearch: () -> Unit, onByUrl: () -> Unit) {
    val widgets = SonoraTheme.widgets
    val opml = rememberOpmlActions(ui)
    val store = ui.service.store
    val subscriptions by store.subscriptions.collectAsState(store.subscriptionsNow())
    fun run(action: () -> Unit): () -> Unit = {
        onDismiss()
        action()
    }
    widgets.Sheet(stringResource(Res.string.podcast_add), onDismiss) {
        widgets.SegmentedList(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            widgets.ListTile(stringResource(Res.string.podcast_add_directory), stringResource(Res.string.podcast_add_directory_hint), SearchIcon, null, onSearch)
            widgets.ListTile(stringResource(Res.string.podcast_add_url), stringResource(Res.string.podcast_add_url_hint), LinkIcon, null, onByUrl)
            opml.import?.let { widgets.ListTile(stringResource(Res.string.podcast_opml_import), stringResource(Res.string.podcast_opml_import_hint), ImportIcon, null, run(it)) }
            val export = opml.export
            if (export != null && subscriptions.isNotEmpty()) {
                val hint = stringResource(Res.string.podcast_opml_export_hint, subscriptions.size)
                widgets.ListTile(stringResource(Res.string.podcast_opml_export), hint, ExportIcon, null, run(export))
            }
        }
    }
}

/** Subscribes to the feed at the address typed, then opens its page. */
@Composable
private fun FeedUrlSheet(ui: PodcastUi, onDismiss: () -> Unit) {
    val widgets = SonoraTheme.widgets
    val scope = rememberCoroutineScope()
    var url by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val address = url.trim()
    val valid = address.startsWith("https://") || address.startsWith("http://")
    widgets.Sheet(stringResource(Res.string.podcast_add_url), onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
            widgets.TextField(
                url,
                { url = it; error = null },
                stringResource(Res.string.podcast_add_url_field),
                Modifier.fillMaxWidth(),
                KeyboardOptions(keyboardType = KeyboardType.Uri),
                VisualTransformation.None,
            )
            error?.let { Text(it, color = androidx.compose.material3.MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp)) }
            widgets.FormActions(
                confirmLabel = stringResource(Res.string.podcast_add_feed),
                onConfirm = {
                    busy = true
                    scope.launch {
                        try {
                            val feed = PodcastDirectory.fetch(address)
                            ui.service.store.subscribe(feed.podcast)
                            onDismiss()
                            ui.service.open(feed.podcast)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            error = loadError(ui, widgets, e, "E95006", "adding a podcast by its feed address failed")
                        } finally {
                            busy = false
                        }
                    }
                },
                onCancel = onDismiss,
                enabled = valid && !busy,
                busy = busy,
            )
        }
    }
}
