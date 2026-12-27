package org.crux.rss

import java.util.Calendar
import kotlin.random.Random

/**
 * Implicit and explicit on-device reading signals (Aftergleam-inspired weights).
 * Scroll-past is intentionally never recorded so noise never swamps the local model.
 */
internal enum class RssSignalType(
    val weight: Double,
) {
    MORE_LIKE_THIS(0.95),
    READ_DEEPLY(0.90),
    SHARED(0.85),

    /** The reader made a post or slides from it. */
    POSTED(0.85),
    SAVED(0.60),

    /** Neutral: many stories are opened only to see that they are not what the title said. */
    OPENED(0.0),
    LESS_LIKE_THIS(-1.00),
    ;

    companion object {
        fun fromStored(raw: String?): RssSignalType? = entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
    }
}

internal data class RssArticleSignal(
    val articleId: String,
    val type: RssSignalType,
    val createdAt: Long,
)

internal data class RssDigestEntry(
    val article: RssArticle,
    val score: Double,
    val reason: DigestReason,
    val isExplore: Boolean = false,
)

/**
 * Fully on-device, zero-cloud RSS ranker and calm Daily Digest builder.
 *
 * A story scores by what it is (a whole article, a list, a round-up), how often its feed posts and how
 * fresh it is, then by the reader's own taste. The Digest is short on purpose: it takes the best story of
 * each feed first, tells one event once, and stops when what is left is not worth a place.
 */
internal object RssDigestRanker {
    const val MAX_STORIES = 7
    const val MAX_PER_FEED = 2

    /** Below this a story is not offered, however short the day's Digest gets. */
    const val SCORE_FLOOR = 0.50

    /** Taste moves a story by half of this at most, up or down. */
    private const val TASTE_SHARE = 0.30
    private const val FEED_TASTE_SHARE = 0.15
    private const val JITTER_RANGE = 0.02
    private const val LOST_PER_SHOWING = 0.10
    private const val MAX_SHOWINGS = 3
    private const val INTEREST_FROM_PLACE = 0.6

    private const val MINUTES_PER_DAY = 45
    private const val MIN_STORIES_BEFORE_TIME_COUNTS = 3
    private const val UNKNOWN_MINUTES = 5
    private const val UNKNOWN_LONG_FORM_MINUTES = 12

    private data class Candidate(
        val article: RssArticle,
        val score: Double,
        /** The score without the reader's taste. */
        val plainScore: Double,
        val minutes: Int,
        val alsoIn: List<String> = emptyList(),
    )

    /** The reader's taste and what it makes of the stories on offer. */
    private class Reader(
        val taste: Taste,
        private val text: TextVectors,
        private val places: Map<String, Double>,
    ) {
        /** From 0, the last of all by taste, to 1. */
        fun placeOf(article: RssArticle): Double = places[article.id] ?: MIDDLE_PLACE

        fun interestsMetBy(article: RssArticle): List<String> =
            if (placeOf(article) < INTEREST_FROM_PLACE) {
                emptyList()
            } else {
                taste.interestsMetBy(text.byArticle[article.id].orEmpty(), text.titleTerms[article.id].orEmpty())
            }
    }

    /** What the ranker works out once for all articles. */
    private class Desk(
        val articles: List<RssArticle>,
        val signals: List<RssArticleSignal>,
        val nowMs: Long,
        private val feedProfiles: Map<Long, FeedDepthProfile>,
        /** Stories the reader has dealt with or seen often enough. */
        val settled: Set<String>,
    ) {
        private val byFeed = articles.groupBy { it.feedId }
        private val rhythms = byFeed.mapValues { (_, items) -> feedRhythmOf(items.map { it.publishedAt }) }
        private val newest = byFeed.mapValues { (_, items) -> items.maxOf { it.publishedAt } }
        private val longForm = DigestDepthScoring.inferLongFormFeeds(articles)
        private val teasers = DigestDepthScoring.teaserFeeds(articles)
        val feedTastes = feedTastesFrom(articles, signals, nowMs)
        private val types = HashMap<String, ArticleType>()

        /** Asked for twice per story, and a title goes through some thirty patterns. */
        fun typeOf(article: RssArticle): ArticleType = types.getOrPut(article.id) { articleTypeOf(article.title, article.link) }

        fun rhythmOf(article: RssArticle): FeedRhythm = rhythms[article.feedId] ?: FeedRhythm()

        fun profileOf(article: RssArticle): FeedDepthProfile =
            feedProfiles[article.feedId] ?: FeedDepthProfile(isLongForm = article.feedId in longForm)

        fun wordsOf(article: RssArticle): Int? = DigestDepthScoring.wordsOfWholePiece(article, article.feedId in teasers)

        fun ageDays(article: RssArticle): Double = (nowMs - article.publishedAt).coerceAtLeast(0L) / MS_PER_DAY

        fun isNewestOfFeed(article: RssArticle): Boolean = newest[article.feedId] == article.publishedAt

        /** A list of a week's best stories is chosen by its site, so its older entries still belong. */
        fun isInWindow(article: RssArticle): Boolean {
            val window = rhythmOf(article).windowDays
            val isChosenList = profileOf(article).isCuratedDiscussion
            return ageDays(article) <= if (isChosenList) maxOf(window, FeedRhythm.UNKNOWN_WINDOW_DAYS) else window
        }

        fun discussionOf(article: RssArticle): Double =
            DigestDepthScoring.discussionScore(
                article.commentsUrl,
                article.commentCount,
                article.score,
                profileOf(article).isCuratedDiscussion,
            )
    }

