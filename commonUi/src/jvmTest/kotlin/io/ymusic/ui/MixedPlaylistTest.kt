package io.ymusic.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.test.waitUntilDoesNotExist
import androidx.compose.ui.unit.dp
import io.sonora.core.SonoraCoreContainer
import io.sonora.core.spi.playlists.PlaylistsFeature
import io.sonora.feature.playlists.PlaylistDatabase
import io.sonora.feature.playlists.installPlaylists
import io.ymusic.dynamicengine.DynamicEngineManager
import io.ymusic.dynamicengine.embeddedEngineJsSource
import io.ymusic.mediastore.BetterMediaStore
import io.ymusic.mediastore.mediaStoreJdbcDriver
import io.ymusic.player.PlayableItem
import io.ymusic.player.QueueState
import io.ymusic.settings.InMemorySettingsStore
import io.ymusic.settings.SettingsStore
import io.ymusic.ui.playhistory.MixedSongPlaylists
import io.ymusic.ui.playhistory.PlayHistoryStore
import io.ymusic.ui.playhistory.playHistoryJdbcDriver
import kotlinx.coroutines.runBlocking
import java.io.File
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Mixed playlists: saved from the player's queue, listed in the Library, played from their page; and the v10 migration. */
@OptIn(ExperimentalTestApi::class)
class MixedPlaylistTest {

    private val songs = listOf(
        PlayableItem.YtMedia("AAAAAAAAAAA", title = "Yt song", artist = "Yt artist"),
        PlayableItem.LocalMedia("file:///Music/local.mp3", title = "Local song", artist = "Local artist"),
        PlayableItem.LocalMedia("https://feeds.example/ep1.mp3", title = "Pod episode", artist = "Pod show"),
    )

    private fun engines() = DynamicEngineManager(
        CannedHttp { request, _ -> textResponse(request, "{}", "application/json") },
        appVersion = 1,
        jsSource = embeddedEngineJsSource(),
    )

    @Test
    fun the_player_saves_its_queue_as_a_mixed_playlist() {
        Locale.setDefault(Locale.ENGLISH)
        val engines = engines()
        val history = PlayHistoryStore(playHistoryJdbcDriver(":memory:"))
        val settings = InMemorySettingsStore()
        val core = playlistsCore(history, settings)
        val mixed = mixedOf(core)
        val player = StubPlayer()
        player.queueState.value = QueueState(items = songs, currentIndex = 0)
        try {
            runComposeUiTest {
                setContent {
                    val graph = AppGraph(settings = settings, engines = engines, player = player, playerSurface = {}, core = core, playHistory = history)
                    Box(Modifier.requiredSize(420.dp, 760.dp)) { NowPlayingScreen(graph, PlaybackCoordinator(graph, rememberCoroutineScope()), onClose = {}) }
                }
                waitForIdle()

                // The action row's ⋮ sits above the queue rows' own ⋮.
                val mores = onAllNodesWithActionLabel("More")
                val top = mores.fetchSemanticsNodes().withIndex().filter { !it.value.boundsInRoot.isEmpty }.minBy { it.value.boundsInRoot.top }.index
                mores[top].performClick()
                waitUntilAtLeastOneExists(hasActionLabel("Save queue as playlist"), 10_000)
                onAllNodesWithActionLabel("Save queue as playlist").onFirst().performClick()

                onNode(hasSetTextAction()).performTextReplacement("Mix test")
                onNodeWithText("Create").performClick()
                waitUntil("the playlist is saved", 10_000) { runBlocking { mixed.playlists() }.isNotEmpty() }

                val saved = runBlocking { mixed.playlists() }.single()
                assertEquals("Mix test", saved.name)
                assertEquals(3, saved.size)
                val loaded = runBlocking { mixed.load(saved.id) }!!
                assertEquals(listOf("Yt song", "Local song", "Pod episode"), loaded.items.map { it.displayTitle })
            }
        } finally {
            runBlocking { engines.close() }
        }
    }

