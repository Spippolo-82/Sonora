package io.ymusic.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.ymusic.player.PlayableItem
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.playhistory.Listen
import io.ymusic.ui.playhistory.ListenKind
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.app_name
import io.ymusic.ui.resources.cd_close
import io.ymusic.ui.resources.month_names
import io.ymusic.ui.resources.overview_minutes
import io.ymusic.ui.resources.overview_n_plays
import io.ymusic.ui.resources.overview_peak_hour
import io.ymusic.ui.resources.overview_share
import io.ymusic.ui.resources.overview_this_device
import io.ymusic.ui.resources.year_days_label
import io.ymusic.ui.resources.year_devices
import io.ymusic.ui.resources.year_first_song
import io.ymusic.ui.resources.year_intro
import io.ymusic.ui.resources.year_minutes_intro
import io.ymusic.ui.resources.year_n_days
import io.ymusic.ui.resources.year_n_minutes
import io.ymusic.ui.resources.year_play
import io.ymusic.ui.resources.year_streak
import io.ymusic.ui.resources.year_summary
import io.ymusic.ui.resources.year_title
import io.ymusic.ui.resources.year_top_album
import io.ymusic.ui.resources.year_top_artist
import io.ymusic.ui.resources.year_top_artists
import io.ymusic.ui.resources.year_top_month
import io.ymusic.ui.resources.year_top_songs
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** One ranked entry of the year: a song, an artist or an album. */
internal class YearEntry(val title: String, val subtitle: String?, val art: String?, val plays: Int, val minutes: Long)

/** A year of listening boiled down for [YearInMusicDialog]. Podcasts count in the minutes, not in the rankings. */
internal class YearRecap(
    val year: Int,
    val minutes: Long,
    val days: Int,
    val longestStreak: Int,
    val songs: List<YearEntry>,
    val artists: List<YearEntry>,
    val albums: List<YearEntry>,
    val topMonth: Pair<Int, Long>?,
    val peakHour: Int?,
    val first: YearEntry?,
    val devices: List<Pair<String?, Long>>,
    val sources: List<Pair<ListenKind, Long>>,
    val playlist: List<PlayableItem>,
)

private const val YEAR_TOP = 5
private const val YEAR_PLAYLIST = 100

@OptIn(ExperimentalTime::class)
internal fun yearRecapOf(year: Int, listens: List<Listen>, zone: TimeZone): YearRecap {
    fun minutes(of: List<Listen>) = of.sumOf { it.listenedMs } / 60_000
    fun rank(groups: Map<*, List<Listen>>, entry: (List<Listen>) -> YearEntry) =
        groups.values.sortedWith(compareByDescending<List<Listen>> { it.size }.thenByDescending { g -> g.sumOf { it.listenedMs } }).map(entry)
    val music = listens.filter { it.kind != ListenKind.Podcast }
    val songGroups = music.groupBy { it.title.lowercase() to it.artist?.lowercase() }
    val songs = rank(songGroups) { g -> YearEntry(g.first().title, g.first().artist, g.firstNotNullOfOrNull { it.art }, g.size, minutes(g)) }
    val artists = rank(music.filter { it.artist != null }.groupBy { it.artist!!.lowercase() }) { g ->
        YearEntry(g.first().artist!!, null, g.firstNotNullOfOrNull { it.art }, g.size, minutes(g))
    }
    val albums = rank(music.filter { it.album != null }.groupBy { it.album!!.lowercase() to it.artist?.lowercase() }) { g ->
        YearEntry(g.first().album!!, g.first().artist, g.firstNotNullOfOrNull { it.art }, g.size, minutes(g))
    }
    val times = listens.map { Instant.fromEpochMilliseconds(it.at).toLocalDateTime(zone) to it }
    val dates = times.map { it.first.date }.distinct().sortedBy { it.toEpochDays() }
    var streak = 0
    var best = 0
    var previous: LocalDate? = null
    for (date in dates) {
        streak = if (previous != null && date.toEpochDays() - previous.toEpochDays() == 1L) streak + 1 else 1
        best = maxOf(best, streak)
        previous = date
    }
    val months = LongArray(12)
    val hours = LongArray(24)
    times.forEach { (t, l) ->
        months[t.month.ordinal] += l.listenedMs
        hours[t.hour] += l.listenedMs
    }
    val firstListen = music.minByOrNull { it.at }
    return YearRecap(
        year = year,
        minutes = minutes(listens),
        days = dates.size,
        longestStreak = best,
        songs = songs,
        artists = artists,
        albums = albums,
        topMonth = months.indices.maxByOrNull { months[it] }?.takeIf { months[it] > 0 }?.let { it to months[it] / 60_000 },
        peakHour = hours.indices.maxByOrNull { hours[it] }?.takeIf { hours[it] > 0 },
        first = firstListen?.let { YearEntry(it.title, it.artist, it.art, 1, it.listenedMs / 60_000) },
        devices = listens.groupBy { it.device }.map { (d, g) -> d to g.sumOf { it.listenedMs } }.sortedByDescending { it.second },
        sources = listens.groupBy { it.kind }.map { (k, g) -> k to g.sumOf { it.listenedMs } }.sortedByDescending { it.second },
        playlist = songGroups.values.sortedByDescending { it.size }.mapNotNull { g -> g.firstNotNullOfOrNull { it.item } }.take(YEAR_PLAYLIST),
    )
}

