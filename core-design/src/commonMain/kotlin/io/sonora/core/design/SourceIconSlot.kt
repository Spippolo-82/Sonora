package io.sonora.core.design

import androidx.compose.ui.graphics.vector.ImageVector

/** The icon of every source of [sourceType], beside its name wherever the app lists sources; a cloud without one. */
interface SourceIconSlot : UiExtensionSlot {
    val sourceType: String
    val icon: ImageVector
}
