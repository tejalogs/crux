package org.crux.ui.screen.browser

import org.crux.data.adblock.BlockerKind
import org.crux.data.adblock.BlockerStatus

/** Which blocker is at work, and what there is to do about it. */
internal enum class BlockerLine(
    /** The person can fetch the full lists right away. */
    val offersLists: Boolean = false,
) {
    /** Brave's engine with the public lists. */
    Brave,

    /** The built-in list; the full ones come by themselves. */
    BuiltInForNow(offersLists = true),

    /** The built-in list; the person has turned off that Crux fetches lists by itself. */
    BuiltInOnly(offersLists = true),
    Getting,
    Failed(offersLists = true),

    /** The built-in list for good: this build has nothing that could read the full ones. */
    BuiltInForGood,
}

/** [comeByThemselves] is the setting "Get site fixes"; [failed] is whether fetching them by hand just did not work. */
internal fun blockerLine(
    status: BlockerStatus,
    comeByThemselves: Boolean,
    failed: Boolean,
): BlockerLine =
    when {
        status.kind == BlockerKind.Brave -> BlockerLine.Brave
        status.engineMissing -> BlockerLine.BuiltInForGood
        status.updating -> BlockerLine.Getting
        failed -> BlockerLine.Failed
        comeByThemselves -> BlockerLine.BuiltInForNow
        else -> BlockerLine.BuiltInOnly
    }

/**
 * The [lists] at work in one short line. A publisher's lists share the first half of their names
 * ("uBlock filters – Privacy"), and that half is enough here.
 */
internal fun listNames(lists: List<String>): String = lists.map { it.substringBefore(" – ").trim() }.distinct().joinToString()
