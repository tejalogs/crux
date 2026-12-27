package org.crux.rss

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.crux.R
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/** Outcome of [RssRepository.updateFeed]. */
internal enum class UpdateFeedResult {
    Updated,
    AlreadySubscribed,
}

/**
 * Pure-Android reactive RSS repository with bounded parallel ETag/304 syncing, offline full-text
 * caching, unread state, OPML 2.0 import/export, and automatic legacy feed migration.
 */
internal class RssRepository internal constructor(
    private val appContext: Context,
    private val db: RssDatabase = RssDatabase(appContext),
    private val network: RssNetworkClient = RssNetworkClient(),
    private val preferences: RssPreferences = RssPreferences.get(appContext),
    private val fetchFeed: suspend (url: String, etag: String?, lastModified: String?) -> FeedFetchResult = network::fetchFeed,
    private val digestDesk: DigestDesk = DigestDesk(db, OfferedStories(appContext)),
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val syncMutex = Mutex()

    /** True while a full fetch waits for the running one to end, so that switching to and fro asks for one only. */
    private val fetchAgainWaits = AtomicBoolean(false)

    private val _feeds = MutableStateFlow<List<RssFeed>>(emptyList())
    val feeds: StateFlow<List<RssFeed>> = _feeds.asStateFlow()

    private val _articles = MutableStateFlow<List<RssArticle>>(emptyList())
    val articles: StateFlow<List<RssArticle>> = _articles.asStateFlow()

    private val _signals = MutableStateFlow<List<RssArticleSignal>>(emptyList())
    val signals: StateFlow<List<RssArticleSignal>> = _signals.asStateFlow()

    private val _dailyDigest = MutableStateFlow<List<RssDigestEntry>>(emptyList())
    val dailyDigest: StateFlow<List<RssDigestEntry>> = _dailyDigest.asStateFlow()

    private val _digestArticles = MutableStateFlow<List<RssArticle>>(emptyList())

    /** The Digest's stories, today's earlier ones too. [articles] holds only the newest and may lack some. */
    val digestArticles: StateFlow<List<RssArticle>> = _digestArticles.asStateFlow()

    private val _revision = MutableStateFlow(0L)

    /** Goes up whenever anything stored changed, also a story that none of the lists here holds. */
    val revision: StateFlow<Long> = _revision.asStateFlow()

    private val _syncStatus = MutableStateFlow(RssSyncStatus())
    val syncStatus: StateFlow<RssSyncStatus> = _syncStatus.asStateFlow()

    @Volatile
    private var initialized = false

    init {
        scope.launch {
            ensureLoaded()
            // Kick off a gentle initial refresh when articles are empty or stale (> 15 min).
            val newestSync = _feeds.value.maxOfOrNull { it.lastSyncedAt } ?: 0L
            if (_articles.value.isEmpty() || System.currentTimeMillis() - newestSync > STALE_SYNC_MS) {
                syncAll(force = false)
            }
        }
    }

    suspend fun ensureLoaded() {
        if (initialized) return
        withContext(Dispatchers.IO) {
            if (!initialized) {
                LegacyRssMigrator.ensureInitialized(appContext, db)
                reloadStateFromDb()
                initialized = true
            }
        }
    }

    val hideSponsored: StateFlow<Boolean> get() = preferences.hideSponsored

    /**
     * Posts marked as sponsored are stored like all others and only left out when shown, so nothing is
     * lost either way. Turning it off also fetches every feed again, for posts an earlier version left out.
     */
    fun setHideSponsored(hide: Boolean) {
        preferences.setHideSponsored(hide)
        scope.launch {
            ensureLoaded()
            withContext(Dispatchers.IO) { reloadStateFromDb() }
            if (!hide) fetchAgainWhenIdle()
        }
    }

    /** Unlike [syncAll], which leaves the work to a sync that is already running, this waits for it to end. */
    private suspend fun fetchAgainWhenIdle() {
        if (!fetchAgainWaits.compareAndSet(false, true)) return
        try {
            syncMutex.lock()
        } finally {
            fetchAgainWaits.set(false)
        }
        // Turned on again in the meantime: there is nothing left to fetch for.
        if (hideSponsored.value) syncMutex.unlock() else syncHoldingLock(force = true)
    }

    /**
     * One at a time, so that a slower earlier reload never overwrites a newer one. What the person just did
     * shows at once; choosing the Digest anew takes longer and follows.
     */
    @Synchronized
    private fun reloadStateFromDb() {
        val hide = hideSponsored.value
        val loadedArticles = db.getRecentArticles(limit = MAX_LISTED, hideSponsored = hide)
        _feeds.value = db.getAllFeeds(hideSponsored = hide)
        val loadedSignals = db.getAllSignals()
        // Before the stories: whoever sees them has to know already which ones the person dealt with.
        _signals.value = loadedSignals
        _digestArticles.value = digestDesk.rowsFor(_dailyDigest.value)
        _articles.value = loadedArticles
        _revision.update { it + 1 }
        val picks = digestDesk.pick(_feeds.value, loadedSignals, hideSponsored = hide)
        _digestArticles.value = digestDesk.rowsFor(picks)
        _dailyDigest.value = picks
    }

    suspend fun syncAll(force: Boolean = true) {
        ensureLoaded()
        if (syncMutex.tryLock()) syncHoldingLock(force)
    }

    /** Fetches the feeds and gives [syncMutex], which the caller has locked, back at the end. */
    private suspend fun syncHoldingLock(force: Boolean) {
        var started = false
        var completedNormally = false
        try {
            val allFeeds = withContext(Dispatchers.IO) { db.getAllFeeds() }
            if (allFeeds.isEmpty()) return
            val now = System.currentTimeMillis()
            val toSync =
                if (force) {
                    allFeeds
                } else {
                    allFeeds.filter { now - it.lastSyncedAt >= MIN_AUTO_SYNC_GAP_MS }
                }
            if (toSync.isEmpty()) return

            val completed = AtomicInteger(0)
            val errors = AtomicInteger(0)
            started = true
            _syncStatus.value = RssSyncStatus(syncing = true, syncedFeeds = 0, totalFeeds = toSync.size)
            val semaphore = Semaphore(MAX_CONCURRENT_SYNCS)

            coroutineScope {
                toSync
                    .map { feed ->
                        async(Dispatchers.IO) {
                            semaphore.withPermit {
                                val ok = syncOneInternal(feed, force = force)
                                if (!ok) errors.incrementAndGet()
                                val done = completed.incrementAndGet()
                                _syncStatus.value =
                                    _syncStatus.value.copy(
                                        syncedFeeds = done,
                                        errorCount = errors.get(),
                                    )
                            }
                        }
                    }.awaitAll()
            }

            withContext(Dispatchers.IO) { reloadStateFromDb() }
            _syncStatus.value =
                RssSyncStatus(
                    syncing = false,
                    syncedFeeds = toSync.size,
                    totalFeeds = toSync.size,
                    lastSyncedAt = System.currentTimeMillis(),
                    errorCount = errors.get(),
                )
            completedNormally = true
        } finally {
            // A cancelled sync (its screen was left) must not leave the shared flag stuck on.
            if (started && !completedNormally) finishInterruptedSync()
            syncMutex.unlock()
        }
    }

    /** Starts a user-requested sync in the repository's scope so leaving a screen cannot cancel it. */
    fun requestSyncAll(force: Boolean = true) {
        scope.launch { syncAll(force) }
    }

    /** Starts a user-requested single-feed sync in the repository's scope. */
    fun requestSyncFeed(feedId: Long) {
        scope.launch { syncFeed(feedId) }
    }

    private suspend fun finishInterruptedSync() {
        withContext(NonCancellable) {
            runCatching { withContext(Dispatchers.IO) { reloadStateFromDb() } }
            _syncStatus.value = _syncStatus.value.copy(syncing = false)
        }
    }

    suspend fun syncFeed(feedId: Long) {
        ensureLoaded()
        val feed = withContext(Dispatchers.IO) { db.getFeedById(feedId) } ?: return
        // While a full sync runs it owns the shared status: this feed just syncs quietly beside it, so
        // it neither resets syncAll's progress nor clears its 'syncing' flag early.
        val ownsStatus = !syncMutex.isLocked
        if (ownsStatus) _syncStatus.value = RssSyncStatus(syncing = true, syncedFeeds = 0, totalFeeds = 1)
        var completedNormally = false
        try {
            val ok = withContext(Dispatchers.IO) { syncOneInternal(feed, force = true) }
            withContext(Dispatchers.IO) { reloadStateFromDb() }
            if (ownsStatus && !syncMutex.isLocked) {
                _syncStatus.value =
                    RssSyncStatus(
                        syncing = false,
                        syncedFeeds = 1,
                        totalFeeds = 1,
                        lastSyncedAt = System.currentTimeMillis(),
                        errorCount = if (ok) 0 else 1,
                    )
            }
            completedNormally = true
        } finally {
            if (ownsStatus && !completedNormally && !syncMutex.isLocked) finishInterruptedSync()
        }
    }

    private suspend fun syncOneInternal(
        feed: RssFeed,
        force: Boolean,
    ): Boolean =
        try {
            if (ReaderPolicy.shouldSkipSync(
                    profile = BestReadsDirectory.profileFor(feed.url),
                    lastSyncedAt = feed.lastSyncedAt,
                    lastError = feed.lastError,
                    nowMs = System.currentTimeMillis(),
                )
            ) {
                return true
            }
            val result =
                fetchFeed(
                    feed.url,
                    if (force) null else feed.etag,
                    if (force) null else feed.lastModified,
                )
            val now = System.currentTimeMillis()
            when (result) {
                FeedFetchResult.NotModified -> {
                    db.updateFeedSyncMeta(id = feed.id, syncedAt = now, error = null)
                    db.renewLastAnswer(feed.id, fetchedAt = now)
                }

                is FeedFetchResult.Updated -> {
                    val resolvedIcon =
                        result.feed.iconUrl
                            ?: feed.iconUrl
                            ?: RssNetworkClient.defaultFaviconFor(result.feed.siteUrl ?: feed.url)
                    db.updateFeedSyncMeta(
                        id = feed.id,
                        title = feed.title.takeIf { it.isNotBlank() && it != feed.url } ?: result.feed.title,
                        siteUrl = result.feed.siteUrl ?: feed.siteUrl,
                        iconUrl = resolvedIcon,
                        etag = result.etag,
                        lastModified = result.lastModified,
                        syncedAt = now,
                        error = null,
                    )
                    db.upsertArticles(feed.id, result.feed.articles, fetchedAt = now)
                }
            }
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            db.updateFeedSyncMeta(
                id = feed.id,
                syncedAt = System.currentTimeMillis(),
                error = e.toRssSyncError().toStoredCode(),
            )
            false
        }

    suspend fun discoverFeeds(rawInput: String): List<DiscoveredFeed> = network.discoverFeeds(rawInput)

    suspend fun addFeed(
        url: String,
        title: String,
        siteUrl: String? = null,
        iconUrl: String? = null,
        category: String? = null,
        displayMode: RssFeedDisplayMode = RssFeedDisplayMode.FULL_CONTENT,
    ): Long {
        ensureLoaded()
        val id =
            withContext(Dispatchers.IO) {
                val createdId =
                    db.upsertFeed(
                        url = url,
                        title = title,
                        siteUrl = siteUrl,
                        iconUrl = iconUrl ?: RssNetworkClient.defaultFaviconFor(siteUrl ?: url),
                        category = category,
                        displayMode = displayMode,
                    )
                reloadStateFromDb()
                createdId
            }
        if (id > 0L) {
            scope.launch { syncFeed(id) }
        }
        return id
    }

    suspend fun updateFeed(
        id: Long,
        url: String,
        title: String,
        category: String?,
        displayMode: RssFeedDisplayMode,
    ): UpdateFeedResult {
        ensureLoaded()
        return withContext(Dispatchers.IO) {
            val duplicate = db.getFeedByUrl(url)
            if (duplicate != null && duplicate.id != id) return@withContext UpdateFeedResult.AlreadySubscribed
            try {
                db.updateFeedDetails(id = id, url = url, title = title, category = category, displayMode = displayMode)
            } catch (_: SQLiteConstraintException) {
                return@withContext UpdateFeedResult.AlreadySubscribed
            }
            reloadStateFromDb()
            UpdateFeedResult.Updated
        }
    }

    suspend fun deleteFeed(id: Long) {
        ensureLoaded()
        withContext(Dispatchers.IO) {
            db.deleteFeed(id)
            reloadStateFromDb()
        }
    }

    suspend fun markRead(
        articleId: String,
        isRead: Boolean = true,
    ) {
        withContext(Dispatchers.IO) {
            db.markArticleRead(articleId, isRead)
            reloadStateFromDb()
        }
    }

    /** Marks [ids] read/unread in one transaction and one reload; returns the ids that actually changed. */
    suspend fun markArticlesRead(
        ids: Collection<String>,
        isRead: Boolean = true,
    ): List<String> {
        if (ids.isEmpty()) return emptyList()
        return withContext(Dispatchers.IO) {
            val changed = db.markArticlesRead(ids, isRead)
            if (changed.isNotEmpty()) reloadStateFromDb()
            changed
        }
    }

    suspend fun markLinkRead(link: String) {
        withContext(Dispatchers.IO) {
            db.markLinkRead(link)
            reloadStateFromDb()
        }
    }

    suspend fun markAllRead(feedId: Long? = null) {
        withContext(Dispatchers.IO) {
            db.markAllRead(feedId, hideSponsored = hideSponsored.value)
            reloadStateFromDb()
        }
    }

    suspend fun recordSignal(
        articleId: String,
        signal: RssSignalType,
    ) {
        ensureLoaded()
        withContext(Dispatchers.IO) {
            db.recordSignal(articleId, signal)
            reloadStateFromDb()
        }
    }

    suspend fun toggleReaction(
        articleId: String,
        reaction: RssSignalType,
    ) {
        ensureLoaded()
        withContext(Dispatchers.IO) {
            val active = _signals.value.any { it.articleId == articleId && it.type == reaction }
            if (active) {
                db.removeSignal(articleId, reaction)
            } else {
                db.recordSignal(articleId, reaction)
            }
            reloadStateFromDb()
        }
    }

    suspend fun recordSignalByLink(
        link: String,
        signal: RssSignalType,
    ) {
        ensureLoaded()
        withContext(Dispatchers.IO) {
            val article = db.getCachedArticleByLink(link) ?: return@withContext
            db.recordSignal(article.id, signal)
            reloadStateFromDb()
        }
    }

    /** Call when the reader made a post or slides from the story at [link]. */
    suspend fun recordPosted(link: String) = recordSignalByLink(link, RssSignalType.POSTED)

    /** Stories in place of [onScreen] and of everything else shown today; empty when there are no others. */
    suspend fun pickOtherStories(onScreen: Set<String>): List<RssDigestEntry> {
        ensureLoaded()
        return withContext(Dispatchers.IO) { pickOthersFromDb(onScreen) }
    }

    /** Never beside [reloadStateFromDb], which would take the rows of the new picks out again. */
    @Synchronized
    private fun pickOthersFromDb(onScreen: Set<String>): List<RssDigestEntry> {
        val picks = digestDesk.pickOthers(_feeds.value, _signals.value, hideSponsored.value, onScreen)
        _digestArticles.value = (_digestArticles.value + digestDesk.rowsFor(picks)).distinctBy { it.id }
        return picks
    }

    /** The stories of one feed. [articles] holds the newest of all feeds, which may be none of a rare one. */
    suspend fun articlesOf(feedId: Long): List<RssArticle> {
        ensureLoaded()
        return withContext(Dispatchers.IO) { db.getRecentArticles(feedId, limit = MAX_LISTED, hideSponsored = hideSponsored.value) }
    }

    /** Looks through every stored story, of [feedId] or of all feeds, and not only through [articles]. */
    suspend fun search(
        query: String,
        feedId: Long?,
    ): List<RssArticle> {
        ensureLoaded()
        return withContext(Dispatchers.IO) { db.searchArticles(query, feedId, hideSponsored.value) }
    }

    suspend fun importOpml(
        opmlXml: String,
        onProgress: ((imported: Int, total: Int, currentTitle: String) -> Unit)? = null,
    ): Int {
        ensureLoaded()
        val entries = withContext(Dispatchers.Default) { OpmlCodec.parse(opmlXml) }
        if (entries.isEmpty()) return 0
        var imported = 0
        withContext(Dispatchers.IO) {
            entries.forEach { entry ->
                db.upsertFeed(
                    url = entry.url,
                    title = entry.title,
                    siteUrl = entry.siteUrl,
                    iconUrl = RssNetworkClient.defaultFaviconFor(entry.siteUrl ?: entry.url),
                    category = entry.category,
                )
                imported++
                onProgress?.invoke(imported, entries.size, entry.title)
            }
            reloadStateFromDb()
        }
        scope.launch { syncAll(force = false) }
        return imported
    }

    suspend fun exportOpml(): String {
        ensureLoaded()
        val currentFeeds = withContext(Dispatchers.IO) { db.getAllFeeds() }
        return OpmlCodec.export(currentFeeds)
    }

    /**
     * Loads an article for the Paged Reader. In order: a Hacker News or Lobsters thread is fetched as
     * a Discussion page; then cached offline full-article HTML (unless [forceRefresh]); then a feed
     * body that is already the whole article (no page request); then a Readability extraction,
     * cached with its word count for offline re-reading.
     */
    suspend fun loadArticleDocument(
        url: String,
        descriptionHtml: String? = null,
        title: String? = null,
        fallbackHtml: String? = null,
        forceRefresh: Boolean = false,
    ): RssDocument {
        ensureLoaded()
        val cached = withContext(Dispatchers.IO) { db.getCachedArticleByLink(url) }
        if (cached != null && !cached.isRead) {
            scope.launch { markRead(cached.id, true) }
        }
        if (descriptionHtml != null) {
            return network.extractArticle(url = url, descriptionHtml = descriptionHtml, title = title)
        }
        if (discussionSiteOf(url) != null) return loadDiscussion(url)
        val cachedHtml = cached?.cachedFullHtml
        if (!forceRefresh && !cachedHtml.isNullOrBlank()) {
            return RssDocument(
                title = title?.takeIf { it.isNotBlank() } ?: cached.title,
                contentHtml = cachedHtml,
                textContent = htmlToText(cachedHtml),
                byline = cached.cachedByline ?: cached.author,
                siteName = cached.cachedSiteName ?: cached.feedTitle,
                publishedAt = cached.publishedAt.takeIf { it > 0L },
                source = RssDocumentSource.OfflineCache,
            )
        }
        val fullBody = ReaderPolicy.fullFeedBody(fallbackHtml, cached?.summaryHtml)
        if (fullBody != null) {
            return RssDocument(
                title = title?.takeIf { it.isNotBlank() } ?: cached?.title.orEmpty(),
                contentHtml = fullBody,
                textContent = htmlToText(fullBody),
                byline = cached?.author,
                siteName = cached?.cachedSiteName ?: cached?.feedTitle,
                publishedAt = cached?.publishedAt?.takeIf { it > 0L },
                source = RssDocumentSource.FeedFull,
            )
        }
        val effectiveFallback = fallbackHtml?.takeIf { it.isNotBlank() } ?: cached?.summaryHtml
        val doc =
            network.extractArticle(
                url = url,
                descriptionHtml = null,
                title = title?.takeIf { it.isNotBlank() } ?: cached?.title,
                fallbackHtml = effectiveFallback,
            )
        if (doc.source == RssDocumentSource.Full && doc.contentHtml.isNotBlank()) {
            cacheExtractedArticle(url, cached?.id, doc)
        }
        return doc
    }

    private suspend fun htmlToText(html: String): String =
        withContext(Dispatchers.Default) {
            com.fleeksoft.ksoup.Ksoup
                .parse(html)
                .apply { select("script,style,template").remove() }
                .text()
        }

    private suspend fun cacheExtractedArticle(
        url: String,
        articleId: String?,
        doc: RssDocument,
    ) {
        val words = withContext(Dispatchers.Default) { countWordsInHtml(doc.contentHtml) }
        withContext(Dispatchers.IO) {
            db.cacheFullArticle(
                link = url,
                fullHtml = doc.contentHtml,
                byline = doc.byline,
                siteName = doc.siteName,
                wordCount = words,
            )
        }
        if (articleId != null && words != null) {
            updateShownArticles { if (it.id == articleId) it.copy(wordCount = words) else it }
        }
    }

    /** Fetches a Hacker News or Lobsters thread and records its comment count and score on the card. */
    private suspend fun loadDiscussion(url: String): RssDocument {
        val result = network.fetchDiscussion(url, discussionLabels(), System.currentTimeMillis())
        withContext(Dispatchers.IO) { db.updateDiscussionMeta(url, result.commentCount, result.score) }
        applyDiscussionMeta(url, result.commentCount, result.score)
        return result.document
    }

    private fun applyDiscussionMeta(
        commentsUrl: String,
        commentCount: Int?,
        score: Int?,
    ) {
        updateShownArticles { article ->
            if (article.commentsUrl != commentsUrl) {
                article
            } else {
                article.copy(
                    commentCount = commentCount ?: article.commentCount,
                    score = score ?: article.score,
                )
            }
        }
    }

    /** A story can stand in both lists, and both have to say the same about it. */
    private fun updateShownArticles(change: (RssArticle) -> RssArticle) {
        _articles.value = _articles.value.map(change)
        _digestArticles.value = _digestArticles.value.map(change)
        _revision.update { it + 1 }
    }

    private fun discussionLabels(): DiscussionLabels {
        val resources = appContext.resources
        return DiscussionLabels(
            siteLine = { site -> appContext.getString(R.string.rss_discussion_site_line, site) },
            points = { n -> resources.getQuantityString(R.plurals.rss_points_count, n, n) },
            empty = appContext.getString(R.string.rss_discussion_empty),
            truncated = { n -> appContext.getString(R.string.rss_discussion_truncated, n) },
            continueOn = { site -> appContext.getString(R.string.rss_discussion_continue, site) },
            readArticle = appContext.getString(R.string.rss_discussion_read_article),
        )
    }

    suspend fun clearArticleCache() {
        ensureLoaded()
        withContext(Dispatchers.IO) {
            db.clearArticleCache()
            reloadStateFromDb()
        }
    }

    suspend fun countUnread(feedId: Long? = null): Long {
        ensureLoaded()
        return withContext(Dispatchers.IO) { db.countUnread(feedId, hideSponsored = hideSponsored.value) }
    }

    suspend fun countCachedArticles(): Long {
        ensureLoaded()
        return withContext(Dispatchers.IO) { db.countCachedArticles() }
    }

    suspend fun pruneArticlesOlderThan(cutoffEpochMs: Long): Int {
        ensureLoaded()
        return withContext(Dispatchers.IO) {
            val deleted = db.pruneArticlesOlderThan(cutoffEpochMs, hideSponsored = hideSponsored.value)
            if (deleted > 0) reloadStateFromDb()
            deleted
        }
    }

    companion object {
        private const val MAX_CONCURRENT_SYNCS = 6
        private const val MAX_LISTED = 500
        private const val STALE_SYNC_MS = 15 * 60 * 1000L
        private const val MIN_AUTO_SYNC_GAP_MS = 5 * 60 * 1000L

        @Volatile
        private var instance: RssRepository? = null

        fun get(context: Context): RssRepository =
            instance ?: synchronized(this) {
                instance ?: RssRepository(context.applicationContext).also { instance = it }
            }
    }
}

