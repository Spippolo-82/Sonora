package io.sonora.ui.library

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.SuspendingPointerInputModifierNode
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.modifier.ModifierLocalModifierNode
import androidx.compose.ui.node.DelegatingNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.requireLayoutCoordinates
import androidx.compose.ui.unit.toSize
import io.ymusic.ui.ModifierLocalItemMenus
import io.ymusic.ui.RootBounds

/** A right click on this item opens the ⋮ menu inside it; the item sits in an `itemList`. */
internal fun Modifier.itemContextClick(): Modifier = then(ItemContextClickElement)

private object ItemContextClickElement : ModifierNodeElement<ItemContextClickNode>() {
    override fun create() = ItemContextClickNode()

    override fun update(node: ItemContextClickNode) = Unit

    override fun equals(other: Any?) = other === this

    override fun hashCode() = 1
}

private class ItemContextClickNode :
    DelegatingNode(),
    ModifierLocalModifierNode {
    init {
        delegate(
            SuspendingPointerInputModifierNode {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed && openMenu(event.changes.first().position)) {
                            event.changes.forEach { it.consume() }
                        }
                    }
                }
            },
        )
    }

    private fun openMenu(at: androidx.compose.ui.geometry.Offset): Boolean {
        val menus = ModifierLocalItemMenus.current ?: return false
        val coordinates = requireLayoutCoordinates()
        val root = coordinates.findRootCoordinates()
        val bounds = Rect(root.localPositionOf(coordinates, androidx.compose.ui.geometry.Offset.Zero), coordinates.size.toSize())
        return menus.openInsideAt(RootBounds(root, bounds), root.localPositionOf(coordinates, at))
    }
}