private enum class YearPage { Intro, Minutes, Artist, Songs, Album, Month, First, Devices, Summary }

private fun YearRecap.pages(): List<YearPage> = YearPage.entries.filter { page ->
    when (page) {
        YearPage.Artist -> artists.isNotEmpty()
        YearPage.Songs -> songs.isNotEmpty()
        YearPage.Album -> albums.isNotEmpty()
        YearPage.Month -> topMonth != null
        YearPage.First -> first != null
        YearPage.Devices -> devices.size > 1
        else -> true
    }
}

/**
 * The year as a story: one card at a time, tap the right half for the next and the left half for the previous,
 * or swipe. The last card sums the year up, shares as an image and plays the year's songs.
 */
@Composable
internal fun YearInMusicDialog(graph: AppGraph, coordinator: PlaybackCoordinator, recap: YearRecap, onDismiss: () -> Unit) {
    val pages = remember(recap) { recap.pages() }
    val pager = rememberPagerState { pages.size }
    val scope = rememberCoroutineScope()
    val logger = remember { graph.logger?.fork("year-in-music") }
    val layer = rememberGraphicsLayer()
    val share = graph.shareImage
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxSize().safeDrawingPadding().padding(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f).padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        pages.indices.forEach { i ->
                            val fill by animateFloatAsState(if (i <= pager.currentPage) 1f else 0f, label = "story")
                            Box(Modifier.weight(1f).height(4.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
                                Box(Modifier.fillMaxHeight().fillMaxWidth(fill).background(MaterialTheme.colorScheme.primary))
                            }
                        }
                    }
                    IconButton(onClick = onDismiss) { Icon(Symbols.Default.Close, stringResource(Res.string.cd_close)) }
                }
                HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth().padding(vertical = 8.dp), pageSpacing = 12.dp) { index ->
                    val page = pages[index]
                    Box(Modifier.fillMaxSize()) {
                        if (page == YearPage.Summary) {
                            Box(
                                Modifier.fillMaxSize().drawWithContent {
                                    layer.record { this@drawWithContent.drawContent() }
                                    drawLayer(layer)
                                },
                            ) { SummaryCard(recap) }
                        } else {
                            StoryCard(page, recap)
                        }
                        Row(Modifier.matchParentSize()) {
                            val none = remember { MutableInteractionSource() }
                            Box(Modifier.weight(1f).fillMaxHeight().clickable(none, null) { scope.launch { pager.animateScrollToPage((index - 1).coerceAtLeast(0)) } })
                            Box(Modifier.weight(1f).fillMaxHeight().clickable(none, null) { scope.launch { pager.animateScrollToPage((index + 1).coerceAtMost(pages.lastIndex)) } })
                        }
                    }
                }
                if (pages[pager.currentPage] == YearPage.Summary) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                        if (recap.playlist.isNotEmpty()) {
                            FilledTonalButton(onClick = {
                                coordinator.playItems(recap.playlist)
                                onDismiss()
                            }) {
                                Icon(Symbols.Default.PlayArrow, null, Modifier.size(18.dp))
                                Text(stringResource(Res.string.year_play), Modifier.padding(start = 8.dp))
                            }
                        }
                        if (share != null) {
                            FilledTonalButton(onClick = {
                                scope.launch {
                                    try {
                                        share(layer.toImageBitmap())
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (e: Exception) {
                                        logger?.log(Logger.Level.WARN, "the year image could not be shared", e)
                                    }
                                }
                            }) {
                                Icon(Symbols.Outlined.Share, null, Modifier.size(18.dp))
                                Text(stringResource(Res.string.overview_share), Modifier.padding(start = 8.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StoryCard(page: YearPage, recap: YearRecap) {
    val scheme = MaterialTheme.colorScheme
    val (container, content) = when (page.ordinal % 3) {
        0 -> scheme.primaryContainer to scheme.onPrimaryContainer
        1 -> scheme.tertiaryContainer to scheme.onTertiaryContainer
        else -> scheme.secondaryContainer to scheme.onSecondaryContainer
    }
    Column(
        Modifier.fillMaxSize().clip(RoundedCornerShape(32.dp)).background(container).padding(28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        when (page) {
            YearPage.Intro -> {
                Text(stringResource(Res.string.app_name), style = MaterialTheme.typography.titleMedium, color = content)
                Headline(stringResource(Res.string.year_title, "${recap.year}"), content)
                Caption(stringResource(Res.string.year_intro), content)
            }
            YearPage.Minutes -> {
                Caption(stringResource(Res.string.year_minutes_intro), content)
                Text("${recap.minutes}", style = MaterialTheme.typography.displayLarge, fontWeight = FontWeight.Bold, color = content)
                Caption(stringResource(Res.string.overview_minutes), content)
                Caption(pluralStringResource(Res.plurals.year_n_days, recap.days, recap.days), content)
                if (recap.longestStreak > 1) Caption(pluralStringResource(Res.plurals.year_streak, recap.longestStreak, recap.longestStreak), content)
            }
            YearPage.Artist -> {
                val top = recap.artists.first()
                Caption(stringResource(Res.string.year_top_artist), content)
                Art(top.art, Symbols.Outlined.Person, round = true)
                Headline(top.title, content)
                Caption(entryLine(top), content)
            }
            YearPage.Songs -> {
                Headline(stringResource(Res.string.year_top_songs), content)
                Ranking(recap.songs.take(YEAR_TOP), Symbols.Default.MusicNote, content)
            }
            YearPage.Album -> {
                val top = recap.albums.first()
                Caption(stringResource(Res.string.year_top_album), content)
                Art(top.art, Symbols.Outlined.Album, round = false)
                Headline(top.title, content)
                top.subtitle?.let { Caption(it, content) }
            }
            YearPage.Month -> {
                val (month, minutes) = recap.topMonth!!
                Caption(stringResource(Res.string.year_top_month), content)
                Headline(stringArrayResource(Res.array.month_names)[month].replaceFirstChar { it.uppercase() }, content)
                Caption(pluralStringResource(Res.plurals.year_n_minutes, minutes.toInt(), minutes.toInt()), content)
                recap.peakHour?.let { Caption(stringResource(Res.string.overview_peak_hour, "${it.toString().padStart(2, '0')}:00"), content) }
            }
            YearPage.First -> {
                val first = recap.first!!
                Caption(stringResource(Res.string.year_first_song), content)
                Art(first.art, Symbols.Default.MusicNote, round = false)
                Headline(first.title, content)
                first.subtitle?.let { Caption(it, content) }
            }
            YearPage.Devices -> {
                Headline(stringResource(Res.string.year_devices), content)
                val total = recap.devices.sumOf { it.second }.coerceAtLeast(1)
                val thisDevice = stringResource(Res.string.overview_this_device)
                recap.devices.forEach { (device, ms) ->
                    Share(device ?: thisDevice, ms.toFloat() / total, content)
                }
            }
            YearPage.Summary -> Unit
        }
    }
}

@Composable
private fun SummaryCard(recap: YearRecap) {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxSize().clip(RoundedCornerShape(32.dp)).background(scheme.primaryContainer).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        val content = scheme.onPrimaryContainer
        Text("${stringResource(Res.string.app_name)} · ${recap.year}", style = MaterialTheme.typography.labelLarge, color = content)
        Text(stringResource(Res.string.year_summary), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = content)
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Column {
                Text("${recap.minutes}", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold, color = content)
                Text(stringResource(Res.string.overview_minutes), style = MaterialTheme.typography.bodySmall, color = content)
            }
            Column {
                Text("${recap.days}", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold, color = content)
                Text(stringResource(Res.string.year_days_label), style = MaterialTheme.typography.bodySmall, color = content)
            }
        }
        if (recap.artists.isNotEmpty()) {
            Text(stringResource(Res.string.year_top_artists), style = MaterialTheme.typography.titleSmall, color = content)
            Text(recap.artists.take(YEAR_TOP).joinToString(" · ") { it.title }, style = MaterialTheme.typography.bodyLarge, color = content, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        if (recap.songs.isNotEmpty()) {
            Text(stringResource(Res.string.year_top_songs), style = MaterialTheme.typography.titleSmall, color = content)
            Ranking(recap.songs.take(YEAR_TOP), Symbols.Default.MusicNote, content, compact = true)
        }
    }
}

@Composable
private fun Headline(text: String, color: Color) {
    Text(
        text,
        style = MaterialTheme.typography.displaySmall,
        fontWeight = FontWeight.Bold,
        color = color,
        textAlign = TextAlign.Center,
        maxLines = 3,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.semantics { heading() },
    )
}

@Composable
private fun Caption(text: String, color: Color) {
    Text(text, style = MaterialTheme.typography.titleMedium, color = color, textAlign = TextAlign.Center)
}

@Composable
private fun entryLine(entry: YearEntry): String =
    listOf(
        pluralStringResource(Res.plurals.overview_n_plays, entry.plays, entry.plays),
        pluralStringResource(Res.plurals.year_n_minutes, entry.minutes.toInt(), entry.minutes.toInt()),
    ).joinToString(" · ")

@Composable
private fun Art(url: String?, placeholder: ImageVector, round: Boolean) {
    val shape = if (round) CircleShape else RoundedCornerShape(24.dp)
    Box(Modifier.widthIn(max = 240.dp).fillMaxWidth(0.7f).aspectRatio(1f).clip(shape)) {
        ArtImage(url, shape) { ThumbPlaceholder(placeholder, 64.dp) }
    }
}

@Composable
private fun Ranking(entries: List<YearEntry>, placeholder: ImageVector, color: Color, compact: Boolean = false) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp)) {
        entries.forEachIndexed { index, entry ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${index + 1}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = color, modifier = Modifier.widthIn(min = 28.dp))
                val size = if (compact) 40.dp else 56.dp
                Box(Modifier.size(size).clip(RoundedCornerShape(12.dp))) { ArtImage(entry.art, RoundedCornerShape(12.dp)) { ThumbPlaceholder(placeholder, 24.dp) } }
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(entry.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val line = listOfNotNull(entry.subtitle, pluralStringResource(Res.plurals.overview_n_plays, entry.plays, entry.plays)).joinToString(" · ")
                    Text(line, style = MaterialTheme.typography.bodySmall, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun Share(label: String, share: Float, color: Color) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth()) {
            Text(label, style = MaterialTheme.typography.titleMedium, color = color, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${(share * 100).toInt()}%", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = color)
        }
        Spacer(Modifier.height(6.dp))
        Box(Modifier.fillMaxWidth().height(10.dp).clip(CircleShape).background(color.copy(alpha = 0.2f))) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(share.coerceIn(0f, 1f)).clip(CircleShape).background(color))
        }
    }
}
