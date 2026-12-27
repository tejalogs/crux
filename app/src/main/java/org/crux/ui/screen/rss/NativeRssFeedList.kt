package org.crux.ui.screen.rss

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.CircleCheck
import compose.icons.fontawesomeicons.solid.MagnifyingGlass
import compose.icons.fontawesomeicons.solid.SquareRss
import compose.icons.fontawesomeicons.solid.TriangleExclamation
import kotlinx.coroutines.launch
import org.crux.R
import org.crux.data.model.tab.TimelineSpecIds
import org.crux.data.readinglist.ReadingListRepository
import org.crux.rss.RssArticle
import org.crux.rss.RssFeed
import org.crux.rss.RssRepository
import org.crux.rss.RssSignalType
import org.crux.rss.RssSyncError
import org.crux.rss.RssSyncStatus
import org.crux.rss.parseStoredRssSyncError
import org.crux.ui.route.Route
import org.crux.ui.screen.home.LocalHomeTabRequests
import org.crux.ui.screen.home.LocalScrollToTopRegistry
import org.crux.ui.screen.home.SaveToBookmarkFolderSheet
import org.crux.ui.screen.home.openInSystemBrowser
import org.crux.ui.theme.screenHorizontalPadding
import org.crux.widget.DigestWidgetProvider
import org.crux.widget.rememberAddWidget
import org.koin.compose.koinInject

internal sealed interface NativeRssTabTarget {
    data object AllFeeds : NativeRssTabTarget

    data class SingleFeed(
        val feedUrl: String,
    ) : NativeRssTabTarget
}

/**
 * Matches a home timeline tab ID to our native RSS reader (either All Feeds or a pinned single feed).
 * Returns null for non-RSS tabs (e.g. live web tabs).
 */
internal fun nativeRssTabTargetForId(id: String): NativeRssTabTarget? =
    when {
        id == TimelineSpecIds.RSS_ALL || id.startsWith("${TimelineSpecIds.RSS_ALL}:") -> {
            NativeRssTabTarget.AllFeeds
        }

        id.startsWith("${TimelineSpecIds.RSS_FEED}:") -> {
            val url = id.removePrefix("${TimelineSpecIds.RSS_FEED}:").trim()
            if (url.isNotEmpty()) NativeRssTabTarget.SingleFeed(url) else NativeRssTabTarget.AllFeeds
        }

        id.startsWith("${TimelineSpecIds.RSS_SUBSCRIPTION}:") -> {
            val rest = id.removePrefix("${TimelineSpecIds.RSS_SUBSCRIPTION}:")
            val url = rest.substringAfter(":", rest).trim()
            if (url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true)) {
                NativeRssTabTarget.SingleFeed(url)
            } else {
                NativeRssTabTarget.AllFeeds
            }
        }

        else -> {
            null
        }
    }

/** A list this far down is jumped to the top; a nearer one slides. */
private const val SLIDES_TO_TOP_FROM = 20

