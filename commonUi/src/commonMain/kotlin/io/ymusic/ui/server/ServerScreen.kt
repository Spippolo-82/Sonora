package io.ymusic.ui.server

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.sonora.core.spi.server.ServerAuthException
import io.sonora.ui.server.ServerBrowser
import io.ymusic.ui.AppGraph
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.ServerAccountForm
import io.ymusic.ui.ServerPage
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.nd_bad_credentials
import io.ymusic.ui.resources.nd_connection_error
import org.jetbrains.compose.resources.StringResource

/** What went wrong, in the words the screen shows. */
internal fun errorText(error: Throwable): StringResource =
    if (error is ServerAuthException) Res.string.nd_bad_credentials else Res.string.nd_connection_error

/** The active music server: its sign-in form until an account is saved, then [page] browsed through
 *  `io.sonora.ui.server` (`ServerBrowser` over a `ServerStateHolder`). */
@Composable
fun ServerScreen(
    graph: AppGraph,
    coordinator: PlaybackCoordinator,
    page: ServerPage = ServerPage.Home,
) {
    val servers = graph.servers
    LaunchedEffect(servers) { servers.migrate() }
    val flow = remember(servers) { servers.accountFlow() }
    val account by flow.collectAsState(servers.account())

    val signedIn = account
    if (signedIn == null) {
        ServerAccountForm(graph, editing = null, onCancel = null) { servers.save(it) }
        return
    }
    val server = remember(signedIn) { servers.create(signedIn) }
    ServerBrowser(
        graph = graph,
        server = server,
        coordinator = coordinator,
        page = page,
    )
}
