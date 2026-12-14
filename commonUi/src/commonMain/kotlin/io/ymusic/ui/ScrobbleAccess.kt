package io.ymusic.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import io.sonora.core.spi.ScrobbleAccount
import io.sonora.core.spi.ScrobbleFeature
import io.sonora.core.spi.ScrobbleService
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf

/** Scrobbling as the shell installed it; null on a shell without it. */
internal val AppGraph.scrobble: ScrobbleFeature? get() = core.features.get<ScrobbleFeature>()

@OptIn(ExperimentalCoroutinesApi::class)
@Composable
internal fun rememberScrobbleAccounts(graph: AppGraph): State<Map<ScrobbleService, ScrobbleAccount>> {
    val accounts = remember(graph) {
        graph.core.features.observe<ScrobbleFeature>().flatMapLatest { it?.accounts ?: flowOf(emptyMap()) }
    }
    return accounts.collectAsState(emptyMap())
}