/** How much of the screen an empty list's words are centred in, below the search field. */
private const val EMPTY_NOTE_HEIGHT = 0.72f

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NativeRssFeedList(
    onOpenArticle: (Route.Rss.Detail) -> Unit,
    onManageFeeds: () -> Unit,
    modifier: Modifier = Modifier,
    feedId: Long? = null,
    feedUrl: String? = null,
    contentPadding: PaddingValues = PaddingValues(),
    isCurrentlyVisible: Boolean = true,
    showHeaderControls: Boolean = true,
    onAddFeed: () -> Unit,
) {
    val context = LocalContext.current
    val repo = remember(context) { RssRepository.get(context) }
    val readingListRepo = koinInject<ReadingListRepository>()
    val scope = rememberCoroutineScope()
    val feeds by repo.feeds.collectAsState()
    val allArticles by repo.articles.collectAsState()
    val signals by repo.signals.collectAsState()
    val dailyDigest by repo.dailyDigest.collectAsState()
    val digestArticles by repo.digestArticles.collectAsState()
    val syncStatus by repo.syncStatus.collectAsState()
    val savedItems by readingListRepo.items.collectAsState()
    val savedLinks = remember(savedItems) { savedItems.mapTo(HashSet()) { it.id } }

    val singleFeedMode = feedId != null || !feedUrl.isNullOrBlank()
    val resolvedFeed = remember(feeds, feedId, feedUrl) { feeds.find(feedId, feedUrl) }

    var chosenFeedId by rememberSaveable(feedId, feedUrl) { mutableStateOf<Long?>(null) }
    var view by rememberSaveable(feedId, feedUrl) { mutableStateOf(if (singleFeedMode) RssFeedView.All else RssFeedView.Digest) }
    var searchQuery by rememberSaveable(feedId, feedUrl) { mutableStateOf("") }
    var toBookmark by remember { mutableStateOf<RssArticle?>(null) }
    var confirmMarkRead by remember { mutableStateOf(false) }
    var choosesFeed by remember { mutableStateOf(false) }
    // Until the feeds are read from the phone's storage, "No feeds yet" would be a guess.
    var isLoaded by remember(repo) { mutableStateOf(feeds.isNotEmpty()) }
    LaunchedEffect(repo) {
        repo.ensureLoaded()
        isLoaded = true
    }

    val reactions =
        remember(signals) {
            signals
                .filter { it.type == RssSignalType.MORE_LIKE_THIS || it.type == RssSignalType.LESS_LIKE_THIS }
                .associate { it.articleId to it.type }
        }
    val dealtWith = remember(signals) { signals.dealtWith() }
    val today = rememberToday()
    LaunchedEffect(repo, today) { repo.ensureToday() }
    val digest = rememberDigestKeeper(fresh = dailyDigest, articles = digestArticles, judged = dealtWith, today = today)
    val digestStories = remember(digest, digestArticles, digest.day) { digest.stories(digestArticles) }
    val isSearching = searchQuery.isNotBlank()
    val effectiveFeedId = if (singleFeedMode) resolvedFeed?.id ?: feedId else chosenFeedId
    // A search looks through every story, also while the digest is chosen.
    val showDigest = view == RssFeedView.Digest && !isSearching && digestStories.isNotEmpty()
    CountAsShown(digest, isOnScreen = showDigest && isCurrentlyVisible, isSyncing = syncStatus.syncing)
    NoteNothingPicked(digest, isLoaded && !singleFeedMode && feeds.isNotEmpty() && !syncStatus.syncing && dailyDigest.isEmpty() && digestStories.isEmpty())
    val revision by repo.revision.collectAsState()
    val feedRows = rememberFeedRows(repo, allArticles, effectiveFeedId, revision)
    // The page of one feed never shows those of others, also while that feed is not known yet.
    val isFeedUnknown = singleFeedMode && effectiveFeedId == null
    val baseArticles = if (isFeedUnknown) emptyList() else feedRows
    val found = rememberFoundRows(repo, baseArticles, if (isFeedUnknown) "" else searchQuery, effectiveFeedId, revision)
    val unreadCount = remember(baseArticles) { baseArticles.count { !it.isRead } }
    val listedArticles =
        remember(found.articles, view) { found.articles.filter { view != RssFeedView.Unread || !it.isRead } }
    val shownArticles =
        remember(showDigest, digestStories, listedArticles) {
            articlesShownInView(showDigest, digestStories.map { it.article }, listedArticles)
        }

    // Mark-read acts on what the person is looking at: digest picks or search results are scoped to
    // their own ids; otherwise it covers the active feed filter (or every feed when none is set).
    val markScopedToView = showDigest || isSearching
    val viewUnreadIds = remember(shownArticles) { unreadIdsForMarkRead(shownArticles) }
    // The unscoped action marks every unread row in the database (or feed), not just the 500 loaded,
    // so its count comes from the database to keep the confirm dialog honest.
    val dbUnreadCount by produceState(initialValue = unreadCount.toLong(), revision, effectiveFeedId) {
        value = runCatching { repo.countUnread(effectiveFeedId) }.getOrDefault(unreadCount.toLong())
    }
    val markReadCount = if (markScopedToView) viewUnreadIds.size else dbUnreadCount.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()

    val listState = rememberLazyListState()
    val onRefresh: () -> Unit = {
        // Repository-scoped, so leaving this screen mid-sync does not cancel it.
        if (effectiveFeedId != null) repo.requestSyncFeed(effectiveFeedId) else repo.requestSyncAll(force = true)
    }
    if (isCurrentlyVisible) ScrollToTopOnReselect(listState, onRefresh)
    val tabRequests = LocalHomeTabRequests.current
    val isDigestAsked = tabRequests?.isDigestAsked == true && !singleFeedMode
    LaunchedEffect(isDigestAsked) {
        if (!isDigestAsked) return@LaunchedEffect
        view = RssFeedView.Digest
        chosenFeedId = null
        searchQuery = ""
        listState.requestScrollToItem(0)
        tabRequests.digestShown()
    }
    val addWidget = rememberAddWidget(DigestWidgetProvider::class.java)

    if (confirmMarkRead) {
        MarkReadDialog(
            count = markReadCount,
            onDismiss = { confirmMarkRead = false },
            onConfirm = {
                confirmMarkRead = false
                scope.launch {
                    if (markScopedToView) repo.markArticlesRead(viewUnreadIds) else repo.markAllRead(effectiveFeedId)
                }
            },
        )
    }
    if (choosesFeed) {
        FeedPickerSheet(
            feeds = feeds,
            chosenId = chosenFeedId,
            onChoose = { chosen ->
                choosesFeed = false
                chosenFeedId = chosen
                // The digest is about all feeds at once, so one feed shows as an ordinary list.
                if (chosen != null && view == RssFeedView.Digest) view = RssFeedView.All
            },
            onDismiss = { choosesFeed = false },
        )
    }
    toBookmark?.let { article ->
        SaveToBookmarkFolderSheet(
            post = remember(article) { bookmarkOf(article) },
            onDismiss = { toBookmark = null },
            onSaved = { scope.launch { repo.recordSignal(article.id, RssSignalType.SAVED) } },
        )
    }

    val openStory: (RssArticle) -> Unit = { article ->
        // Choosing one means the list was looked at.
        if (showDigest) digest.markShown()
        scope.launch { repo.noteOpened(article.id) }
        val route = readerRouteFor(article)
        if (route != null) onOpenArticle(route) else openInSystemBrowser(context, article.link)
    }
    val storyActions: (RssArticle) -> StoryCardActions = { article ->
        StoryCardActions(
            onToggleRead = { scope.launch { repo.markRead(article.id, !article.isRead) } },
            onMoreLikeThis = { scope.launch { repo.toggleReaction(article.id, RssSignalType.MORE_LIKE_THIS) } },
            onLessLikeThis = { scope.launch { repo.toggleReaction(article.id, RssSignalType.LESS_LIKE_THIS) } },
            onBookmark = { toBookmark = article },
            onOpenDiscussion = { discussionUrl ->
                onOpenArticle(Route.Rss.Detail(url = discussionUrl, title = article.title))
                scope.launch { repo.recordSignal(article.id, RssSignalType.OPENED) }
            },
        )
    }

    PullToRefreshBox(
        isRefreshing = syncStatus.syncing,
        onRefresh = onRefresh,
        modifier = modifier.fillMaxSize(),
    ) {
        LazyColumn(
            state = listState,
            contentPadding = contentPadding,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            if (showHeaderControls && feeds.isNotEmpty()) {
                item(key = "rss_search", contentType = "header") {
                    val markLabel = stringResource(if (markScopedToView) R.string.rss_mark_shown_read else R.string.rss_mark_all_read)
                    val manageLabel = stringResource(R.string.rss_sources_title)
                    val addWidgetLabel = stringResource(R.string.widget_add)
                    RssSearchRow(
                        query = searchQuery,
                        onQueryChange = { searchQuery = it },
                        menu =
                            listOfNotNull(
                                FeedMenuEntry(markLabel) { confirmMarkRead = true }.takeIf { markReadCount > 0 },
                                FeedMenuEntry(manageLabel, onManageFeeds).takeIf { !singleFeedMode },
                                addWidget?.takeIf { !singleFeedMode }?.let { FeedMenuEntry(addWidgetLabel, it) },
                            ),
                        onAddFeed = onAddFeed.takeIf { !singleFeedMode },
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                item(key = "rss_views", contentType = "header") {
                    RssViewChips(
                        view = view,
                        onView = { chosen ->
                            view = chosen
                            if (chosen == RssFeedView.Digest) chosenFeedId = null
                        },
                        unreadCount = unreadCount,
                        offersDigest = !singleFeedMode,
                        feedFilter =
                            if (singleFeedMode || feeds.size < 2) {
                                null
                            } else {
                                {
                                    FeedFilterChip(
                                        feedTitle = feeds.firstOrNull { it.id == chosenFeedId }?.title,
                                        onClick = { choosesFeed = true },
                                    )
                                }
                            },
                    )
                }
            }
            if (syncStatus.syncing) {
                item(key = "rss_sync_progress", contentType = "progress") { SyncProgress(syncStatus) }
            }
            if (shownArticles.isEmpty()) {
                // Nothing at all is said until the feeds have been read from storage and a search is through.
                if (isLoaded && !found.isSearching) {
                    item(key = "rss_empty", contentType = "empty") {
                        EmptyFeedNote(
                            why =
                                whyEmpty(
                                    hasFeeds = feeds.isNotEmpty(),
                                    isSearching = isSearching,
                                    unreadOnly = view == RssFeedView.Unread && baseArticles.isNotEmpty(),
                                    isSyncing = syncStatus.syncing,
                                    feedFailed = singleFeedMode && resolvedFeed?.lastError != null,
                                ),
                            query = searchQuery,
                            feed = resolvedFeed,
                            onAddFeed = onAddFeed,
                            onClearSearch = { searchQuery = "" },
                            onShowAll = { view = RssFeedView.All },
                            onRefresh = onRefresh,
                        )
                    }
                }
                return@LazyColumn
            }
            // All-feeds view only: a single feed shows its own stored error, and the status covers every feed.
            rssSyncStatusLine(syncStatus)?.takeIf { !singleFeedMode }?.let { line ->
                item(key = "rss_sync_status_line", contentType = "status") {
                    RssSyncStatusRow(
                        line = line,
                        onOpenSubscriptions = onManageFeeds,
                        modifier = Modifier.padding(horizontal = screenHorizontalPadding),
                    )
                }
            }
            if (showDigest) {
                item(key = "rss_digest_banner", contentType = "banner") {
                    RssDigestBanner(
                        storyCount = digestStories.size,
                        readCount = digestStories.count { it.article.isRead },
                        explainsThumbs = reactions.isEmpty(),
                        onPickOthers = {
                            val onScreen = digestStories.mapTo(HashSet()) { it.article.id }
                            scope.launch { digest.replaceWith(repo.pickOtherStories(onScreen)) }
                        },
                        modifier = Modifier.padding(horizontal = screenHorizontalPadding),
                        hasNoOthers = digest.hasNoOthers,
                    )
                }
                items(digestStories, key = { "digest_${it.article.id}" }, contentType = { "story" }) { pick ->
                    StoryItem(
                        story =
                            StoryCardState(
                                article = pick.article,
                                isSaved = pick.article.link in savedLinks,
                                reaction = reactions[pick.article.id],
                                isPick = true,
                                reason = pick.reasonText(),
                            ),
                        onOpen = openStory,
                        actionsFor = storyActions,
                    )
                }
            } else {
                if (view == RssFeedView.Digest && !isSearching && !singleFeedMode && !syncStatus.syncing) {
                    item(key = "rss_no_digest", contentType = "note") {
                        RssNoDigestNote(modifier = Modifier.padding(horizontal = screenHorizontalPadding))
                    }
                }
                items(listedArticles, key = { it.id }, contentType = { "story" }) { article ->
                    StoryItem(
                        story =
                            StoryCardState(
                                article = article,
                                isSaved = article.link in savedLinks,
                                reaction = reactions[article.id],
                            ),
                        onOpen = openStory,
                        actionsFor = storyActions,
                    )
                }
            }
            if (!isSearching) {
                feedEnd(shown = shownArticles.size, read = shownArticles.count { it.isRead })?.let { end ->
                    item(key = "rss_end", contentType = "end") {
                        RssFeedEndNote(
                            end = end,
                            isDigest = showDigest,
                            onShowAll = if (showDigest) ({ view = RssFeedView.All }) else null,
                        )
                    }
                }
            }
        }
    }
}

private fun List<RssFeed>.find(
    id: Long?,
    url: String?,
): RssFeed? =
    when {
        id != null -> firstOrNull { it.id == id }
        !url.isNullOrBlank() -> firstOrNull { it.url.equals(url, ignoreCase = true) }
        else -> null
    }

/** Tapping the tab that is open goes to the top, or looks for new stories when already there. */
@Composable
private fun ScrollToTopOnReselect(
    listState: LazyListState,
    onRefresh: () -> Unit,
) {
    val registry = LocalScrollToTopRegistry.current ?: return
    val scope = rememberCoroutineScope()
    val latestRefresh by rememberUpdatedState(onRefresh)
    val callback: () -> Unit =
        remember(listState, scope) {
            {
                if (listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0) {
                    latestRefresh()
                } else {
                    scope.launch {
                        if (listState.firstVisibleItemIndex > SLIDES_TO_TOP_FROM) {
                            listState.scrollToItem(0)
                        } else {
                            listState.animateScrollToItem(0)
                        }
                    }
                }
            }
        }
    DisposableEffect(registry, callback) {
        registry.registerCallback(callback)
        onDispose { registry.unregisterCallback(callback) }
    }
}

@Composable
private fun MarkReadDialog(
    count: Int,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.rss_mark_read_confirm_title)) },
    text = { Text(pluralStringResource(R.plurals.rss_mark_read_confirm_message, count, count)) },
    confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.rss_mark_read_confirm_action)) } },
    dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
)