    @Test
    fun the_library_lists_mixed_playlists_live_and_plays_from_one() {
        Locale.setDefault(Locale.ENGLISH)
        val engines = engines()
        runBlocking { engines.start() }
        val history = PlayHistoryStore(playHistoryJdbcDriver(":memory:"))
        val store = BetterMediaStore.create(mediaStoreJdbcDriver(":memory:"))
        val settings = InMemorySettingsStore()
        val core = playlistsCore(history, settings, localCore(store))
        val mixed = mixedOf(core)
        runBlocking { mixed.create("Mix test", songs, songs.map { null }) }
        val player = StubPlayer()
        try {
            runComposeUiTest {
                val graph = AppGraph(settings = settings, engines = engines, player = player, playerSurface = {}, core = core, playHistory = history)
                setContent { App(graph, mutableStateOf(AppSection.MergedLibrary)) }

                // The device's slot finishes loading and lists the mixed playlist, marked as such.
                waitUntilAtLeastOneExists(hasText("Playlists"), 20_000)
                onAllNodes(hasText("Playlists")).onFirst().performClick()
                waitUntilAtLeastOneExists(hasText("Mix test"), 20_000)
                waitUntilDoesNotExist(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo), 10_000)
                assertTrue(onAllNodes(hasText("Mixed playlist", substring = true)).fetchSemanticsNodes().isNotEmpty())

                // One saved while the tab is open shows up without leaving it.
                runBlocking { mixed.create("Second mix", songs.take(1), listOf(null)) }
                waitUntilAtLeastOneExists(hasText("Second mix"), 10_000)

                // Its page lists every source's song; a tap plays the whole playlist from there.
                onNodeWithText("Mix test").performClick()
                waitUntilAtLeastOneExists(hasText("Pod episode"), 10_000)
                onNodeWithText("Local song").performClick()
                waitUntil("the playlist plays", 10_000) { player.lastQueue != null }
                assertEquals(listOf("Yt song", "Local song", "Pod episode"), player.lastQueue!!.map { it.displayTitle })
                assertEquals(1, player.lastPlayIndex)

                // Deleting it from its menu takes it out of the Library.
                onAllNodesWithActionLabel("More").onFirst().performClick()
                waitUntilAtLeastOneExists(hasText("Delete playlist"), 10_000)
                onNodeWithText("Delete playlist").performClick()
                waitUntilAtLeastOneExists(hasText("Delete") and hasClickAction(), 10_000)
                onNode(hasText("Delete") and hasClickAction()).performClick()
                waitUntilDoesNotExist(hasText("Mix test"), 10_000)
                assertEquals(listOf("Second mix"), runBlocking { mixed.playlists() }.map { it.name })
            }
        } finally {
            runBlocking { engines.close() }
        }
    }

    @Test
    fun a_version_9_database_gains_the_mixed_playlist_table() {
        val file = File.createTempFile("playhistory", ".db").apply { delete() }
        try {
            playHistoryJdbcDriver(file.path).use { driver ->
                driver.execute(null, "DROP TABLE mixed_playlist", 0)
                driver.execute(null, "PRAGMA user_version = 9", 0)
            }
            playHistoryJdbcDriver(file.path).use { driver ->
                val mixed = mixedOf(playlistsCore(PlayHistoryStore(driver), InMemorySettingsStore()))
                val id = runBlocking { mixed.create("After upgrade", songs, songs.map { null }) }
                assertEquals(3, runBlocking { mixed.load(id) }!!.items.size)
            }
        } finally {
            listOf("", "-wal", "-shm").forEach { File(file.path + it).delete() }
        }
    }

    private fun playlistsCore(history: PlayHistoryStore, settings: SettingsStore, core: SonoraCoreContainer = SonoraCoreContainer()) = core.also {
        installPlaylists(it.features, it.sources, it.uiExtensions, settings, PlaylistDatabase(history.sharedDriver, history.sharedDispatcher), ::localArtUrl, null)
    }

    private fun mixedOf(core: SonoraCoreContainer) = MixedSongPlaylists(core.features.get<PlaylistsFeature>()!!.mixed!!)
}
