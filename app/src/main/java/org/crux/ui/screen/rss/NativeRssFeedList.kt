package org.crux.ui.screen.rss

import android.text.format.DateUtils
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.Bookmark
import compose.icons.fontawesomeicons.solid.Check
import compose.icons.fontawesomeicons.solid.CheckDouble
import compose.icons.fontawesomeicons.solid.Download
import compose.icons.fontawesomeicons.solid.MagnifyingGlass
import compose.icons.fontawesomeicons.solid.Plus
import compose.icons.fontawesomeicons.solid.RotateRight
import compose.icons.fontawesomeicons.solid.Shuffle
import compose.icons.fontawesomeicons.solid.Sliders
import compose.icons.fontawesomeicons.solid.SquareRss
import compose.icons.fontawesomeicons.solid.ThumbsDown
import compose.icons.fontawesomeicons.solid.ThumbsUp
import compose.icons.fontawesomeicons.solid.WandMagicSparkles
import compose.icons.fontawesomeicons.solid.Xmark
import kotlinx.coroutines.launch
import org.crux.R
import org.crux.data.readinglist.ReadingListRepository
import org.crux.data.model.tab.TimelineSpecIds
import org.crux.rss.RssArticle
import org.crux.rss.RssDigestEntry
import org.crux.rss.RssFeed
import org.crux.rss.RssFeedDisplayMode
import org.crux.rss.RssRepository
import org.crux.rss.RssSignalType
import org.crux.rss.RssSyncError
import org.crux.rss.RssSyncStatus
import org.crux.rss.parseStoredRssSyncError
import org.crux.ui.component.FAIcon
import org.crux.ui.route.Route
import org.crux.ui.screen.home.ExtractedSocialPost
import org.crux.ui.screen.home.LocalScrollToTopRegistry
import org.crux.ui.screen.home.SaveToBookmarkFolderSheet
import org.crux.ui.screen.home.openInSystemBrowser
import org.crux.ui.theme.screenHorizontalPadding
import org.koin.compose.koinInject
import java.text.DateFormat
import java.util.Date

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
    val syncStatus by repo.syncStatus.collectAsState()

    val resolvedFeed: RssFeed? =
        remember(feeds, feedId, feedUrl) {
            when {
                feedId != null -> feeds.firstOrNull { it.id == feedId }
                !feedUrl.isNullOrBlank() -> feeds.firstOrNull { it.url.equals(feedUrl, ignoreCase = true) }
                else -> null
            }
        }
    val singleFeedMode = feedId != null || !feedUrl.isNullOrBlank()

    var selectedFilterFeedId by rememberSaveable(feedId, feedUrl) { mutableStateOf<Long?>(null) }
    var digestMode by rememberSaveable(feedId, feedUrl) { mutableStateOf(!singleFeedMode) }
    var digestReshuffleCount by rememberSaveable(feedId, feedUrl) { mutableStateOf(0L) }
    var unreadOnly by rememberSaveable(feedId, feedUrl) { mutableStateOf(false) }
    var searchOpen by rememberSaveable(feedId, feedUrl) { mutableStateOf(false) }
    var searchQuery by rememberSaveable(feedId, feedUrl) { mutableStateOf("") }
    var pendingBookmark by remember { mutableStateOf<ExtractedSocialPost?>(null) }
    var pendingBookmarkArticleId by remember { mutableStateOf<String?>(null) }
    var confirmMarkRead by remember { mutableStateOf(false) }

    val activeReactions =
        remember(signals) {
            signals
                .filter { it.type == RssSignalType.MORE_LIKE_THIS || it.type == RssSignalType.LESS_LIKE_THIS }
                .associate { it.articleId to it.type }
        }

    LaunchedEffect(repo) {
        repo.ensureLoaded()
    }

    val effectiveFeedId = if (singleFeedMode) resolvedFeed?.id ?: feedId else selectedFilterFeedId
    val showDigest = digestMode && !singleFeedMode && selectedFilterFeedId == null && searchQuery.isBlank()
    val baseArticles =
        remember(allArticles, effectiveFeedId, singleFeedMode, feedUrl) {
            when {
                effectiveFeedId != null -> allArticles.filter { it.feedId == effectiveFeedId }
                singleFeedMode && !feedUrl.isNullOrBlank() -> emptyList()
                else -> allArticles
            }
        }
    val unreadCount = remember(baseArticles) { baseArticles.count { !it.isRead } }
    val displayedArticles =
        remember(baseArticles, unreadOnly, searchQuery) {
            val q = searchQuery.trim()
            baseArticles.filter { article ->
                val passesRead = !unreadOnly || !article.isRead
                val passesSearch =
                    q.isEmpty() ||
                        article.title.contains(q, ignoreCase = true) ||
                        article.snippet.contains(q, ignoreCase = true) ||
                        article.feedTitle.contains(q, ignoreCase = true) ||
                        (article.author?.contains(q, ignoreCase = true) == true)
                passesRead && passesSearch
            }
        }

    // Mark-read acts on what the user is looking at: digest picks or search results are scoped to
    // their own ids; otherwise it covers the active feed filter (or every feed when none is set).
    val markScopedToView = showDigest || searchQuery.isNotBlank()
    val viewUnreadIds =
        remember(showDigest, dailyDigest, displayedArticles) {
            unreadIdsForMarkRead(articlesShownInView(showDigest, dailyDigest.map { it.article }, displayedArticles))
        }
    // The unscoped action marks every unread row in the database (or feed), not just the 500 loaded,
    // so its count comes from the database to keep the confirm dialog honest.
    val dbUnreadCount by produceState(initialValue = unreadCount.toLong(), allArticles, effectiveFeedId) {
        value = runCatching { repo.countUnread(effectiveFeedId) }.getOrDefault(unreadCount.toLong())
    }
    val markReadCount = if (markScopedToView) viewUnreadIds.size else dbUnreadCount.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()

    val storedError: RssSyncError? = remember(resolvedFeed?.lastError) { parseStoredRssSyncError(resolvedFeed?.lastError) }
    val storedErrorText =
        when (val error = storedError) {
            null -> ""
            is RssSyncError.Http -> stringResource(syncErrorMessageRes(error), error.status)
            else -> stringResource(syncErrorMessageRes(error))
        }

    val listState = rememberLazyListState()
    val onRefresh: () -> Unit = {
        // Repository-scoped, so leaving this screen mid-sync does not cancel it.
        if (effectiveFeedId != null) {
            repo.requestSyncFeed(effectiveFeedId)
        } else {
            repo.requestSyncAll(force = true)
        }
    }
    val latestRefresh by rememberUpdatedState(onRefresh)

    val scrollToTopRegistry = LocalScrollToTopRegistry.current
    if (isCurrentlyVisible && scrollToTopRegistry != null) {
        val callback: () -> Unit =
            remember(listState, scope) {
                {
                    if (listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0) {
                        latestRefresh()
                    } else {
                        scope.launch {
                            if (listState.firstVisibleItemIndex > 20) {
                                listState.scrollToItem(0)
                            } else {
                                listState.animateScrollToItem(0)
                            }
                        }
                    }
                }
            }
        DisposableEffect(scrollToTopRegistry, callback, listState) {
            scrollToTopRegistry.registerCallback(callback)
            onDispose { scrollToTopRegistry.unregisterCallback(callback) }
        }
    }

    if (confirmMarkRead) {
        AlertDialog(
            onDismissRequest = { confirmMarkRead = false },
            title = { Text(stringResource(R.string.rss_mark_read_confirm_title)) },
            text = {
                Text(pluralStringResource(R.plurals.rss_mark_read_confirm_message, markReadCount, markReadCount))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmMarkRead = false
                        val ids = viewUnreadIds
                        val scoped = markScopedToView
                        val feed = effectiveFeedId
                        scope.launch {
                            if (scoped) {
                                repo.markArticlesRead(ids)
                            } else {
                                repo.markAllRead(feed)
                            }
                        }
                    },
                ) { Text(stringResource(R.string.rss_mark_read_confirm_action)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmMarkRead = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }

    pendingBookmark?.let { post ->
        val savedArticleId = pendingBookmarkArticleId
        SaveToBookmarkFolderSheet(
            post = post,
            onDismiss = { pendingBookmark = null },
            onSaved = { savedArticleId?.let { id -> scope.launch { repo.recordSignal(id, RssSignalType.SAVED) } } },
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
            if (showHeaderControls) {
                item(key = "rss_header_controls") {
                    Column(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = screenHorizontalPadding)
                                .padding(top = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                            ) {
                                if (!singleFeedMode) {
                                    FilterChip(
                                        selected = showDigest,
                                        onClick = {
                                            digestMode = true
                                            unreadOnly = false
                                            selectedFilterFeedId = null
                                        },
                                        leadingIcon = {
                                            FAIcon(
                                                imageVector = FontAwesomeIcons.Solid.WandMagicSparkles,
                                                contentDescription = null,
                                                modifier = Modifier.size(12.dp),
                                            )
                                        },
                                        label = { Text("Digest") },
                                    )
                                }
                                FilterChip(
                                    selected = !showDigest && !unreadOnly,
                                    onClick = {
                                        digestMode = false
                                        unreadOnly = false
                                    },
                                    label = { Text(stringResource(R.string.rss_curated_category_all)) },
                                )
                                FilterChip(
                                    selected = !showDigest && unreadOnly,
                                    onClick = {
                                        digestMode = false
                                        unreadOnly = true
                                    },
                                    label = {
                                        Text(
                                            if (unreadCount > 0) "Unread ($unreadCount)" else "Unread",
                                        )
                                    },
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                IconButton(
                                    onClick = {
                                        searchOpen = !searchOpen
                                        if (!searchOpen) searchQuery = ""
                                    },
                                ) {
                                    FAIcon(
                                        imageVector =
                                            if (searchOpen) FontAwesomeIcons.Solid.Xmark else FontAwesomeIcons.Solid.MagnifyingGlass,
                                        contentDescription = "Search articles",
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                                if (markReadCount > 0) {
                                    IconButton(
                                        onClick = { confirmMarkRead = true },
                                    ) {
                                        FAIcon(
                                            imageVector = FontAwesomeIcons.Solid.CheckDouble,
                                            contentDescription =
                                                stringResource(
                                                    if (markScopedToView) R.string.rss_mark_shown_read else R.string.rss_mark_all_read,
                                                ),
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                                if (!singleFeedMode) {
                                    IconButton(onClick = onManageFeeds) {
                                        FAIcon(
                                            imageVector = FontAwesomeIcons.Solid.Sliders,
                                            contentDescription = stringResource(R.string.rss_sources_title),
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                    IconButton(onClick = onAddFeed) {
                                        FAIcon(
                                            imageVector = FontAwesomeIcons.Solid.Plus,
                                            contentDescription = stringResource(R.string.add_rss_source),
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }
                        }

                        AnimatedVisibility(visible = searchOpen) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = { Text("Search headlines & feeds") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                trailingIcon =
                                    if (searchQuery.isNotEmpty()) {
                                        {
                                            IconButton(onClick = { searchQuery = "" }) {
                                                FAIcon(
                                                    FontAwesomeIcons.Solid.Xmark,
                                                    contentDescription = "Clear search",
                                                    modifier = Modifier.size(14.dp),
                                                )
                                            }
                                        }
                                    } else {
                                        null
                                    },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }

            if (!singleFeedMode && feeds.size > 1) {
                item(key = "rss_feed_filter_bar") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = screenHorizontalPadding),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        item(key = "filter_all_feeds") {
                            FilterChip(
                                selected = selectedFilterFeedId == null,
                                onClick = { selectedFilterFeedId = null },
                                label = { Text("All Feeds (${feeds.size})") },
                            )
                        }
                        items(feeds, key = { "filter_${it.id}" }) { feed ->
                            FilterChip(
                                selected = selectedFilterFeedId == feed.id,
                                onClick = {
                                    selectedFilterFeedId = if (selectedFilterFeedId == feed.id) null else feed.id
                                },
                                leadingIcon = {
                                    RssFeedFavicon(iconUrl = feed.iconUrl, size = 16.dp)
                                },
                                label = {
                                    val label =
                                        if (feed.unreadCount > 0) {
                                            "${feed.title} (${feed.unreadCount})"
                                        } else {
                                            feed.title
                                        }
                                    Text(
                                        text = label,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                            )
                        }
                    }
                }
            }

            if (syncStatus.syncing) {
                item(key = "rss_sync_progress") {
                    val progress =
                        if (syncStatus.totalFeeds > 0) {
                            syncStatus.syncedFeeds.toFloat() / syncStatus.totalFeeds.toFloat()
                        } else {
                            0f
                        }
                    Column(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = screenHorizontalPadding),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (syncStatus.totalFeeds > 1) {
                            LinearProgressIndicator(
                                progress = { progress.coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }

            when {
                feeds.isEmpty() -> {
                    item(key = "rss_empty_no_feeds") {
                        RssEmptyStateCard(
                            title = "No feeds yet",
                            body = "Subscribe to RSS, Atom, or JSON feeds, import an OPML file, or pick from curated sources.",
                            primaryLabel = stringResource(R.string.add_rss_source),
                            onPrimary = onAddFeed,
                        )
                    }
                }

                displayedArticles.isEmpty() && syncStatus.syncing -> {
                    item(key = "rss_syncing_initial") {
                        RssEmptyStateCard(
                            title = "Fetching your feeds…",
                            body = "Checking ${feeds.size} subscriptions for new articles.",
                            primaryLabel = null,
                            onPrimary = null,
                        )
                    }
                }

                displayedArticles.isEmpty() && unreadOnly -> {
                    item(key = "rss_all_caught_up") {
                        RssEmptyStateCard(
                            title = "All caught up",
                            body = "Every article in this view has been read.",
                            primaryLabel = "Show all articles",
                            onPrimary = { unreadOnly = false },
                        )
                    }
                }

                displayedArticles.isEmpty() && singleFeedMode && searchQuery.isBlank() && storedError != null -> {
                    item(key = "rss_empty_feed_error") {
                        RssEmptyStateCard(
                            title = stringResource(R.string.rss_feed_update_failed_title),
                            body = storedErrorText,
                            primaryLabel = stringResource(R.string.crux_web_error_retry),
                            onPrimary = onRefresh,
                        )
                    }
                }

                displayedArticles.isEmpty() -> {
                    item(key = "rss_empty_articles") {
                        RssEmptyStateCard(
                            title = if (searchQuery.isNotBlank()) "No matching articles" else "No articles loaded yet",
                            body =
                                if (searchQuery.isNotBlank()) {
                                    "Try a different keyword or clear the search filter."
                                } else {
                                    "Pull down or tap refresh to sync the latest stories."
                                },
                            primaryLabel = if (searchQuery.isNotBlank()) "Clear search" else "Refresh feeds",
                            onPrimary = {
                                if (searchQuery.isNotBlank()) searchQuery = "" else onRefresh()
                            },
                        )
                    }
                }

                else -> {
                    val renderList: List<Pair<RssArticle, RssDigestEntry?>> =
                        if (showDigest && dailyDigest.isNotEmpty()) {
                            dailyDigest.map { it.article to it }
                        } else {
                            displayedArticles.map { it to null }
                        }
                    // All-feeds view only: a single feed shows its own stored error, and the status covers every feed.
                    rssSyncStatusLine(syncStatus)?.takeIf { !singleFeedMode }?.let { line ->
                        item(key = "rss_sync_status_line") {
                            RssSyncStatusRow(
                                line = line,
                                onOpenSubscriptions = onManageFeeds,
                                modifier = Modifier.padding(horizontal = screenHorizontalPadding),
                            )
                        }
                    }
                    if (showDigest && dailyDigest.isNotEmpty()) {
                        item(key = "rss_digest_banner") {
                            RssDigestBanner(
                                pickCount = dailyDigest.size,
                                trainedSignals = signals.size,
                                onReshuffle = {
                                    digestReshuffleCount += 1L
                                    scope.launch { repo.reshuffleDigest(digestReshuffleCount) }
                                },
                                modifier = Modifier.padding(horizontal = screenHorizontalPadding),
                            )
                        }
                    }
                    items(
                        items = renderList,
                        key = { (article, entry) -> if (entry != null) "digest_${article.id}" else article.id },
                    ) { (article, digestEntry) ->
                        val isSaved by remember(article.link) { readingListRepo.isSaved(article.link) }.collectAsState(false)
                        RssArticleCard(
                            article = article,
                            isSaved = isSaved,
                            digestReason = digestEntry?.reason,
                            isExplorePick = digestEntry?.isExplore == true,
                            activeReaction = activeReactions[article.id],
                            modifier = Modifier.padding(horizontal = screenHorizontalPadding),
                            onClick = {
                                scope.launch {
                                    repo.markRead(article.id, true)
                                    repo.recordSignal(article.id, RssSignalType.OPENED)
                                }
                                when (article.feedDisplayMode) {
                                    RssFeedDisplayMode.OPEN_IN_BROWSER -> {
                                        openInSystemBrowser(context, article.link)
                                    }

                                    RssFeedDisplayMode.DESCRIPTION_ONLY -> {
                                        onOpenArticle(
                                            Route.Rss.Detail(
                                                url = article.link,
                                                descriptionHtml = article.summaryHtml,
                                                title = article.title,
                                                fallbackHtml = article.summaryHtml,
                                            ),
                                        )
                                    }

                                    RssFeedDisplayMode.FULL_CONTENT -> {
                                        onOpenArticle(
                                            Route.Rss.Detail(
                                                url = article.link,
                                                title = article.title,
                                                fallbackHtml = article.summaryHtml,
                                            ),
                                        )
                                    }
                                }
                            },
                            onToggleRead = {
                                scope.launch { repo.markRead(article.id, !article.isRead) }
                            },
                            onMoreLikeThis = {
                                scope.launch { repo.toggleReaction(article.id, RssSignalType.MORE_LIKE_THIS) }
                            },
                            onLessLikeThis = {
                                scope.launch { repo.toggleReaction(article.id, RssSignalType.LESS_LIKE_THIS) }
                            },
                            onOpenDiscussion = { discussionUrl ->
                                onOpenArticle(Route.Rss.Detail(url = discussionUrl, title = article.title))
                                scope.launch { repo.recordSignal(article.id, RssSignalType.OPENED) }
                            },
                            onBookmark = {
                                pendingBookmarkArticleId = article.id
                                pendingBookmark =
                                    ExtractedSocialPost(
                                        id = article.link,
                                        title = article.title,
                                        authorName = article.author?.takeIf { it.isNotBlank() } ?: article.feedTitle,
                                        authorHandle = "rss",
                                        authorAvatarUrl = article.feedIconUrl,
                                        contentText = article.snippet.ifBlank { article.title },
                                        sourceUrl = article.link,
                                        platformId = "rss",
                                        mediaUrls = listOfNotNull(article.imageUrl),
                                        contentHtml = savedHtmlFor(article),
                                    )
                            },
                        )
                    }
                    item(key = "rss_bottom_spacer") {
                        Spacer(modifier = Modifier.height(16.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun RssDigestBanner(
    pickCount: Int,
    trainedSignals: Int,
    onReshuffle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "Today's Digest · $pickCount calm picks",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
                Text(
                    text =
                        if (trainedSignals > 0) {
                            "Ranked privately on your device · balanced across feeds"
                        } else {
                            "Balanced across your feeds · tap 👍/👎 to train privately on-device"
                        },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f),
                )
            }
            IconButton(onClick = onReshuffle) {
                FAIcon(
                    imageVector = FontAwesomeIcons.Solid.Shuffle,
                    contentDescription = "Reshuffle digest",
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}

@Composable
private fun RssArticleCard(
    article: RssArticle,
    onClick: () -> Unit,
    onToggleRead: () -> Unit,
    onMoreLikeThis: () -> Unit,
    onLessLikeThis: () -> Unit,
    onBookmark: () -> Unit,
    onOpenDiscussion: (String) -> Unit,
    modifier: Modifier = Modifier,
    digestReason: String? = null,
    isExplorePick: Boolean = false,
    activeReaction: RssSignalType? = null,
    isSaved: Boolean = false,
) {
    val savedStateDescription = stringResource(R.string.omni_scribe_saved)
    val readStateDescription = stringResource(R.string.rss_article_state_read)
    val unreadStateDescription = stringResource(R.string.rss_article_state_unread)
    val depthMeta = remember(article) { cardDepthMeta(article) }
    val containerColor =
        if (article.isRead) {
            MaterialTheme.colorScheme.surfaceContainerLowest
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = containerColor,
        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        modifier =
            modifier.fillMaxWidth().semantics {
                stateDescription =
                    if (article.isRead) readStateDescription else unreadStateDescription
            },
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (!article.isRead) {
                    Box(
                        modifier =
                            Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                    )
                }
                RssFeedFavicon(iconUrl = article.feedIconUrl, size = 16.dp)
                Text(
                    text = article.feedTitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                val timeLabel = remember(article.publishedAt) { formatRelativeTime(article.publishedAt) }
                if (timeLabel.isNotEmpty()) {
                    Text(
                        text = "· $timeLabel",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                        maxLines = 1,
                    )
                }
                if (!article.cachedFullHtml.isNullOrBlank()) {
                    FAIcon(
                        imageVector = FontAwesomeIcons.Solid.Download,
                        contentDescription = "Available offline",
                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                        modifier = Modifier.size(11.dp),
                    )
                }
            }

            RssArticleDepthLine(
                meta = depthMeta,
                onOpenDiscussion = { depthMeta.discussionUrl?.let(onOpenDiscussion) },
            )

            if (!digestReason.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color =
                        if (isExplorePick) {
                            MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f)
                        } else {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        },
                ) {
                    Text(
                        text = digestReason,
                        style = MaterialTheme.typography.labelSmall,
                        color =
                            if (isExplorePick) {
                                MaterialTheme.colorScheme.onTertiaryContainer
                            } else {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = article.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = if (article.isRead) FontWeight.Medium else FontWeight.SemiBold,
                        color =
                            if (article.isRead) {
                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (article.snippet.isNotBlank()) {
                        Text(
                            text = article.snippet,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (!article.imageUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = article.imageUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier =
                            Modifier
                                .size(78.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End,
            ) {
                val inactiveTint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                depthMeta.discussionUrl?.let { discussionUrl ->
                    RssDiscussionAction(articleTitle = article.title, onClick = { onOpenDiscussion(discussionUrl) })
                }
                RssCardAction(
                    icon = FontAwesomeIcons.Solid.ThumbsUp,
                    label = "More like this",
                    tint =
                        if (activeReaction == RssSignalType.MORE_LIKE_THIS) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            inactiveTint
                        },
                    activeContainer = MaterialTheme.colorScheme.primaryContainer,
                    checked = activeReaction == RssSignalType.MORE_LIKE_THIS,
                    onClick = onMoreLikeThis,
                )
                RssCardAction(
                    icon = FontAwesomeIcons.Solid.ThumbsDown,
                    label = "Less like this",
                    tint =
                        if (activeReaction == RssSignalType.LESS_LIKE_THIS) {
                            MaterialTheme.colorScheme.onErrorContainer
                        } else {
                            inactiveTint
                        },
                    activeContainer = MaterialTheme.colorScheme.errorContainer,
                    checked = activeReaction == RssSignalType.LESS_LIKE_THIS,
                    onClick = onLessLikeThis,
                )
                RssCardAction(
                    icon = FontAwesomeIcons.Solid.Check,
                    label = if (article.isRead) "Mark unread" else "Mark read",
                    tint = if (article.isRead) MaterialTheme.colorScheme.primary else inactiveTint,
                    onClick = onToggleRead,
                )
                RssCardAction(
                    icon = FontAwesomeIcons.Solid.Bookmark,
                    label = stringResource(if (isSaved) R.string.rss_card_bookmark_edit else R.string.rss_card_bookmark_save),
                    tint =
                        if (isSaved) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                        },
                    stateDescription = if (isSaved) savedStateDescription else null,
                    onClick = onBookmark,
                )
            }
        }
    }
}

@Composable
internal fun RssFeedFavicon(
    iconUrl: String?,
    size: androidx.compose.ui.unit.Dp = 20.dp,
) {
    Box(
        modifier =
            Modifier
                .size(size)
                .clip(RoundedCornerShape(4.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        FAIcon(
            imageVector = FontAwesomeIcons.Solid.SquareRss,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
            modifier = Modifier.size(size * 0.65f),
        )
        if (!iconUrl.isNullOrBlank()) {
            AsyncImage(
                model = iconUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun RssEmptyStateCard(
    title: String,
    body: String,
    primaryLabel: String?,
    onPrimary: (() -> Unit)?,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = screenHorizontalPadding, vertical = 24.dp),
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FAIcon(
                imageVector = FontAwesomeIcons.Solid.SquareRss,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp),
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (primaryLabel != null && onPrimary != null) {
                Spacer(modifier = Modifier.height(4.dp))
                FilledTonalButton(onClick = onPrimary) {
                    Text(primaryLabel)
                }
            }
        }
    }
}

internal fun formatRelativeTime(epochMs: Long): String {
    if (epochMs <= 0L) return ""
    val now = System.currentTimeMillis()
    return runCatching {
        DateUtils
            .getRelativeTimeSpanString(
                epochMs,
                now,
                DateUtils.MINUTE_IN_MILLIS,
                DateUtils.FORMAT_ABBREV_RELATIVE,
            ).toString()
    }.getOrDefault("")
}

internal fun formatFullDateTime(epochMs: Long): String {
    if (epochMs <= 0L) return ""
    return runCatching {
        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(epochMs))
    }.getOrDefault("")
}

/** What the quiet one-line status under the list header says after a sync. */
internal sealed interface RssSyncStatusLine {
    /** Every feed synced: when it finished. */
    data class Updated(
        val at: Long,
    ) : RssSyncStatusLine

    /** Some feeds failed; the rest were updated at [at] (null when none of them were). */
    data class SomeFailed(
        val failed: Int,
        val at: Long?,
    ) : RssSyncStatusLine

    /** No feed could be updated, which is usually a lost connection. */
    data object AllFailed : RssSyncStatusLine
}

/** Null while a sync runs or before any sync finished in this session, so nothing extra is shown then. */
internal fun rssSyncStatusLine(status: RssSyncStatus): RssSyncStatusLine? =
    when {
        status.syncing || status.lastSyncedAt <= 0L -> null
        status.errorCount <= 0 -> RssSyncStatusLine.Updated(status.lastSyncedAt)
        status.totalFeeds > 1 && status.errorCount >= status.totalFeeds -> RssSyncStatusLine.AllFailed
        else ->
            RssSyncStatusLine.SomeFailed(
                failed = status.errorCount,
                at = status.lastSyncedAt.takeIf { status.errorCount < status.totalFeeds },
            )
    }

@Composable
private fun RssSyncStatusRow(
    line: RssSyncStatusLine,
    onOpenSubscriptions: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    fun timeOf(at: Long): String =
        if (DateUtils.isToday(at)) {
            android.text.format.DateFormat.getTimeFormat(context).format(Date(at))
        } else {
            formatFullDateTime(at)
        }
    val text =
        when (line) {
            is RssSyncStatusLine.Updated -> stringResource(R.string.ux_rss_sync_updated_at, timeOf(line.at))
            is RssSyncStatusLine.SomeFailed -> {
                val failed = pluralStringResource(R.plurals.ux_rss_sync_feeds_failed, line.failed, line.failed)
                val updated = line.at?.let { stringResource(R.string.ux_rss_sync_updated_at, timeOf(it)) }
                if (updated != null) "$failed · $updated" else failed
            }
            RssSyncStatusLine.AllFailed -> stringResource(R.string.ux_rss_sync_all_failed)
        }
    val hasErrors = line !is RssSyncStatusLine.Updated
    val openLabel = stringResource(R.string.ux_rss_sync_open_subscriptions)
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = if (hasErrors) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier =
            if (hasErrors) {
                modifier
                    .fillMaxWidth()
                    .clickable(onClickLabel = openLabel, role = Role.Button, onClick = onOpenSubscriptions)
                    .minimumInteractiveComponentSize()
                    .wrapContentHeight(Alignment.CenterVertically)
            } else {
                modifier.fillMaxWidth()
            },
    )
}

/** The articles on screen: digest picks when the digest is shown and non-empty, else the list. */
internal fun articlesShownInView(
    showDigest: Boolean,
    digestArticles: List<RssArticle>,
    displayed: List<RssArticle>,
): List<RssArticle> = if (showDigest && digestArticles.isNotEmpty()) digestArticles else displayed

/** Ids of the unread articles in [visible]: the set a "mark all read" tap should touch. */
internal fun unreadIdsForMarkRead(visible: List<RssArticle>): List<String> = visible.filter { !it.isRead }.map { it.id }

/**
 * 48dp action target. When [checked] is non-null it is a toggle (state announced by TalkBack, shown
 * by a filled [activeContainer] as well as tint); otherwise a plain button.
 */
@Composable
private fun RssCardAction(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    checked: Boolean? = null,
    activeContainer: Color = Color.Transparent,
    stateDescription: String? = null,
) {
    val interaction =
        if (checked != null) {
            Modifier.toggleable(value = checked, role = Role.Checkbox, onValueChange = { onClick() })
        } else {
            Modifier.clickable(role = Role.Button, onClick = onClick)
        }
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            modifier
                .minimumInteractiveComponentSize()
                .clip(CircleShape)
                .then(interaction)
                .then(
                    if (stateDescription != null) {
                        Modifier.semantics { this.stateDescription = stateDescription }
                    } else {
                        Modifier
                    },
                ),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier =
                Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(if (checked == true) activeContainer else Color.Transparent),
        ) {
            FAIcon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
