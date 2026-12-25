package org.crux.ui.screen.home.calm

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.Clock
import compose.icons.fontawesomeicons.solid.Moon
import org.crux.R
import org.crux.ui.component.FAIcon
import org.crux.ui.screen.crux.CruxPlatform
import org.crux.ui.screen.crux.PlatformBadge
import org.crux.ui.screen.home.LiveWebSite
import org.crux.ui.screen.home.label

private val SIDE_PADDING = 24.dp
private val WIDEST = 480.dp

/** Below this height, with the size of the text taken into account, the picture shrinks so that the words fit. */
private val TIGHT_HEIGHT = 420.dp

/** The parts of a cover that give way when there is little room. */
private data class CoverRoom(
    val badge: Dp,
    val gap: Dp,
    val around: Dp,
)

private val ROOMY = CoverRoom(badge = 64.dp, gap = 28.dp, around = 24.dp)
private val TIGHT = CoverRoom(badge = 36.dp, gap = 14.dp, around = 12.dp)

/** The pause: the site, one breath, today's fact if there is one, and two equal buttons. */
@Composable
internal fun CalmPauseCover(
    site: LiveWebSite,
    words: CalmWords,
    clock: PauseClock,
    isStill: Boolean,
    actions: CalmActions,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    takesFocus: Boolean = true,
) {
    val isReady = clock.isOver
    val ready = stringResource(R.string.calm_open_site_ready, site.label)
    CoverPage(
        paneTitle = words.spoken,
        modifier = modifier,
        contentPadding = contentPadding,
        middle = { room ->
            CalmBreath(
                clock = clock,
                isStill = isStill,
                badgeSize = room.badge,
                // One polite word when the button can be pressed; the seconds are never read out.
                modifier =
                    Modifier.clearAndSetSemantics {
                        liveRegion = LiveRegionMode.Polite
                        if (isReady) contentDescription = ready
                    },
            ) { PlatformBadge(platform = CruxPlatform.forSite(site), size = room.badge) }
            Spacer(Modifier.height(room.gap))
            CoverTexts(words, takesFocus)
        },
        bottom = {
            CalmButtons(
                words = words,
                actions = actions,
                isReady = isReady,
                waitingText = stringResource(R.string.calm_open_site_waiting),
            )
            CalmLinks(actions, Modifier.padding(top = 8.dp))
        },
    )
}

/** Every other cover: a resting site, the check while scrolling, the daily limit and the night. */
@Composable
internal fun CalmQuestionCover(
    stop: CalmStop,
    site: LiveWebSite,
    words: CalmWords,
    actions: CalmActions,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    takesFocus: Boolean = true,
) {
    CoverPage(
        paneTitle = words.spoken,
        modifier = modifier,
        contentPadding = contentPadding,
        middle = { room ->
            QuestionPicture(stop, site, room.badge)
            Spacer(Modifier.height(room.gap))
            CoverTexts(words, takesFocus)
        },
        bottom = {
            CalmButtons(words = words, actions = actions)
            CalmLinks(actions, Modifier.padding(top = 8.dp))
        },
    )
}

/**
 * What the question is about: the sites it counted, or a moon and a clock for what belongs to no
 * single site. The title says the same, so a screen reader skips the picture.
 */
@Composable
private fun QuestionPicture(
    stop: CalmStop,
    site: LiveWebSite,
    size: Dp,
) {
    FlowRow(
        modifier = Modifier.clearAndSetSemantics {},
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        when (stop) {
            is CalmStop.Night -> SignBadge(FontAwesomeIcons.Solid.Moon, size)
            is CalmStop.DailyLimit -> SignBadge(FontAwesomeIcons.Solid.Clock, size)
            is CalmStop.CheckIn -> stop.sites.forEach { PlatformBadge(platform = CruxPlatform.forSite(it), size = size) }
            else -> PlatformBadge(platform = CruxPlatform.forSite(site), size = size)
        }
    }
}

@Composable
private fun SignBadge(
    icon: ImageVector,
    size: Dp,
) {
    Box(
        modifier = Modifier.size(size).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        FAIcon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(size * 0.4f),
        )
    }
}

/** The page under it gets no touches. The texts sit in the middle, the buttons within reach of a thumb. */
@Composable
private fun CoverPage(
    paneTitle: String,
    modifier: Modifier,
    contentPadding: PaddingValues,
    middle: @Composable (CoverRoom) -> Unit,
    bottom: @Composable () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier =
            modifier
                .fillMaxSize()
                .coverTouches()
                .semantics {
                    this.paneTitle = paneTitle
                    isTraversalGroup = true
                },
    ) {
        BoxWithConstraints(Modifier.fillMaxSize().padding(contentPadding), contentAlignment = Alignment.TopCenter) {
            val viewport = maxHeight
            val room = if (viewport / LocalDensity.current.fontScale < TIGHT_HEIGHT) TIGHT else ROOMY
            Column(
                // At least as tall as the screen, so the middle stays in the middle; taller with large text.
                modifier =
                    Modifier
                        .verticalScroll(rememberScrollState())
                        .heightIn(min = viewport)
                        .widthIn(max = WIDEST)
                        .fillMaxWidth()
                        .padding(horizontal = SIDE_PADDING, vertical = 8.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Nothing at the top: with the space shared out evenly, this keeps the middle in the middle.
                Spacer(Modifier.height(0.dp))
                Column(
                    modifier = Modifier.padding(vertical = room.around),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) { middle(room) }
                Column(horizontalAlignment = Alignment.CenterHorizontally) { bottom() }
            }
        }
    }
}

@Composable
private fun CoverTexts(
    words: CalmWords,
    takesFocus: Boolean,
) {
    CalmTitle(text = words.title, style = MaterialTheme.typography.headlineMedium, takesFocus = takesFocus)
    words.detail?.let {
        Spacer(Modifier.height(10.dp))
        Text(
            text = it,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * A stop's title. It takes the focus when it comes on the screen, so a screen reader starts there
 * and not in the page behind. A tab that is only next to the one in view must not take it.
 */
@Composable
internal fun CalmTitle(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    takesFocus: Boolean = true,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(takesFocus) { if (takesFocus) runCatching { focus.requestFocus() } }
    Text(
        text = text,
        style = style,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        modifier = modifier.focusRequester(focus).focusable().semantics { heading() },
    )
}
