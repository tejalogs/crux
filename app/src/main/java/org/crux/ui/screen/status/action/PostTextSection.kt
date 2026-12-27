package org.crux.ui.screen.status.action

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.Copy
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.crux.R
import org.crux.data.ai.scribe.PostBrief
import org.crux.data.ai.scribe.PostKind
import org.crux.data.ai.scribe.PostLength
import org.crux.data.ai.scribe.PostLimits
import org.crux.data.ai.scribe.weightedLength
import org.crux.ui.component.FAIcon

private val MOST_FIELD_HEIGHT = 480.dp

/** Which kind of post, the post itself, and the person's own words for it. */
@Composable
internal fun PostTextSection(
    state: PostSheetState,
    post: PostInProgress,
    shorten: (suspend (PostBrief) -> PostBrief?)?,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PostChoices(post = post, onChange = state::change)
        Column {
            PostTextField(post = post, onChange = state::change)
            PostTextFooter(state = state, post = post)
        }
        OwnViewField(post = post, onChange = state::change)
        // A quotation is never reworded, and neither is what somebody posted.
        val canShorten = state.isArticle && post.kind != PostKind.Quote && post.brief.points.isNotEmpty()
        if (shorten != null && canShorten) ShortenRow(state = state, isTextEdited = post.isTextEdited, shorten = shorten)
    }
}

@Composable
private fun PostChoices(
    post: PostInProgress,
    onChange: (PostDraft) -> Unit,
) {
    // Two questions, so two groups: they may stand side by side, but a line never breaks inside "Short, Long".
    FlowRow(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
        // One kind is no choice.
        if (post.brief.kinds.size > 1) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                post.brief.kinds.forEach { kind ->
                    Choice(label = kind.label(), isChosen = kind == post.kind) { onChange(post.draft.copy(chosenKind = kind)) }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PostLength.entries.forEach { length ->
                Choice(label = length.label(), isChosen = length == post.draft.length) { onChange(post.draft.copy(length = length)) }
            }
        }
    }
}

@Composable
private fun Choice(
    label: Int,
    isChosen: Boolean,
    onClick: () -> Unit,
) = FilterChip(selected = isChosen, onClick = onClick, label = { Text(stringResource(label)) })

private fun PostKind.label(): Int =
    when (this) {
        PostKind.KeyPoints -> R.string.post_kind_key_points
        PostKind.OneIdea -> R.string.post_kind_one_idea
        PostKind.Quote -> R.string.post_kind_quote
    }

private fun PostLength.label(): Int =
    when (this) {
        PostLength.Short -> R.string.post_length_short
        PostLength.Long -> R.string.post_length_long
    }

@Composable
private fun PostTextField(
    post: PostInProgress,
    onChange: (PostDraft) -> Unit,
) {
    val count = postCount(post.text, post.draft.length)
    // Room for a whole short post, with large text too; only a long one scrolls inside the field.
    val mostHeight = MOST_FIELD_HEIGHT * LocalDensity.current.fontScale.coerceAtLeast(1f)
    OutlinedTextField(
        value = post.text,
        onValueChange = { onChange(post.withText(it)) },
        label = { Text(stringResource(R.string.post_text_label)) },
        isError = count.isTooLong,
        supportingText = { Text(countWords(count, post.draft.length)) },
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        modifier = Modifier.fillMaxWidth().heightIn(min = 160.dp, max = mostHeight),
    )
}

/** How long a post is, against what fits. */
internal data class PostCount(
    val used: Int,
    val limit: Int,
) {
    val isTooLong: Boolean get() = used > limit
}

/** A short post is counted as X counts it, a long one letter by letter. */
internal fun postCount(
    text: String,
    length: PostLength,
): PostCount =
    when (length) {
        PostLength.Short -> PostCount(weightedLength(text), PostLimits.SHORT)
        PostLength.Long -> PostCount(text.length, PostLimits.LONG)
    }

@Composable
private fun countWords(
    count: PostCount,
    length: PostLength,
): String =
    when (length) {
        PostLength.Short -> stringResource(if (count.isTooLong) R.string.post_count_too_long_x else R.string.post_count_x, count.used, count.limit)
        PostLength.Long ->
            if (count.isTooLong) {
                stringResource(R.string.post_count_too_long_linkedin, count.used, count.limit)
            } else {
                pluralStringResource(R.plurals.post_count_long, count.used, count.used)
            }
    }

