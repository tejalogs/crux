package org.crux.ui.screen.status.action

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.ArrowLeft
import compose.icons.fontawesomeicons.solid.ArrowRight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.crux.R
import org.crux.data.ai.scribe.SlideDeck
import org.crux.data.ai.scribe.imageDescription
import org.crux.ui.component.FAIcon

private const val SLIDE_SHAPE = SlideRenderer.WIDTH.toFloat() / SlideRenderer.HEIGHT
private val SLIDE_CORNER = RoundedCornerShape(12.dp)

/** Shows enough of the next slide to say that there is one. */
private val SLIDE_SIDES = 36.dp

/** The slides to swipe through. Each is the very picture that is saved and sent, only smaller. */
@Composable
internal fun SlidePager(
    deck: SlideDeck,
    pager: PagerState,
) {
    HorizontalPager(
        state = pager,
        contentPadding = PaddingValues(horizontal = SLIDE_SIDES),
        pageSpacing = 12.dp,
        modifier = Modifier.fillMaxWidth(),
    ) { index ->
        if (index in deck.slides.indices) SlidePicture(deck = deck, index = index)
    }
}

@Composable
private fun SlidePicture(
    deck: SlideDeck,
    index: Int,
) {
    val context = LocalContext.current
    val words = remember(context) { SlideWords.from(context) }
    var width by remember { mutableIntStateOf(0) }
    // The old picture stays until the new one is drawn, so typing does not make it flicker.
    val picture by produceState<ImageBitmap?>(null, deck, index, words, width) {
        if (width > 0) {
            value =
                withContext(Dispatchers.Default) {
                    SlideRenderer.bitmap(deck, index, width = minOf(width, SlideRenderer.WIDTH), words = words).asImageBitmap()
                }
        }
    }
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .aspectRatio(SLIDE_SHAPE)
                .onSizeChanged { width = it.width }
                .clip(SLIDE_CORNER)
                .background(Color(slideColors(deck.template).background))
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, SLIDE_CORNER),
    ) {
        picture?.let {
            Image(
                bitmap = it,
                contentDescription =
                    stringResource(R.string.post_slide_described, index + 1, deck.slides.size, imageDescription(deck.slides[index])),
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/** An empty slide in the place of the first one. */
@Composable
internal fun SlideFrameWhileLoading() =
    Box(
        Modifier
            .padding(horizontal = SLIDE_SIDES)
            .fillMaxWidth()
            .aspectRatio(SLIDE_SHAPE)
            .clip(SLIDE_CORNER)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
    )

/** Where one is in the slides, and buttons for whoever cannot swipe. */
@Composable
internal fun SlidePosition(
    pager: PagerState,
    count: Int,
) {
    val scope = rememberCoroutineScope()
    val current = pager.currentPage.coerceAtMost(count - 1)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SlideArrow(FontAwesomeIcons.Solid.ArrowLeft, R.string.post_slide_previous, isUsable = current > 0) {
            scope.launch { pager.animateScrollToPage(current - 1) }
        }
        Text(text = stringResource(R.string.slide_position, current + 1, count), style = MaterialTheme.typography.bodyMedium)
        SlideArrow(FontAwesomeIcons.Solid.ArrowRight, R.string.post_slide_next, isUsable = current < count - 1) {
            scope.launch { pager.animateScrollToPage(current + 1) }
        }
    }
}

@Composable
private fun SlideArrow(
    icon: ImageVector,
    label: Int,
    isUsable: Boolean,
    onClick: () -> Unit,
) = IconButton(onClick = onClick, enabled = isUsable, modifier = Modifier.size(48.dp)) {
    FAIcon(imageVector = icon, contentDescription = stringResource(label), modifier = Modifier.size(16.dp))
}
