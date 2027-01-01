package org.crux.ui.screen.status.action

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.crux.data.ai.scribe.PostBrief
import org.crux.data.ai.scribe.PostKind
import org.crux.data.ai.scribe.PostSource
import org.crux.data.ai.scribe.PostWriter
import org.crux.data.ai.scribe.Slide
import org.crux.data.ai.scribe.SlideDeck
import org.crux.data.ai.scribe.SlideDesigner
import org.crux.data.ai.scribe.SlideLayout
import org.crux.data.ai.scribe.SlideTemplate
import org.crux.data.repository.DebugRepository

private const val PAUSE_IN_TYPING_MILLIS = 400L

/** What came of a tap on "Shorten". */
internal sealed interface Shortening {
    data object Idle : Shortening

    data object Running : Shortening

    data class Done(
        val lines: Int,
    ) : Shortening

    data object NothingChanged : Shortening
}

/** Holds what the post sheet shows. The slow work, reading the article and fitting the slides, runs beside the screen. */
@Stable
internal class PostSheetState(
    request: PostRequest,
    draft: MutableState<PostDraft>,
    byline: MutableState<String>,
    private val preferences: PostPreferences,
    private val drafts: PostDraftStore,
    private val recordPosted: suspend (link: String) -> Unit,
    private val findFullText: suspend (PostRequest) -> PostRequest = { it },
    private val worker: CoroutineDispatcher = Dispatchers.Default,
) {
    private var request by mutableStateOf(request)
    val source: PostSource get() = request.source

    /** Somebody's post on a social site has no title of its own. */
    val isArticle: Boolean = source.title.isNotBlank()

    private var brief by mutableStateOf<PostBrief?>(null)
    var draft: PostDraft by draft
        private set
    var byline: String by byline
        private set

    /** Null until the article has been read. */
    val post: PostInProgress? by derivedStateOf { brief?.let { PostInProgress(it, this.draft) } }

    private var freshDecks by mutableStateOf<Map<PostKind, SlideDeck>>(emptyMap())

    /** The slides as Crux made them, before any change by hand. */
    val freshDeck: SlideDeck? get() = post?.let { freshDecks[it.kind] }

    /** The slides as they are shown and sent. */
    val deck: SlideDeck? by derivedStateOf { freshDeck?.let { fresh -> post?.deck(fresh, this.byline) } }

    /** Slides whose words do not fit, each with the slides it could be shared out over (none when it cannot). */
    var overfull by mutableStateOf<Map<Int, List<Slide>>>(emptyMap())
        private set

    var shortening by mutableStateOf<Shortening>(Shortening.Idle)
        private set

    /** The post or the descriptions, whichever was copied last. */
    var onClipboard by mutableStateOf<String?>(null)
        private set

    private var broughtBack by mutableStateOf<PostDraft?>(null)

    /** Their work from before Crux was closed is on the screen, and they have not touched it yet. */
    val showsEarlierWork: Boolean get() = broughtBack == draft

    private var isRecorded = false
    private var isClosed = false

    suspend fun readSource() {
        request = findFullText(request)
        if (!draft.hasOwnWork) {
            drafts.find(source)?.let { kept ->
                draft = kept
                broughtBack = kept
            }
        }
        brief =
            withContext(worker) {
                try {
                    PostWriter.brief(source)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // A page of a kind nobody thought of. Its title and link still make an honest post.
                    DebugRepository.error(e)
                    PostBrief(source, points = emptyList())
                }
            }
    }

    suspend fun makeSlides() {
        val post = post ?: return
        val template = draft.template
        val made = withContext(worker) { slidesFor(post.brief, post.kind, template) }
        freshDecks = freshDecks + (post.kind to made)
    }

    suspend fun measureSlides() {
        val deck = deck
        val fresh = freshDeck
        overfull = if (deck == null || fresh == null) emptyMap() else withContext(worker) { overfullSlides(deck, fresh) }
    }

    fun change(draft: PostDraft) {
        this.draft = draft
    }

    fun copied(text: String) {
        onClipboard = text
    }

    /** Runs again with every change, so that only a pause in typing is written. */
    suspend fun keepWork() {
        if (brief == null) return
        delay(PAUSE_IN_TYPING_MILLIS)
        if (isClosed) return
        if (draft.hasOwnWork) drafts.keep(source, draft) else drafts.forget(source)
    }

    /** Closed on purpose: nothing of it is kept. */
    fun close() {
        isClosed = true
        drafts.forget(source)
    }

    fun choose(template: SlideTemplate) {
        draft = draft.copy(template = template)
        preferences.template = template
    }

    fun nameOnSlides(name: String) {
        byline = name
        preferences.byline = name
    }

    /** Runs only on a tap. The lines are swapped in under whatever the person edited, never over it. */
    suspend fun shorten(shorten: suspend (PostBrief) -> PostBrief?) {
        val brief = brief ?: return
        if (shortening == Shortening.Running) return
        shortening = Shortening.Running
        var result: Shortening = Shortening.Idle
        try {
            val lines = shorten(brief)?.shorterLines().orEmpty()
            if (lines.isNotEmpty()) draft = draft.copy(shorterLines = lines)
            result = if (lines.isEmpty()) Shortening.NothingChanged else Shortening.Done(lines.size)
        } finally {
            shortening = result
        }
    }

    fun useOriginalLines() {
        draft = draft.copy(shorterLines = emptyMap())
        shortening = Shortening.Idle
    }

    /** The Digest learns from stories somebody used. Once for each sheet is enough. */
    suspend fun recordUse() {
        val link = request.feedLink ?: return
        if (isRecorded) return
        isRecorded = true
        try {
            withContext(NonCancellable) { recordPosted(link) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // The post is out; that Crux could not note it is no reason to trouble anybody.
            DebugRepository.error(e)
        }
    }
}

/** The slides of one kind of post, measured with this phone's own fonts. */
internal fun slidesFor(
    brief: PostBrief,
    kind: PostKind,
    template: SlideTemplate,
): SlideDeck {
    val deck = SlideRenderer.fitted(SlideDesigner.deck(brief, kind, template))
    if (brief.source.title.isNotBlank()) return deck
    // The source slide says "Read the full article", which a post is not. Its credit reads as well on a plain title slide.
    return deck.copy(slides = deck.slides.map { if (it.layout == SlideLayout.Source) it.copy(layout = SlideLayout.Cover) else it })
}

/** False when an article gave nothing but its title: two slides that say the same are not worth offering. */
internal fun SlideDeck.saysSomething(isArticle: Boolean): Boolean {
    val hasWords = slides.any { it.layout != SlideLayout.Cover && it.layout != SlideLayout.Source }
    return hasWords || (!isArticle && slides.size > 1)
}

/** Only slides changed by hand can be too full: the ones Crux makes are cut to size. */
internal fun overfullSlides(
    deck: SlideDeck,
    fresh: SlideDeck,
): Map<Int, List<Slide>> =
    deck.slides.indices
        .filter { index -> deck.slides[index] !in fresh.slides && !SlideRenderer.fits(deck, index) }
        .associateWith { index -> sharedOut(deck, deck.slides[index]) }

private fun sharedOut(
    deck: SlideDeck,
    slide: Slide,
): List<Slide> {
    val mayBeShared = slide.layout != SlideLayout.Cover && slide.layout != SlideLayout.Source
    if (!mayBeShared) return emptyList()
    return SlideRenderer.fitted(deck.copy(slides = listOf(slide))).slides.takeIf { it.size > 1 }.orEmpty()
}
