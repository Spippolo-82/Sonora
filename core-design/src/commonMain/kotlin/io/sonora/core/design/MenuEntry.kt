package io.sonora.core.design

import androidx.compose.ui.graphics.vector.ImageVector

/** One command of a menu or a sheet of actions: every command shows its icon beside its label. */
class MenuEntry(val label: String, val icon: ImageVector, val onClick: () -> Unit)
