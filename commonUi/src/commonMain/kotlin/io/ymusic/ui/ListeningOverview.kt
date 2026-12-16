package io.ymusic.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.sonora.core.design.MediaRow
import io.sonora.core.design.MediaRowLead
import io.sonora.core.design.ShelfHeader
import io.sonora.core.design.TabPill
import io.sonora.ui.widgets.ListTile
import io.ymusic.player.PlayableItem
import io.ymusic.settings.AppSettings
import io.ymusic.settings.flow
import io.ymusic.settings.put
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.playhistory.Listen
import io.ymusic.ui.playhistory.ListenKind
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.app_name
import io.ymusic.ui.resources.month_abbr
import io.ymusic.ui.resources.month_names
import io.ymusic.ui.resources.overview_all_devices
import io.ymusic.ui.resources.overview_artists
import io.ymusic.ui.resources.overview_auto_play
import io.ymusic.ui.resources.overview_by_day
import io.ymusic.ui.resources.overview_by_month
import io.ymusic.ui.resources.overview_empty
import io.ymusic.ui.resources.overview_minutes
import io.ymusic.ui.resources.overview_month
import io.ymusic.ui.resources.overview_n_plays
import io.ymusic.ui.resources.overview_next
import io.ymusic.ui.resources.overview_peak_hour
import io.ymusic.ui.resources.overview_play_top
import io.ymusic.ui.resources.overview_plays
import io.ymusic.ui.resources.overview_previous
import io.ymusic.ui.resources.overview_share
import io.ymusic.ui.resources.overview_sources
import io.ymusic.ui.resources.overview_this_device
import io.ymusic.ui.resources.overview_top_albums
import io.ymusic.ui.resources.overview_top_artists
import io.ymusic.ui.resources.overview_top_tracks
import io.ymusic.ui.resources.overview_tracks
import io.ymusic.ui.resources.overview_year
import io.ymusic.ui.resources.year_title
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

private enum class OverviewSpan { Month, Year }

/** A period: [month] is 1–12 for a month, null for the whole [year]. */
private data class OverviewPeriod(val year: Int, val month: Int?) {
    val start: LocalDate get() = LocalDate(year, month ?: 1, 1)
    val end: LocalDate get() = if (month == null) LocalDate(year + 1, 1, 1) else start.plus(DatePeriod(months = 1))
    fun previous() = if (month == null) copy(year = year - 1) else if (month == 1) OverviewPeriod(year - 1, 12) else copy(month = month - 1)
    fun next() = if (month == null) copy(year = year + 1) else if (month == 12) OverviewPeriod(year + 1, 1) else copy(month = month + 1)
}

private class Ranked(val title: String, val subtitle: String?, val art: String?, val plays: Int, val minutes: Long)

private class Overview(
    val listens: List<Listen>,
    val minutes: Long,
    val tracks: List<Ranked>,
    val artists: List<Ranked>,
    val albums: List<Ranked>,
    val buckets: List<Long>,
    val peakHour: Int?,
    val sources: List<Pair<ListenKind, Long>>,
    val topItems: List<PlayableItem>,
)

private const val TOP = 5
private const val ALL_DEVICES = "\u0000all"
private const val THIS_DEVICE = "\u0000this"
private const val TOP_QUEUE = 50

