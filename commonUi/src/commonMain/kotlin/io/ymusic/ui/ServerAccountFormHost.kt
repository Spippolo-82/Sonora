package io.ymusic.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import io.sonora.core.design.ServerAccountFormSlot
import io.sonora.core.design.collectSlots
import io.sonora.core.spi.server.ServerAccount
import io.sonora.core.spi.server.ServerKind

/** The server sources' sign-in form; nothing where the shell installed none. */
@Composable
internal fun ServerAccountForm(
    graph: AppGraph,
    editing: ServerAccount?,
    onCancel: (() -> Unit)?,
    newKind: ServerKind? = null,
    onSignedIn: suspend (ServerAccount) -> Unit,
) {
    val forms by graph.core.uiExtensions.collectSlots<ServerAccountFormSlot>()
    forms.firstOrNull()?.Content(editing, newKind, { it.icon }, onCancel, onSignedIn)
}
