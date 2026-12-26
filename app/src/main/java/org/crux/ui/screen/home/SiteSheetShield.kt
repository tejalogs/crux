package org.crux.ui.screen.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.Shield
import compose.icons.fontawesomeicons.solid.ShieldHalved
import org.crux.R
import org.crux.ui.component.FAIcon

/** What a site's shield tells at a glance. */
internal enum class ShieldState { Hides, ShownForNow, SteppedBack, Off }

internal fun shieldState(
    settings: SiteWebSettings,
    shown: ShownForNow?,
    steppedBack: SiteHiding.SteppedBack? = null,
    listsHide: Boolean = false,
): ShieldState =
    when (val hiding = siteHiding(settings, shown, paused = emptySet(), nowMs = 0L, steppedBack, listsHide)) {
        SiteHiding.Off -> ShieldState.Off
        is SiteHiding.AllShown -> if (hiding.waits) ShieldState.Hides else ShieldState.ShownForNow
        is SiteHiding.SteppedBack -> ShieldState.SteppedBack
        // With every switch off nothing is hidden either, whatever the big switch says.
        is SiteHiding.On -> if (hiding.isOff) ShieldState.Off else ShieldState.Hides
        is SiteHiding.PartShown -> ShieldState.Hides
    }

/**
 * Opens a site's sheet, from the dock or from the bar of a site's separate screen. The number is how
 * many ads were removed or hidden on the open page. It stands beside the shield in the same color,
 * not in a bubble on top of it: it is there for whoever wants to know, and calls nobody.
 *
 * [adCount] is read in here, so a page that keeps counting redraws this button and nothing around it.
 */
@Composable
internal fun SiteShieldButton(
    site: LiveWebSite,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconSize: Dp = 18.dp,
    adCount: () -> Int = { 0 },
) {
    val state = rememberShieldState(site)
    val ads = if (state == ShieldState.Hides) adCount() else 0
    val label = shieldLabel(site, state, ads)
    Row(
        // Not an IconButton: that is a circle of a fixed width, and a wide number has to fit in.
        modifier =
            modifier
                .widthIn(min = DOCK_TOUCH_SIZE)
                .height(DOCK_TOUCH_SIZE)
                .clickable(
                    interactionSource = null,
                    indication = ripple(bounded = false, radius = DOCK_TOUCH_SIZE / 2),
                    role = Role.Button,
                    onClick = onClick,
                ).semantics { contentDescription = label },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally),
    ) {
        SiteShieldIcon(crossedOut = state != ShieldState.Hides, modifier = Modifier.size(iconSize))
        AdCount(ads)
    }
}

@Composable
private fun rememberShieldState(site: LiveWebSite): ShieldState {
    val context = LocalContext.current
    val settings by remember(context) { LiveWebPrivacyStore.get(context) }.settings.collectAsState()
    val shown by ShowForNow.state.collectAsState()
    return shieldState(settings.site(site), shown[site], rememberSteppedBack(site), rememberListsHide(site))
}

@Composable
private fun shieldLabel(
    site: LiveWebSite,
    state: ShieldState,
    ads: Int,
): String =
    when {
        state == ShieldState.Off -> stringResource(R.string.site_shield_off, site.label)
        state == ShieldState.ShownForNow -> stringResource(R.string.site_shield_shown, site.label)
        state == ShieldState.SteppedBack -> stringResource(R.string.site_shield_stepped_back, site.label)
        ads > 0 -> pluralStringResource(R.plurals.site_shield_ads, ads, site.label, ads)
        else -> stringResource(R.string.site_shield, site.label)
    }

/** Larger than this and the number takes room from the tabs. The sheet says it in the full text size, and TalkBack in words. */
private const val MAX_COUNT_FONT_SCALE = 1.5f

@Composable
private fun AdCount(ads: Int) {
    val label = unreadBadgeLabel(ads) ?: return
    val density = LocalDensity.current
    val capped = Density(density.density, density.fontScale.coerceAtMost(MAX_COUNT_FONT_SCALE))
    CompositionLocalProvider(LocalDensity provides capped) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.clearAndSetSemantics { },
        )
    }
}

/** The shield, with a line through it while the site shows as it is, so the state never rests on color alone. */
@Composable
internal fun SiteShieldIcon(
    crossedOut: Boolean,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
) {
    FAIcon(
        imageVector = if (crossedOut) FontAwesomeIcons.Solid.Shield else FontAwesomeIcons.Solid.ShieldHalved,
        contentDescription = null,
        tint = tint,
        modifier = if (crossedOut) modifier.crossedOut(tint) else modifier,
    )
}

/** Font Awesome has no crossed-out shield, so the line is drawn here, with a gap on both sides like in its other icons. */
private fun Modifier.crossedOut(color: Color): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            val line = size.minDimension * 0.11f
            val from = Offset(size.width * 0.04f, size.height * 0.08f)
            val to = Offset(size.width * 0.96f, size.height * 0.92f)
            drawLine(Color.Black, from, to, strokeWidth = line * 3f, cap = StrokeCap.Round, blendMode = BlendMode.Clear)
            drawLine(color, from, to, strokeWidth = line, cap = StrokeCap.Round)
        }