private fun overviewOf(listens: List<Listen>, period: OverviewPeriod, zone: TimeZone): Overview {
    fun minutes(of: List<Listen>) = of.sumOf { it.listenedMs } / 60_000
    fun rank(groups: Map<*, List<Listen>>, ranked: (List<Listen>) -> Ranked) =
        groups.values.sortedWith(compareByDescending<List<Listen>> { it.size }.thenByDescending { g -> g.sumOf { it.listenedMs } }).map(ranked)
    val music = listens.filter { it.kind != ListenKind.Podcast }
    val tracks = rank(music.groupBy { it.title.lowercase() to it.artist?.lowercase() }) { g ->
        Ranked(g.first().title, g.first().artist, g.firstNotNullOfOrNull { it.art }, g.size, minutes(g))
    }
    val artists = rank(music.filter { it.artist != null }.groupBy { it.artist!!.lowercase() }) { g ->
        Ranked(g.first().artist!!, null, g.firstNotNullOfOrNull { it.art }, g.size, minutes(g))
    }
    val albums = rank(music.filter { it.album != null }.groupBy { it.album!!.lowercase() to it.artist?.lowercase() }) { g ->
        Ranked(g.first().album!!, g.first().artist, g.firstNotNullOfOrNull { it.art }, g.size, minutes(g))
    }
    val times = listens.map { Instant.fromEpochMilliseconds(it.at).toLocalDateTime(zone) to it }
    val bucketCount = if (period.month == null) 12 else (period.end.toEpochDays() - period.start.toEpochDays()).toInt()
    val buckets = LongArray(bucketCount)
    times.forEach { (t, l) ->
        val i = if (period.month == null) t.month.ordinal else t.day - 1
        if (i in buckets.indices) buckets[i] += l.listenedMs
    }
    val hours = LongArray(24)
    times.forEach { (t, l) -> hours[t.hour] += l.listenedMs }
    val topItems = music.groupBy { it.title.lowercase() to it.artist?.lowercase() }.values
        .sortedByDescending { it.size }
        .mapNotNull { g -> g.firstNotNullOfOrNull { it.item } }
        .take(TOP_QUEUE)
    return Overview(
        listens = listens,
        minutes = minutes(listens),
        tracks = tracks,
        artists = artists,
        albums = albums,
        buckets = buckets.map { it / 60_000 },
        peakHour = hours.indices.maxByOrNull { hours[it] }?.takeIf { hours[it] > 0 },
        sources = listens.groupBy { it.kind }.map { (k, g) -> k to g.sumOf { it.listenedMs } }.sortedByDescending { it.second },
        topItems = topItems,
    )
}

