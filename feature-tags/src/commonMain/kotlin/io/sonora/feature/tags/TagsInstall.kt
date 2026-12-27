package io.sonora.feature.tags

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.graphics.vector.ImageVector
import io.sonora.core.design.OverlaySlot
import io.sonora.core.design.TrackActionSlot
import io.sonora.core.design.UiExtensionRegistry
import io.sonora.core.model.CanonicalTrack
import io.sonora.core.spi.FeatureRegistry
import io.sonora.core.spi.SourceRegistry
import io.sonora.core.spi.TagEditableCapability
import io.sonora.core.spi.TagEditorFeature
import io.sonora.feature.tags.resources.Res
import io.sonora.feature.tags.resources.tag_edit
import kmpcommon.log.Logger
import kotlinx.coroutines.CoroutineScope
import okio.Source
import org.jetbrains.compose.resources.StringResource

internal const val TAGS_FEATURE = "tags"

/**
 * Installs the tag editor for a platform shell that ships ffmpeg: the [TagEditorFeature], the
 * "Edit tags" action of the songs whose source in [sources] can be retagged, and the editor's dialog. [scope] outlives the
 * dialog, for the cleanup after it closes.
 */
fun installTags(
    features: FeatureRegistry,
    ui: UiExtensionRegistry,
    editor: TagEditor,
    sources: SourceRegistry,
    openDocument: (suspend (mimeTypes: List<String>) -> Source?)?,
    scope: CoroutineScope,
    log: Logger?,
) {
    features.install<TagEditorFeature>(editor)
    ui.register(EditTagsAction(editor, sources))
    ui.register(TagEditorOverlay(editor, openDocument, scope, log))
}

private class EditTagsAction(private val editor: TagEditor, private val sources: SourceRegistry) : TrackActionSlot {
    override val id = TAGS_FEATURE
    override val ownerId = TAGS_FEATURE
    override val icon: ImageVector get() = EditIcon
    override val label: StringResource = Res.string.tag_edit

    override fun isAvailableFor(track: CanonicalTrack): Boolean =
        sources.offer<TagEditableCapability>(track.uri)?.canEditTags(track.uri) == true

    override suspend fun onAction(track: CanonicalTrack) {
        editor.edit(sources.offer<TagEditableCapability>(track.uri)?.tagTarget(track.uri, editor) ?: return)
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