    /**
     * Builds a calm, balanced Daily Digest from [articles] using local [signals].
     *
     * @param articles recent stories of every feed, read ones too: they show how often a feed posts and
     *   what the reader already knows.
     * @param daySeed Deterministic seed for the day (defaults to YYYYMMDD) so the digest stays
     *   stable throughout the day and refreshes cleanly each morning.
     * @param feedProfiles Depth hints per feed id (long-form, curated discussion). Feeds without an
     *   entry get a profile inferred from their known word counts.
     * @param offered on how many earlier days each story was shown.
     * @param excluded stories that must not come now, such as those on screen when others are asked for.
     */
    fun buildDailyDigest(
        articles: List<RssArticle>,
        signals: List<RssArticleSignal>,
        nowMs: Long = System.currentTimeMillis(),
        maxItems: Int = MAX_STORIES,
        maxPerFeed: Int = MAX_PER_FEED,
        daySeed: Long = currentDaySeed(nowMs),
        feedProfiles: Map<Long, FeedDepthProfile> = emptyMap(),
        offered: Map<String, Int> = emptyMap(),
        excluded: Set<String> = emptySet(),
    ): List<RssDigestEntry> {
        if (articles.isEmpty() || maxItems <= 0) return emptyList()
        val settled =
            signals.filter { it.type != RssSignalType.OPENED }.mapTo(HashSet()) { it.articleId } +
                offered.filterValues { it >= MAX_SHOWINGS }.keys + excluded
        val desk = Desk(articles, signals, nowMs, feedProfiles, settled)
        val pool = poolOf(desk)
        if (pool.isEmpty()) return emptyList()
        val reader = readerOf(desk, pool)
        val stories = mergeSameStories(pool.map { candidateFor(it, desk, reader, daySeed, offered) }.sortedByDescending { it.score })
        val chosen = choose(stories, maxItems, maxPerFeed)
        return withOneUnreadFeed(chosen, stories, desk, reader.taste, maxItems).map { (candidate, isExplore) ->
            val saysWhyUnread = isExplore && candidate.alsoIn.isEmpty()
            RssDigestEntry(
                article = candidate.article,
                score = candidate.score.coerceIn(0.0, 1.0),
                reason = if (saysWhyUnread) DigestReason(DigestReasonKind.UNREAD_FEED) else reasonOf(candidate, desk, reader),
                isExplore = isExplore,
            )
        }
    }

    private fun readerOf(
        desk: Desk,
        pool: List<RssArticle>,
    ): Reader {
        val judged = desk.signals.filter { it.type.weight != 0.0 }.mapTo(HashSet()) { it.articleId }
        val poolIds = pool.mapTo(HashSet()) { it.id }
        val text = textVectorsOf(desk.articles.filter { it.id in judged && it.id !in poolIds } + pool)
        val taste = learnTaste(text, desk.signals, desk.nowMs)
        return Reader(taste, text, taste.placesOf(text.byArticle.filterKeys { it in poolIds }))
    }

    /** Unread stories still news for their feed, each once, without what the reader knows from elsewhere. */
    private fun poolOf(desk: Desk): List<RssArticle> {
        val offerable =
            DigestDepthScoring
                .dedupeByLink(desk.articles, desk.settled)
                .filter { !it.isRead && desk.isInWindow(it) && desk.typeOf(it) != ArticleType.NOT_A_STORY }
        val known = desk.articles.filter { it.isRead || it.id in desk.settled }
        if (offerable.isEmpty() || known.isEmpty()) return offerable
        val matcher = StoryMatcher(offerable + known)
        return offerable.filter { story -> known.none { matcher.isSameEvent(story, it) } }
    }