/**
 * What was heard in a month or a year, from the listen log: minutes, plays, a bar per day or month, the top tracks,
 * artists and albums, when and where. With its auto-play switch on, it plays the top tracks on opening unless
 * something already plays; it shares itself as an image.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalTime::class)
@Composable
internal fun ListeningOverviewScreen(graph: AppGraph, coordinator: PlaybackCoordinator) {
    val log = graph.playHistory?.listens
    val logger = remember { graph.logger?.fork("listening-overview") }
    val zone = remember { TimeZone.currentSystemDefault() }
    val today = remember { Clock.System.now().toLocalDateTime(zone).date }
    var span by rememberSaveable { mutableStateOf(OverviewSpan.Month) }
    var year by rememberSaveable { mutableStateOf(today.year) }
    var month by rememberSaveable { mutableStateOf(today.month.ordinal + 1) }
    val period = OverviewPeriod(year, if (span == OverviewSpan.Month) month else null)
    val current = OverviewPeriod(today.year, if (span == OverviewSpan.Month) today.month.ordinal + 1 else null)
    var first by remember { mutableStateOf<LocalDate?>(null) }
    var periodListens by remember(period) { mutableStateOf<List<Listen>?>(null) }
    var device by rememberSaveable { mutableStateOf(ALL_DEVICES) }
    var errorCode by remember { mutableStateOf<String?>(null) }
    var reloads by remember { mutableStateOf(0) }
    LaunchedEffect(graph) {
        try {
            graph.historySync?.pullNow()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger?.log(Logger.Level.WARN, "linked devices' listens could not be copied", e)
        }
    }
    LaunchedEffect(log, period, reloads) {
        if (log == null) {
            periodListens = emptyList()
            return@LaunchedEffect
        }
        log.changes.onStart { emit(Unit) }.collect {
            try {
                first = log.firstAt()?.let { Instant.fromEpochMilliseconds(it).toLocalDateTime(zone).date }
                periodListens = log.between(period.start.atStartOfDayIn(zone).toEpochMilliseconds(), period.end.atStartOfDayIn(zone).toEpochMilliseconds())
                errorCode = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger?.log(Logger.Level.WARN, "the listening overview failed to load", e)
                errorCode = "E60072"
            }
        }
    }
    val devices = remember(periodListens) { periodListens.orEmpty().mapNotNull { it.device }.distinct().sorted() }
    val overview = remember(periodListens, device, devices) {
        periodListens?.let { listens ->
            val shown = when (device) {
                ALL_DEVICES -> listens
                THIS_DEVICE -> listens.filter { it.device == null }
                in devices -> listens.filter { it.device == device }
                else -> listens
            }
            overviewOf(shown, period, zone)
        }
    }
    val autoPlay by remember(graph) { graph.settings.flow(AppSettings.overviewAutoPlay) }.collectAsStateWithLifecycle()
    var autoPlayed by rememberSaveable { mutableStateOf(false) }
    val loaded = overview
    LaunchedEffect(loaded, autoPlay) {
        val items = loaded?.topItems.orEmpty()
        if (autoPlay && !autoPlayed && items.isNotEmpty()) {
            autoPlayed = true
            val busy = coordinator.player.status.value.playWhenReady && coordinator.player.queue.value.currentItem != null
            if (!busy) coordinator.playItems(items)
        }
    }

    val scope = rememberCoroutineScope()
    val layer = rememberGraphicsLayer()
    val share = graph.shareImage
    val monthNames = stringArrayResource(Res.array.month_names)
    val periodLabel = if (period.month == null) "${period.year}" else "${monthNames[period.month - 1].replaceFirstChar { it.uppercase() }} ${period.year}"

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = LocalMiniPlayerInset.current + 16.dp)) {
        TrackScroll { false }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        ) {
            OverviewSpan.entries.forEachIndexed { index, entry ->
                ToggleButton(
                    checked = span == entry,
                    onCheckedChange = { span = entry },
                    shapes = if (index == 0) ButtonGroupDefaults.connectedLeadingButtonShapes() else ButtonGroupDefaults.connectedTrailingButtonShapes(),
                    modifier = Modifier.weight(1f).semantics { role = Role.RadioButton },
                ) {
                    Text(stringResource(if (entry == OverviewSpan.Month) Res.string.overview_month else Res.string.overview_year))
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            val firstDay = first
            IconButton(
                enabled = firstDay != null && firstDay < period.start,
                onClick = { period.previous().let { year = it.year; it.month?.let { m -> month = m } } },
            ) { Icon(Symbols.Default.ChevronLeft, stringResource(Res.string.overview_previous)) }
            AnimatedContent(periodLabel, Modifier.weight(1f), label = "period") { label ->
                Text(label, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
            IconButton(
                enabled = period.start < current.start,
                onClick = { period.next().let { year = it.year; it.month?.let { m -> month = m } } },
            ) { Icon(Symbols.Default.ChevronRight, stringResource(Res.string.overview_next)) }
        }
        if (devices.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TabPill(stringResource(Res.string.overview_all_devices), selected = device == ALL_DEVICES || (device != THIS_DEVICE && device !in devices)) {
                    device = ALL_DEVICES
                }
                TabPill(stringResource(Res.string.overview_this_device), selected = device == THIS_DEVICE) { device = THIS_DEVICE }
                devices.forEach { name -> TabPill(name, selected = device == name) { device = name } }
            }
        }
        val code = errorCode
        when {
            code != null -> ErrorState(code) { reloads++ }
            loaded == null -> Box(Modifier.fillMaxWidth().height(240.dp), contentAlignment = Alignment.Center) { PageLoadingIndicator() }
            loaded.listens.isEmpty() -> EmptyState(
                message = stringResource(Res.string.overview_empty),
                icon = Symbols.Outlined.Equalizer,
                modifier = Modifier.height(320.dp),
                onReload = null,
            )
            else -> {
                if (period.month == null) {
                    val all = periodListens.orEmpty()
                    var showYear by remember(period) { mutableStateOf(false) }
                    Row(
                        Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth()
                            .clip(MaterialTheme.shapes.large)
                            .background(MaterialTheme.colorScheme.tertiaryContainer)
                            .clickable { showYear = true }
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Symbols.Default.AutoAwesome, null, tint = MaterialTheme.colorScheme.onTertiaryContainer)
                        Text(
                            stringResource(Res.string.year_title, "${period.year}"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.weight(1f).padding(start = 12.dp),
                        )
                        Icon(Symbols.Default.ChevronRight, null, tint = MaterialTheme.colorScheme.onTertiaryContainer)
                    }
                    if (showYear) {
                        val recap = remember(all) { yearRecapOf(period.year, all, zone) }
                        YearInMusicDialog(graph, coordinator, recap) { showYear = false }
                    }
                }
                Row(
                    Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (loaded.topItems.isNotEmpty()) {
                        FilledTonalButton(onClick = { coordinator.playItems(loaded.topItems) }, Modifier.weight(1f).fillMaxHeight()) {
                            Icon(Symbols.Default.PlayArrow, null, Modifier.size(18.dp))
                            Text(stringResource(Res.string.overview_play_top), Modifier.padding(start = 8.dp))
                        }
                    }
                    if (share != null) {
                        FilledTonalButton(
                            onClick = {
                                scope.launch {
                                    try {
                                        share(layer.toImageBitmap())
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (e: Exception) {
                                        logger?.log(Logger.Level.WARN, "the overview image could not be shared", e)
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        ) {
                            Icon(Symbols.Outlined.Share, null, Modifier.size(18.dp))
                            Text(stringResource(Res.string.overview_share), Modifier.padding(start = 8.dp))
                        }
                    }
                }
                val surface = MaterialTheme.colorScheme.surface
                Column(
                    Modifier.fillMaxWidth()
                        .drawWithContent {
                            layer.record { this@drawWithContent.drawContent() }
                            drawLayer(layer)
                        }
                        .background(surface)
                        .padding(vertical = 8.dp),
                ) {
                    OverviewContent(loaded, period, periodLabel)
                }
                val toggleAutoPlay = { scope.launch { graph.settings.put(AppSettings.overviewAutoPlay, !autoPlay) }; Unit }
                SegmentedList(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    ListTile(
                        stringResource(Res.string.overview_auto_play),
                        icon = Symbols.Default.PlayCircleOutline,
                        trailing = { Switch(checked = autoPlay, onCheckedChange = { toggleAutoPlay() }) },
                        onClick = toggleAutoPlay,
                    )
                }
            }
        }
    }
}

@Composable
private fun OverviewContent(overview: Overview, period: OverviewPeriod, periodLabel: String) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(
            Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.primaryContainer).padding(20.dp),
        ) {
            val onContainer = MaterialTheme.colorScheme.onPrimaryContainer
            Text("${stringResource(Res.string.app_name)} · $periodLabel", style = MaterialTheme.typography.labelLarge, color = onContainer)
            Text(
                "${overview.minutes}",
                style = MaterialTheme.typography.displayMedium,
                fontWeight = FontWeight.Bold,
                color = onContainer,
                modifier = Modifier.padding(top = 4.dp),
            )
            Text(stringResource(Res.string.overview_minutes), style = MaterialTheme.typography.titleMedium, color = onContainer)
            Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                Stat("${overview.listens.size}", stringResource(Res.string.overview_plays))
                Stat("${overview.tracks.size}", stringResource(Res.string.overview_tracks))
                Stat("${overview.artists.size}", stringResource(Res.string.overview_artists))
            }
        }
        Section(stringResource(if (period.month == null) Res.string.overview_by_month else Res.string.overview_by_day)) {
            Bars(overview.buckets, period)
            overview.peakHour?.let {
                Text(
                    stringResource(Res.string.overview_peak_hour, "${it.toString().padStart(2, '0')}:00"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
        if (overview.tracks.isNotEmpty()) RankedList(stringResource(Res.string.overview_top_tracks), overview.tracks, Symbols.Default.MusicNote, round = false)
        if (overview.artists.isNotEmpty()) RankedList(stringResource(Res.string.overview_top_artists), overview.artists, Symbols.Outlined.Person, round = true)
        if (overview.albums.isNotEmpty()) RankedList(stringResource(Res.string.overview_top_albums), overview.albums, Symbols.Outlined.Album, round = false)
        if (overview.sources.size > 1) {
            Section(stringResource(Res.string.overview_sources)) {
                val total = overview.sources.sumOf { it.second }.coerceAtLeast(1)
                overview.sources.forEach { (kind, ms) -> SourceShare(kind, ms.toFloat() / total) }
            }
        }
    }
}

@Composable
private fun Stat(value: String, label: String) {
    Column {
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(
        Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surfaceContainer).padding(16.dp),
    ) {
        Text(title, style = ShelfTitleStyle, modifier = Modifier.padding(bottom = 12.dp).semantics { heading() })
        content()
    }
}

@Composable
private fun Bars(minutes: List<Long>, period: OverviewPeriod) {
    val color = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    val max = (minutes.maxOrNull() ?: 0L).coerceAtLeast(1L)
    Canvas(Modifier.fillMaxWidth().height(120.dp)) {
        val gap = if (minutes.size > 12) 3.dp.toPx() else 8.dp.toPx()
        val width = (size.width - gap * (minutes.size - 1)) / minutes.size
        val radius = CornerRadius(width / 2, width / 2)
        minutes.forEachIndexed { i, m ->
            val x = i * (width + gap)
            drawRoundRect(track, Offset(x, 0f), Size(width, size.height), radius)
            val h = size.height * m / max
            if (m > 0) drawRoundRect(color, Offset(x, size.height - h.coerceAtLeast(width)), Size(width, h.coerceAtLeast(width)), radius)
        }
    }
    val labels = if (period.month == null) stringArrayResource(Res.array.month_abbr).let { listOf(it.first(), it[5], it.last()) } else listOf("1", "${minutes.size / 2}", "${minutes.size}")
    Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        labels.forEachIndexed { i, label ->
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
                textAlign = when (i) {
                    0 -> androidx.compose.ui.text.style.TextAlign.Start
                    labels.lastIndex -> androidx.compose.ui.text.style.TextAlign.End
                    else -> androidx.compose.ui.text.style.TextAlign.Center
                },
            )
        }
    }
}

/** A top list under its [ShelfHeader]: one [MediaRow] per entry, its rank on the right. */
@Composable
private fun RankedList(title: String, entries: List<Ranked>, placeholder: ImageVector, round: Boolean) {
    Column {
        ShelfHeader(title, Modifier.semantics { heading() })
        entries.take(TOP).forEachIndexed { index, entry ->
            MediaRow(
                title = entry.title,
                subtitle = listOfNotNull(entry.subtitle, pluralStringResource(Res.plurals.overview_n_plays, entry.plays, entry.plays)).joinToString(" · "),
                lead = MediaRowLead.Art(round = round) { shape -> ArtImage(entry.art, shape) { ThumbPlaceholder(placeholder, 22.dp) } },
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            ) {
                Text(
                    "#${index + 1}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun SourceShare(kind: ListenKind, share: Float) {
    val source = when (kind) {
        ListenKind.Server -> AppSource.Server
        ListenKind.Local -> AppSource.Local
        ListenKind.YouTube -> AppSource.YouTube
        ListenKind.Podcast -> AppSource.Podcasts
    }
    Column(Modifier.padding(bottom = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(source.icon, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(stringResource(source.label), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f).padding(start = 8.dp))
            Text("${(share * 100).toInt()}%", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        }
        val color = MaterialTheme.colorScheme.primary
        val track = MaterialTheme.colorScheme.surfaceContainerHighest
        Canvas(Modifier.fillMaxWidth().padding(top = 6.dp).height(8.dp)) {
            val r = CornerRadius(size.height / 2, size.height / 2)
            drawRoundRect(track, cornerRadius = r)
            drawRoundRect(color, size = Size(size.width * share, size.height), cornerRadius = r)
        }
    }
}