@Composable
private fun SyncProgress(status: RssSyncStatus) {
    val modifier = Modifier.fillMaxWidth().padding(horizontal = screenHorizontalPadding)
    if (status.totalFeeds > 1) {
        val progress = (status.syncedFeeds.toFloat() / status.totalFeeds).coerceIn(0f, 1f)
        LinearProgressIndicator(progress = { progress }, modifier = modifier)
    } else {
        LinearProgressIndicator(modifier = modifier)
    }
}

@Composable
private fun StoryItem(
    story: StoryCardState,
    onOpen: (RssArticle) -> Unit,
    actionsFor: (RssArticle) -> StoryCardActions,
) {
    val open by rememberUpdatedState(onOpen)
    val article = story.article
    RssStoryCard(
        story = story,
        onClick = { open(article) },
        actions = remember(article) { actionsFor(article) },
        modifier = Modifier.padding(horizontal = screenHorizontalPadding),
    )
}

/** Why the list has nothing to show, the most useful answer first. */
internal enum class EmptyFeed { NoFeeds, NothingFound, Loading, AllRead, FeedFailed, NoStories }

internal fun whyEmpty(
    hasFeeds: Boolean,
    isSearching: Boolean,
    unreadOnly: Boolean,
    isSyncing: Boolean,
    feedFailed: Boolean,
): EmptyFeed =
    when {
        !hasFeeds -> EmptyFeed.NoFeeds
        isSearching -> EmptyFeed.NothingFound
        unreadOnly -> EmptyFeed.AllRead
        isSyncing -> EmptyFeed.Loading
        feedFailed -> EmptyFeed.FeedFailed
        else -> EmptyFeed.NoStories
    }

