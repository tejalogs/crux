package org.crux.ui.screen.settings

// Kept pure so the button, menu and screen-reader paths share one tested rule.
// Returns the same instance when nothing can move, so callers can skip a pointless update.
internal fun <T> List<T>.movedOneStep(
    index: Int,
    step: Int,
): List<T> {
    if (step != -1 && step != 1) return this
    val target = index + step
    if (index !in indices || target !in indices) return this
    return toMutableList().apply { add(target, removeAt(index)) }.toList()
}
