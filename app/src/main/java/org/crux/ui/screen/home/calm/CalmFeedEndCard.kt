package org.crux.ui.screen.home.calm

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

private val CARD_SHAPE = RoundedCornerShape(24.dp)
private val WIDEST = 480.dp

/** The page fades from here down; above it the last posts stay as they are. */
private const val FADE_FROM = 0.5f

/** From here down nothing is left of it, so that no half line of a post shows between the card and the dock. */
private const val FADE_TO = 0.85f

/**
 * The end of a feed: a card over its last posts, which stay readable. The page gets no touches, so
 * it does not scroll on until the person has chosen.
 */
@Composable
internal fun CalmFeedEndCard(
    words: CalmWords,
    actions: CalmActions,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    takesFocus: Boolean = true,
) {
    val background = MaterialTheme.colorScheme.background
    // From the same colour without its alpha: from plain Transparent, which is black, a light page would turn grey.
    val fade = Brush.verticalGradient(FADE_FROM to background.copy(alpha = 0f), FADE_TO to background)
    BoxWithConstraints(
        modifier = modifier.fillMaxSize().coverTouches().background(fade).padding(contentPadding),
        contentAlignment = Alignment.BottomCenter,
    ) {
        val tallest = maxHeight
        Surface(
            shape = CARD_SHAPE,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shadowElevation = 6.dp,
            modifier =
                Modifier
                    .padding(12.dp)
                    .widthIn(max = WIDEST)
                    .fillMaxWidth()
                    .heightIn(max = tallest)
                    .semantics {
                        paneTitle = words.spoken
                        isTraversalGroup = true
                    },
        ) {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                CalmTitle(text = words.title, style = MaterialTheme.typography.titleLarge, takesFocus = takesFocus)
                Spacer(Modifier.height(20.dp))
                CalmButtons(words = words, actions = actions, container = background)
                Spacer(Modifier.height(4.dp))
                CalmLinks(actions)
            }
        }
    }
}
