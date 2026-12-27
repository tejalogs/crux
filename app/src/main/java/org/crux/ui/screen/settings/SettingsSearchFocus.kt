package org.crux.ui.screen.settings

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import org.crux.ui.route.Route

/** A search result's row to bring into view once its screen opens. */
internal data class SettingsFocusRequest(
    val id: String,
    val atMs: Long,
)

/** A request older than this is dropped, so it never fires on a later, unrelated visit. */
internal const val SETTINGS_FOCUS_TTL_MS = 4_000L

/** Lets the new screen lay out and its enter transition finish before scrolling. */
private const val SETTLE_MS = 350L
private const val HIGHLIGHT_HOLD_MS = 500
private const val HIGHLIGHT_FADE_MS = 1_400
private const val HIGHLIGHT_ALPHA = 0.16f

/** Room kept above and below the row, so it lands well inside the screen, not on its edge. */
private val LANDING_MARGIN = 160.dp

/** True when this request targets [id] and is still fresh at [nowMs]. */
internal fun SettingsFocusRequest?.matches(
    id: String,
    nowMs: Long,
    ttlMs: Long = SETTINGS_FOCUS_TTL_MS,
): Boolean = this != null && this.id == id && nowMs - atMs in 0..ttlMs

/** Screens whose rows a result scrolls to. Results for any other route open that screen itself. */
private val ROW_SCREENS: Set<Route.Settings> =
    setOf(
        Route.Settings.Accounts,
        Route.Settings.AppearanceTheme,
        Route.Settings.Behavior,
        Route.Settings.Privacy,
        Route.Settings.AiConfig,
        Route.Settings.Storage,
        Route.Settings.About,
        Route.Settings.Advanced,
        Route.Settings.Calm,
    )

/** "Ads and distractions" has a route of its own for each site, and every one of them has rows. */
private fun hasRows(route: Route.Settings): Boolean = route in ROW_SCREENS || route is Route.Settings.PrivacyTweaks

/** A site's card opens and comes to the top because its route names the site, so it needs no request. */
private val SITE_CARD_IDS: Set<String> = SITES_IN_ORDER.map(::siteSearchId).toSet()

/** Whether opening this result should scroll to a row on its screen (it is a setting, not a screen). */
internal fun SettingsSearchEntry.scrollsToRow(): Boolean = path.isNotEmpty() && hasRows(route) && id !in SITE_CARD_IDS

/** One pending request at a time: set by the search results, taken by the matching row. */
internal object SettingsSearchFocus {
    private val pending = MutableStateFlow<SettingsFocusRequest?>(null)

    fun request(
        id: String,
        nowMs: Long = SystemClock.uptimeMillis(),
    ) {
        pending.value = SettingsFocusRequest(id, nowMs)
    }

    /** The fresh pending id, without taking it (a lazy list uses it to compose the row first). */
    fun pendingId(nowMs: Long = SystemClock.uptimeMillis()): String? =
        pending.value?.takeIf { it.matches(it.id, nowMs) }?.id

    /** Takes the request if it targets [id]; a second call for the same request returns false. */
    fun consume(
        id: String,
        nowMs: Long = SystemClock.uptimeMillis(),
    ): Boolean {
        val current = pending.value
        return current.matches(id, nowMs) && pending.compareAndSet(current, null)
    }

    fun clear() {
        pending.value = null
    }
}

/**
 * Marks a settings row as the place search result [id] lands on: when that result was just tapped,
 * the row scrolls into view and briefly lights up. Rows without a pending request are unchanged.
 */
@Composable
internal fun Modifier.settingsSearchTarget(id: String): Modifier {
    val requester = remember { BringIntoViewRequester() }
    val highlight = remember { Animatable(0f) }
    val tint = MaterialTheme.colorScheme.primary
    val marginPx = with(LocalDensity.current) { LANDING_MARGIN.toPx() }
    var size by remember { mutableStateOf(IntSize.Zero) }
    LaunchedEffect(id) {
        if (!SettingsSearchFocus.consume(id)) return@LaunchedEffect
        delay(SETTLE_MS)
        requester.bringIntoView(Rect(0f, -marginPx, size.width.toFloat(), size.height + marginPx))
        highlight.snapTo(1f)
        highlight.animateTo(0f, tween(durationMillis = HIGHLIGHT_FADE_MS, delayMillis = HIGHLIGHT_HOLD_MS))
    }
    return this
        .onSizeChanged { size = it }
        .bringIntoViewRequester(requester)
        .drawWithContent {
            drawContent()
            if (highlight.value > 0f) drawHighlight(tint.copy(alpha = HIGHLIGHT_ALPHA * highlight.value))
        }
}

private fun DrawScope.drawHighlight(color: Color) {
    drawRoundRect(color = color, cornerRadius = CornerRadius(16.dp.toPx()))
}