    private fun candidateFor(
        article: RssArticle,
        desk: Desk,
        reader: Reader,
        daySeed: Long,
        offered: Map<String, Int>,
    ): Candidate {
        val words = desk.wordsOf(article)
        val isLongForm = desk.profileOf(article).isLongForm
        val depth = DigestDepthScoring.depth(DigestDepthScoring.lengthScore(words, isLongForm), desk.discussionOf(article))
        val plain =
            DigestDepthScoring.storyScore(desk.typeOf(article), depth, desk.rhythmOf(article), desk.ageDays(article)) -
                LOST_PER_SHOWING * (offered[article.id] ?: 0)
        // Seeded per story, so that one more story in the list does not shuffle all the others.
        val jitter = (Random(daySeed xor article.id.hashCode().toLong()).nextDouble() - 0.5) * JITTER_RANGE
        val own =
            TASTE_SHARE * reader.taste.confidence * (reader.placeOf(article) - MIDDLE_PLACE) +
                FEED_TASTE_SHARE * (desk.feedTastes[article.feedId]?.lean ?: 0.0)
        val minutes =
            words?.let { ArticleTextMetrics.readingMinutes(it) }
                ?: if (isLongForm) UNKNOWN_LONG_FORM_MINUTES else UNKNOWN_MINUTES
        return Candidate(article, score = plain + own + jitter, plainScore = plain, minutes = minutes)
    }

    /** Keeps the best copy of each event and of each series; the best copy names the other feeds. */
    private fun mergeSameStories(ranked: List<Candidate>): List<Candidate> {
        val matcher = StoryMatcher(ranked.map { it.article })
        return ranked.fold(emptyList()) { kept, next ->
            val leader =
                kept.indexOfFirst { matcher.isSameEvent(it.article, next.article) || matcher.isSameSeries(it.article, next.article) }
            when {
                leader < 0 -> kept + next
                kept[leader].article.feedId == next.article.feedId -> kept
                else -> kept.mapIndexed { index, it -> if (index == leader) it.alsoSeenIn(next.article.feedTitle) else it }
            }
        }
    }

    private fun Candidate.alsoSeenIn(feedTitle: String): Candidate =
        if (feedTitle == article.feedTitle || feedTitle in alsoIn) this else copy(alsoIn = alsoIn + feedTitle)

    /** The best of every feed first; second ones only fill places that stay free. Never a story below the floor. */
    private fun choose(
        stories: List<Candidate>,
        maxItems: Int,
        maxPerFeed: Int,
    ): List<Candidate> {
        val byFeed = stories.filter { it.score >= SCORE_FLOOR }.groupBy { it.article.feedId }.values
        val inOrder = (0 until maxPerFeed).flatMap { round -> byFeed.mapNotNull { it.getOrNull(round) }.sortedByDescending { it.score } }
        val minutesBefore = inOrder.runningFold(0) { sum, story -> sum + story.minutes }
        return inOrder
            .filterIndexed { index, _ -> index < MIN_STORIES_BEFORE_TIME_COUNTS || minutesBefore[index] < MINUTES_PER_DAY }
            .take(maxItems)
    }

    /**
     * Once taste counts, the last place of a full Digest goes to a feed the reader has not touched, unless
     * one is there already. Otherwise what is liked today would decide everything read from now on.
     */
    private fun withOneUnreadFeed(
        chosen: List<Candidate>,
        stories: List<Candidate>,
        desk: Desk,
        taste: Taste,
        maxItems: Int,
    ): List<Pair<Candidate, Boolean>> {
        val asChosen = chosen.map { it to false }
        fun isUntouched(candidate: Candidate) = candidate.article.feedId !in desk.feedTastes
        if (taste.weights.isEmpty() || chosen.size < maxItems || chosen.size < 2 || chosen.any(::isUntouched)) return asChosen
        val other = stories.filter { isUntouched(it) && it.plainScore >= SCORE_FLOOR }.maxByOrNull { it.plainScore } ?: return asChosen
        return asChosen.dropLast(1) + (other to true)
    }

    private fun reasonOf(
        candidate: Candidate,
        desk: Desk,
        reader: Reader,
    ): DigestReason {
        val article = candidate.article
        return reasonFor(
            PickFacts(
                alsoIn = candidate.alsoIn,
                topics = reader.interestsMetBy(article),
                feedTaste = desk.feedTastes[article.feedId],
                site = discussionSiteOf(article.commentsUrl),
                hasCounts = article.commentCount != null || article.score != null,
                discussion = desk.discussionOf(article),
                profile = desk.profileOf(article),
                words = desk.wordsOf(article),
                gapDays = desk.rhythmOf(article).gapDays,
                isNewestOfFeed = desk.isNewestOfFeed(article),
            ),
        )
    }

    fun currentDaySeed(nowMs: Long = System.currentTimeMillis()): Long {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
        return cal.get(Calendar.YEAR) * 10000L + (cal.get(Calendar.MONTH) + 1) * 100L + cal.get(Calendar.DAY_OF_MONTH)
    }
}
