package io.sonora.core.design

import androidx.compose.ui.graphics.vector.ImageVector
import kotlinx.coroutines.flow.StateFlow
import org.jetbrains.compose.resources.StringResource

/**
 * A feature's group on the Extensions settings page: its main switch, which turns the feature on or off, then
 * its [options] while it is on.
 */
interface ExtensionSlot : UiExtensionSlot {
    val title: StringResource
    val summary: StringResource
    val icon: ImageVector? get() = null
    val enabled: StateFlow<Boolean>
    val options: List<ExtensionOption> get() = emptyList()

    suspend fun setEnabled(enabled: Boolean)
}

/** One entry of an [ExtensionSlot]'s group; [id] is unique within the group. */
sealed interface ExtensionOption {
    val id: String
    val title: StringResource

    class Switch(
        override val id: String,
        override val title: StringResource,
        val summary: StringResource?,
        val checked: StateFlow<Boolean>,
        val onChange: suspend (Boolean) -> Unit,
    ) : ExtensionOption

    /** One of [choices], each a stored key and its label. */
    class Choice(
        override val id: String,
        override val title: StringResource,
        val choices: List<Pair<String, StringResource>>,
        val selected: StateFlow<String>,
        val onSelect: suspend (String) -> Unit,
    ) : ExtensionOption
}
