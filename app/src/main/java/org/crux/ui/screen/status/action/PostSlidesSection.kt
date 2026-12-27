package org.crux.ui.screen.status.action

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import org.crux.R
import org.crux.data.ai.scribe.SlideDeck

/** The slides as the pictures they become, how they look, and changes to them. */
@Composable
internal fun PostSlidesSection(
    state: PostSheetState,
    post: PostInProgress,
) {
    val deck = state.deck
    val fresh = state.freshDeck
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SheetHeading(R.string.post_slides_title)
        when {
            // The frame keeps the room, so nothing jumps when the pictures come.
            deck == null || fresh == null -> SlideFrameWhileLoading()
            !fresh.saysSomething(state.isArticle) ->
                Text(
                    text = stringResource(R.string.post_slides_too_little),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            else -> Slides(state, post, deck, fresh)
        }
    }
}

@Composable
internal fun SheetHeading(text: Int) =
    Text(
        text = stringResource(text),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.semantics { heading() },
    )

@Composable
private fun Slides(
    state: PostSheetState,
    post: PostInProgress,
    deck: SlideDeck,
    fresh: SlideDeck,
) {
    val pager = rememberPagerState { deck.slides.size }
    val current = pager.currentPage.coerceIn(0, deck.slides.lastIndex)
    SlidePager(deck = deck, pager = pager)
    SlidePosition(pager = pager, count = deck.slides.size)
    state.overfull[current]?.let { parts ->
        OverfullSlideNote(parts = parts.size, onShareOut = { state.change(post.withSlideSharedOut(fresh, current, parts)) })
    }
    PicturesSwitch(isOn = state.draft.withPictures) { state.change(state.draft.copy(withPictures = it)) }
    PostFold(R.string.post_slides_change, R.string.post_slides_change_help) {
        SlideButtons(state = state, post = post, deck = deck, fresh = fresh, current = current)
        SlideTemplates(chosen = deck.template, onChoose = state::choose)
        OutlinedTextField(
            value = state.byline,
            onValueChange = state::nameOnSlides,
            label = { Text(stringResource(R.string.post_slides_name)) },
            supportingText = { Text(stringResource(R.string.post_slides_name_help)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** Changing the slide in front, taking it out, and the way back from both. */
@Composable
private fun SlideButtons(
    state: PostSheetState,
    post: PostInProgress,
    deck: SlideDeck,
    fresh: SlideDeck,
    current: Int,
) {
    var isEditing by rememberSaveable { mutableStateOf(false) }
    var removed by remember { mutableStateOf<UndoneChange?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = { isEditing = !isEditing }) {
                Text(stringResource(if (isEditing) R.string.post_slide_edit_done else R.string.post_slide_edit))
            }
            // The last slide names the source, and that belongs to every set of slides.
            if (current != deck.slides.lastIndex) {
                TextButton(
                    onClick = {
                        val after = post.withoutSlide(fresh, current)
                        removed = UndoneChange(before = post.draft, after = after)
                        state.change(after)
                    },
                ) { Text(stringResource(R.string.post_slide_remove)) }
            }
            SlideWayBack(state = state, post = post, removed = removed, onUndone = { removed = it })
        }
        if (isEditing) {
            SlideEditor(
                slide = deck.slides[current],
                onText = { state.change(post.withSlideText(fresh, current, it)) },
                onDetail = { state.change(post.withSlideDetail(fresh, current, it)) },
            )
        }
    }
}

@Composable
private fun SlideWayBack(
    state: PostSheetState,
    post: PostInProgress,
    removed: UndoneChange?,
    onUndone: (UndoneChange) -> Unit,
) {
    when {
        removed != null && removed.canBeTakenBack(post.draft) ->
            TextButton(onClick = { state.change(removed.before) }) { Text(stringResource(R.string.crux_action_undo)) }

        post.areSlidesEdited ->
            TextButton(
                onClick = {
                    val after = post.withoutSlideEdits()
                    onUndone(UndoneChange(before = post.draft, after = after))
                    state.change(after)
                },
            ) { Text(stringResource(R.string.post_slides_undo_all)) }
    }
}
