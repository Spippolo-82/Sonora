package io.sonora.feature.tags

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.graphics.vector.ImageVector
import io.sonora.core.design.OverlaySlot
import io.sonora.core.design.TrackActionSlot
import io.sonora.core.design.UiExtensionRegistry
import io.sonora.core.model.CanonicalTrack
import io.sonora.core.spi.FeatureRegistry
import io.sonora.core.spi.TagEditorFeature
import io.sonora.feature.tags.resources.Res
import io.sonora.feature.tags.resources.tag_edit
import io.ymusic.mediastore.BetterMediaStore
import kmpcommon.log.Logger
import kmpcommon.uri.Uri
import kotlinx.coroutines.CoroutineScope
import okio.Source
import org.jetbrains.compose.resources.StringResource

internal const val TAGS_FEATURE = "tags"

/** The source type of the device library's [io.sonora.core.model.MediaUri]s, whose entity id is the file's uri. */
private const val DEVICE_SOURCE = "device"

/**
 * Installs the tag editor for a platform shell that ships ffmpeg: the [TagEditorFeature], the
 * "Edit tags" action of the device library's songs and the editor's dialog. [scope] outlives the
 * dialog, for the cleanup after it closes.
 */
fun installTags(
    features: FeatureRegistry,
    ui: UiExtensionRegistry,
    editor: TagEditor,
    library: BetterMediaStore,
    openDocument: (suspend (mimeTypes: List<String>) -> Source?)?,
    scope: CoroutineScope,
    log: Logger?,
) {
    features.install<TagEditorFeature>(editor)
    ui.register(EditTagsAction(editor, library))
    ui.register(TagEditorOverlay(editor, openDocument, scope, log))
}

private class EditTagsAction(private val editor: TagEditor, private val library: BetterMediaStore) : TrackActionSlot {
    override val id = TAGS_FEATURE
    override val ownerId = TAGS_FEATURE
    override val icon: ImageVector get() = EditIcon
    override val label: StringResource = Res.string.tag_edit

    override fun isAvailableFor(track: CanonicalTrack): Boolean = track.uri.sourceType == DEVICE_SOURCE

    override suspend fun onAction(track: CanonicalTrack) {
        val item = library.findItemByUri(Uri.parse(track.uri.entityId)) ?: return
        editor.edit(LibraryTagTarget(editor, item, track.artworkUrl))
    }
}

private class TagEditorOverlay(
    private val editor: TagEditor,
    private val openDocument: (suspend (mimeTypes: List<String>) -> Source?)?,
    private val scope: CoroutineScope,
    private val log: Logger?,
) : OverlaySlot {
    override val id = TAGS_FEATURE
    override val ownerId = TAGS_FEATURE

    @Composable
    override fun Content() {
        val target = editor.editing.collectAsState().value ?: return
        TagEditorDialog(editor, target, openDocument, scope, log, onDismiss = { editor.editing.value = null })
    }
}