/** Copying, and the way back from changes made by hand. */
@Composable
private fun PostTextFooter(
    state: PostSheetState,
    post: PostInProgress,
) {
    val sender = rememberTextSender()
    val scope = rememberCoroutineScope()
    var copied by remember { mutableStateOf<String?>(null) }
    var undone by remember { mutableStateOf<UndoneChange?>(null) }
    FlowRow(itemVerticalAlignment = Alignment.CenterVertically) {
        TextButton(
            enabled = post.text.isNotBlank(),
            onClick = {
                if (sender.copy(post.text, R.string.post_text_copied)) {
                    copied = post.text
                    scope.launch { state.recordUse() }
                }
            },
        ) {
            FAIcon(FontAwesomeIcons.Solid.Copy, contentDescription = null, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(8.dp))
            // Tells what is on the clipboard now, so it goes back to "Copy" with the next change.
            Text(stringResource(if (copied == post.text) R.string.post_copied else R.string.post_copy))
        }
        val change = undone
        when {
            post.isTextEdited ->
                TextButton(
                    onClick = {
                        val after = post.withoutTextEdits()
                        undone = UndoneChange(before = post.draft, after = after)
                        state.change(after)
                    },
                ) { Text(stringResource(R.string.post_undo_edits)) }

            change != null && change.canBeTakenBack(post.draft) ->
                TextButton(onClick = { state.change(change.before) }) { Text(stringResource(R.string.post_restore_edits)) }
        }
    }
}

/** Something the person threw away, and the way to get it back. */
internal data class UndoneChange(
    val before: PostDraft,
    val after: PostDraft,
) {
    /** Only while nothing else was changed: going back would lose that. */
    fun canBeTakenBack(now: PostDraft): Boolean = now == after
}

@Composable
internal fun rememberTextSender(): PostSender {
    val context = LocalContext.current
    return remember(context) { PostSender(context, mayUseGallery = { false }) }
}

@Composable
private fun OwnViewField(
    post: PostInProgress,
    onChange: (PostDraft) -> Unit,
) = OutlinedTextField(
    value = post.draft.ownView,
    onValueChange = { onChange(post.withOwnView(it)) },
    label = { Text(stringResource(R.string.post_own_view_label)) },
    supportingText = {
        Text(stringResource(if (post.isOwnViewLeftOut) R.string.post_own_view_left_out else R.string.post_own_view_help))
    },
    singleLine = true,
    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
    modifier = Modifier.fillMaxWidth(),
)

/** The one use of the model on this sheet. It runs on a tap, says what it did, and can be taken back. */
@Composable
private fun ShortenRow(
    state: PostSheetState,
    isTextEdited: Boolean,
    shorten: suspend (PostBrief) -> PostBrief?,
) {
    val scope = rememberCoroutineScope()
    var job by remember { mutableStateOf<Job?>(null) }
    val shortened = state.draft.shorterLines.size
    Column {
        ShorteningNote(state.shortening, shortened, isTextEdited)
        when {
            state.shortening == Shortening.Running ->
                TextButton(onClick = { job?.cancel() }) { Text(stringResource(R.string.action_cancel)) }

            shortened > 0 -> TextButton(onClick = state::useOriginalLines) { Text(stringResource(R.string.post_shorten_undo)) }
            else ->
                TextButton(onClick = { job = scope.launch { state.shorten(shorten) } }) {
                    Text(stringResource(R.string.post_shorten))
                }
        }
    }
}

@Composable
private fun ShorteningNote(
    shortening: Shortening,
    shortened: Int,
    isTextEdited: Boolean,
) {
    val note =
        when {
            shortening == Shortening.Running -> stringResource(R.string.post_shortening)
            shortened > 0 ->
                pluralStringResource(R.plurals.post_shortened, shortened, shortened) +
                    if (isTextEdited) " " + stringResource(R.string.post_shorten_kept_edits) else ""
            shortening == Shortening.NothingChanged -> stringResource(R.string.post_shorten_nothing)
            else -> return
        }
    Row(
        modifier = Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (shortening == Shortening.Running) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
        Text(text = note, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
