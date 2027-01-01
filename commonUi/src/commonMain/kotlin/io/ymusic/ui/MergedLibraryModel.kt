package io.ymusic.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import io.sonora.ui.library.LibraryPlaylistEdits
import kotlinx.coroutines.flow.Flow
import org.jetbrains.compose.resources.StringResource

/**
 * One source's share of the Library: for each of its [kinds], [load] tells what it listed last and lists it again.
 */
internal class LibrarySource(
    val key: String,
    val icon: ImageVector,
    val label: String,
    val kinds: Set<SearchKind>,
    /** Extra buttons beside Sort while [SearchKind] is shown, such as adding a podcast. */
    val actions: (@Composable (SearchKind) -> Unit)? = null,
    /** Lists of its own, shown as further tabs while it is the one source picked. */
    val extras: List<LibraryExtra> = emptyList(),
    /** A kind narrowed to the user's favorites, null for a kind it cannot narrow. */
    val favorites: (SearchKind) -> LibraryLoad? = { null },
    /** A kind with the items that have a heart or stars but are not in its list, null where the list has them all. */
    val withMarked: (SearchKind) -> LibraryLoad? = { null },
    /** Kinds of which it lists only what has a heart or stars, and so only while the Library is narrowed to those. */
    val markedKinds: Set<SearchKind> = emptySet(),
    /** The rename and delete dialogs its playlists' menus open. */
    val edits: LibraryPlaylistEdits? = null,
    val load: (SearchKind) -> LibraryLoad,
)

/**
 * A list only one source has, such as genres or a watch history. [shape] is the kind its rows look like; [ordered]
 * keeps the source's own order, with no sorting offered; [marked] when its items can have a heart and stars.
 */
internal class LibraryExtra(
    val id: String,
    val label: StringResource,
    val shape: SearchKind,
    val ordered: Boolean = false,
    val marked: Boolean = false,
    val load: () -> LibraryLoad,
)

/**
 * One kind of a source: [saved] what it listed last, null when nothing is saved; [fresh] emits what it holds so far,
 * growing as pages arrive, and completes once it has everything.
 */
internal class LibraryLoad(val saved: suspend () -> List<SearchHit>?, val fresh: Flow<List<SearchHit>>)

/** The id of the genres of every source at once, while no single source is picked. */
internal const val SHARED_GENRES = "genres"

internal fun LibrarySource.genres(): LibraryExtra? = extras.firstOrNull { it.id.endsWith(".genres") }

/** What another screen asks the Library to show, as the Home's "See all". */
internal class LibraryAsk(val kind: SearchKind, val favorites: Boolean = false, val sort: Int? = null)
