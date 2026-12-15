package io.sonora.feature.podcast

import androidx.compose.runtime.Composable
import io.sonora.core.design.MenuEntry
import io.sonora.core.design.SonoraTheme
import io.sonora.core.spi.Podcast
import io.sonora.feature.podcast.resources.Res
import io.sonora.feature.podcast.resources.podcast_opml
import io.sonora.feature.podcast.resources.podcast_opml_export
import io.sonora.feature.podcast.resources.podcast_opml_exported
import io.sonora.feature.podcast.resources.podcast_opml_import
import io.sonora.feature.podcast.resources.podcast_opml_imported
import io.sonora.feature.podcast.resources.podcast_opml_invalid
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okio.buffer
import okio.use
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/** Import and export of subscriptions as OPML, where the platform can open and create files. */
@Composable
internal fun OpmlButtons(ui: PodcastUi, subscriptions: List<Podcast>) {
    val showSnackbar = SonoraTheme.widgets.rememberSnackbar()
    val widgets = SonoraTheme.widgets
    val store = ui.service.store
    val log = ui.log?.fork("podcast-opml")
    val open = ui.openDocument
    val create = ui.createDocument
    if (open == null && create == null) return
    fun job(code: String, what: String, block: suspend () -> String?) {
        ui.scope.launch {
            val message = try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: InvalidOpmlException) {
                log?.log(Logger.Level.INFO, what, e)
                getString(Res.string.podcast_opml_invalid)
            } catch (e: Exception) {
                loadError(ui, widgets, e, code, what)
            }
            message?.let(showSnackbar)
        }
    }
    val importLabel = stringResource(Res.string.podcast_opml_import)
    val exportLabel = stringResource(Res.string.podcast_opml_export)
    val entries = buildList {
        if (open != null) {
            add(
                MenuEntry(importLabel, ImportIcon) {
                    job("E95003", "importing podcasts from OPML failed") {
                        val source = open(listOf("text/x-opml", "text/xml", "application/xml", "application/octet-stream", "text/plain"))
                            ?: return@job null
                        val text = withContext(Dispatchers.IO) { source.buffer().use { it.readUtf8() } }
                        val podcasts = readOpml(text)
                        val added = store.subscribeAll(podcasts)
                        ui.scope.launch { completeDetails(store, podcasts.filter { it.imageUrl == null }, log) }
                        getString(Res.string.podcast_opml_imported, added)
                    }
                },
            )
        }
        if (create != null && subscriptions.isNotEmpty()) {
            add(
                MenuEntry(exportLabel, ExportIcon) {
                    job("E95004", "exporting podcasts to OPML failed") {
                        val sink = create("sonora-podcasts.opml", "text/x-opml") ?: return@job null
                        val list = store.subscriptionsNow()
                        withContext(Dispatchers.IO) { sink.buffer().use { it.writeUtf8(writeOpml(list)) } }
                        getString(Res.string.podcast_opml_exported, list.size)
                    }
                },
            )
        }
    }
    SonoraTheme.pages.MoreMenu(stringResource(Res.string.podcast_opml), entries)
}

/** Fills in artwork and authors that an OPML file does not carry, a few feeds at a time. */
private suspend fun completeDetails(store: PodcastStore, podcasts: List<Podcast>, log: Logger?) {
    val gate = Semaphore(4)
    coroutineScope {
        podcasts.forEach { podcast ->
            launch {
                gate.withPermit {
                    try {
                        store.refresh(PodcastDirectory.fetch(podcast.feedUrl).podcast)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        log?.log(Logger.Level.INFO, "an imported feed could not be read for its details", e)
                    }
                }
            }
        }
    }
}