/** Why a feed failed to sync, stored as a stable code so the UI can show localized text. */
internal sealed interface RssSyncError {
    data object Timeout : RssSyncError

    data object Unreachable : RssSyncError

    data object NotAFeed : RssSyncError

    data object CleartextBlocked : RssSyncError

    data class Http(
        val status: Int,
    ) : RssSyncError

    data object Other : RssSyncError
}

internal fun Throwable.toRssSyncError(): RssSyncError {
    val chain = generateSequence(this) { it.cause?.takeIf { c -> c !== it } }.toList()
    return when {
        chain.any { it is java.net.UnknownServiceException } -> RssSyncError.CleartextBlocked

        // The SSRF guard's refusal is not a feed problem; check it before the generic IAE branch.
        chain.any { it is org.crux.data.network.NonPublicUrlException } -> RssSyncError.Unreachable

        chain.any { it is org.xmlpull.v1.XmlPullParserException || it is RssFeedParseException } -> RssSyncError.NotAFeed

        else ->
            when (rssArticleFailureReason()) {
                RssArticleFailureReason.TimedOut -> RssSyncError.Timeout
                RssArticleFailureReason.Unreachable -> RssSyncError.Unreachable
                RssArticleFailureReason.HttpError -> rssArticleHttpStatus()?.let { RssSyncError.Http(it) } ?: RssSyncError.Other
                else -> RssSyncError.Other
            }
    }
}

internal fun RssSyncError.toStoredCode(): String =
    when (this) {
        RssSyncError.Timeout -> "timeout"
        RssSyncError.Unreachable -> "unreachable"
        RssSyncError.NotAFeed -> "not_feed"
        RssSyncError.CleartextBlocked -> "cleartext"
        is RssSyncError.Http -> "http:$status"
        RssSyncError.Other -> "other"
    }

/** Null when there is no error; text stored by older builds (raw messages) maps to Other. */
internal fun parseStoredRssSyncError(code: String?): RssSyncError? =
    when {
        code.isNullOrBlank() -> null
        code == "timeout" -> RssSyncError.Timeout
        code == "unreachable" -> RssSyncError.Unreachable
        code == "not_feed" -> RssSyncError.NotAFeed
        code == "cleartext" -> RssSyncError.CleartextBlocked
        code.startsWith("http:") -> code.removePrefix("http:").toIntOrNull()?.let { RssSyncError.Http(it) } ?: RssSyncError.Other
        else -> RssSyncError.Other
    }
