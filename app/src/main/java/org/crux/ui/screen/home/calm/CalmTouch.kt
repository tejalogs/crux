package org.crux.ui.screen.home.calm

import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.PointerInputModifierNode
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.IntSize

/**
 * Tells [onTouch] when a finger goes down on the page and when the last one leaves. It lies over
 * the page but only watches: the page below still gets every touch, and nothing is ever consumed.
 */
internal fun Modifier.watchTouches(onTouch: (Boolean) -> Unit): Modifier = this then TouchWatchElement(onTouch)

/**
 * Keeps touches from the page below. Being hit is enough for that, so nothing is consumed and a
 * sideways swipe still reaches the tabs.
 */
internal fun Modifier.coverTouches(): Modifier =
    pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) awaitPointerEvent()
        }
    }

private data class TouchWatchElement(
    private val onTouch: (Boolean) -> Unit,
) : ModifierNodeElement<TouchWatchNode>() {
    override fun create() = TouchWatchNode(onTouch)

    override fun update(node: TouchWatchNode) {
        node.onTouch = onTouch
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "watchTouches"
    }
}

private class TouchWatchNode(
    var onTouch: (Boolean) -> Unit,
) : Modifier.Node(),
    PointerInputModifierNode {
    private var isDown = false

    override fun onPointerEvent(
        pointerEvent: PointerEvent,
        pass: PointerEventPass,
        bounds: IntSize,
    ) {
        if (pass == PointerEventPass.Initial) update(pointerEvent.changes.any { it.pressed })
    }

    override fun onCancelPointerInput() = update(isTouched = false)

    /** Without this the web page under this node would get no touches at all. */
    override fun sharePointerInputWithSiblings(): Boolean = true

    override fun onDetach() = update(isTouched = false)

    private fun update(isTouched: Boolean) {
        if (isTouched == isDown) return
        isDown = isTouched
        onTouch(isTouched)
    }
}
