package org.crux.ui.screen.home.calm

import android.animation.ValueAnimator
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

/** A frame this late means the app was away or stuck; the pause goes on where it was. */
private const val LONGEST_FRAME_MS = 1_000L

/** The ring's size for a badge of 1: room for the disc to swell in between. */
private const val RING_TO_BADGE = 2.375f
private val RING_WIDTH = 4.dp
private const val DISC_AT_REST = 0.62f
private const val DISC_SWELL = 0.24f
private const val TURN = 360f
private const val TOP = -90f

/** How much of a pause has passed while it was on the screen. */
@Stable
internal class PauseClock(
    val totalMs: Long,
    passedMs: Long = 0,
) {
    var passedMs: Long by mutableLongStateOf(passedMs.coerceIn(0, totalMs))
        private set

    /** Read this in composition: it changes once, where [progress] changes with every frame. */
    val isOver: Boolean by derivedStateOf { this.passedMs >= totalMs }

    val progress: Float
        get() = if (totalMs <= 0) 1f else passedMs.toFloat() / totalMs

    /**
     * Runs until the pause is over. It measures frames itself, because an animation would be over
     * at once on a phone with animations turned off, and the pause with it.
     */
    suspend fun run() {
        var last = withFrameMillis { it }
        while (!isOver) {
            withFrameMillis { now ->
                passedMs = (passedMs + (now - last).coerceIn(0, LONGEST_FRAME_MS)).coerceAtMost(totalMs)
                last = now
            }
        }
    }

    /** Where the pause stands now, which the session knows: it may have been away for a while. */
    fun goOnFrom(passedMs: Long) {
        this.passedMs = passedMs.coerceIn(0, totalMs)
    }
}

/** True when animations are turned off in Android's settings. */
internal fun isMotionOff(): Boolean = !ValueAnimator.areAnimatorsEnabled()

/**
 * The seconds left, as one slow breath around [content]: a ring that closes while a soft disc
 * swells and settles once. With animations off nothing moves; the ring is empty, then full.
 */
@Composable
internal fun CalmBreath(
    clock: PauseClock,
    isStill: Boolean,
    badgeSize: Dp,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val disc = MaterialTheme.colorScheme.surfaceContainerHigh
    val track = MaterialTheme.colorScheme.outlineVariant
    val ring = MaterialTheme.colorScheme.primary
    Box(
        modifier =
            modifier.size(badgeSize * RING_TO_BADGE).drawBehind {
                val shown = if (isStill) (if (clock.isOver) 1f else 0f) else clock.progress
                val breath = if (isStill) 0f else sin(PI * clock.progress).toFloat()
                drawBreath(shown = shown, breath = breath, disc = disc, track = track, ring = ring)
            },
        contentAlignment = Alignment.Center,
    ) { content() }
}

private fun DrawScope.drawBreath(
    shown: Float,
    breath: Float,
    disc: Color,
    track: Color,
    ring: Color,
) {
    val width = RING_WIDTH.toPx()
    val radius = (size.minDimension - width) / 2
    drawCircle(color = disc, radius = radius * (DISC_AT_REST + DISC_SWELL * breath))
    drawCircle(color = track, radius = radius, style = Stroke(width))
    if (shown > 0f) {
        drawArc(
            color = ring,
            startAngle = TOP,
            sweepAngle = TURN * shown,
            useCenter = false,
            topLeft = Offset(center.x - radius, center.y - radius),
            size = Size(radius * 2, radius * 2),
            style = Stroke(width, cap = StrokeCap.Round),
        )
    }
}