@Composable
private fun LazyItemScope.EmptyFeedNote(
    why: EmptyFeed,
    query: String,
    feed: RssFeed?,
    onAddFeed: () -> Unit,
    onClearSearch: () -> Unit,
    onShowAll: () -> Unit,
    onRefresh: () -> Unit,
) {
    val modifier = Modifier.fillParentMaxHeight(EMPTY_NOTE_HEIGHT)
    when (why) {
        EmptyFeed.NoFeeds ->
            RssEmptyNote(
                icon = FontAwesomeIcons.Solid.SquareRss,
                title = stringResource(R.string.feed_empty_no_feeds_title),
                body = stringResource(R.string.feed_empty_no_feeds_body),
                actionLabel = stringResource(R.string.add_rss_source),
                onAction = onAddFeed,
                modifier = modifier,
            )
        EmptyFeed.NothingFound ->
            RssEmptyNote(
                icon = FontAwesomeIcons.Solid.MagnifyingGlass,
                title = stringResource(R.string.feed_empty_search_title),
                body = stringResource(R.string.feed_empty_search_body, query.trim()),
                actionLabel = stringResource(R.string.feed_search_clear),
                onAction = onClearSearch,
                modifier = modifier,
            )
        EmptyFeed.Loading ->
            RssEmptyNote(
                icon = FontAwesomeIcons.Solid.SquareRss,
                title = stringResource(R.string.feed_empty_loading_title),
                body = stringResource(R.string.feed_empty_loading_body),
                modifier = modifier,
            )
        EmptyFeed.AllRead ->
            RssEmptyNote(
                icon = FontAwesomeIcons.Solid.CircleCheck,
                title = stringResource(R.string.feed_empty_unread_title),
                body = stringResource(R.string.feed_empty_unread_body),
                actionLabel = stringResource(R.string.feed_end_show_all),
                onAction = onShowAll,
                modifier = modifier,
            )
        EmptyFeed.FeedFailed ->
            RssEmptyNote(
                icon = FontAwesomeIcons.Solid.TriangleExclamation,
                title = stringResource(R.string.rss_feed_update_failed_title),
                body = storedErrorText(feed),
                actionLabel = stringResource(R.string.crux_web_error_retry),
                onAction = onRefresh,
                modifier = modifier,
            )
        EmptyFeed.NoStories ->
            RssEmptyNote(
                icon = FontAwesomeIcons.Solid.SquareRss,
                title = stringResource(R.string.feed_empty_stories_title),
                body = stringResource(R.string.feed_empty_stories_body),
                actionLabel = stringResource(R.string.feed_empty_stories_action),
                onAction = onRefresh,
                modifier = modifier,
            )
    }
}

@Composable
private fun storedErrorText(feed: RssFeed?): String =
    when (val error = remember(feed?.lastError) { parseStoredRssSyncError(feed?.lastError) }) {
        null -> ""
        is RssSyncError.Http -> stringResource(syncErrorMessageRes(error), error.status)
        else -> stringResource(syncErrorMessageRes(error))
    }
