package org.crux.rss

import android.content.Context
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class RssDatabaseDiscussionMetaTest {
    private lateinit var context: Context
    private lateinit var db: RssDatabase
    private var feedId = 0L

    private val commentsUrl = "https://news.ycombinator.com/item?id=111"
    private val link = "https://example.org/post"

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        db = RssDatabase(context, dbName = "discussion_${System.nanoTime()}.db")
        feedId = db.upsertFeed(url = "https://example.org/feed", title = "Example")
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun parsed(
        commentCount: Int? = null,
        score: Int? = null,
        wordCount: Int? = null,
        withCommentsUrl: Boolean = true,
    ) = ParsedArticle(
        externalId = "a1",
        title = "Post",
        link = link,
        author = null,
        summaryHtml = null,
        snippet = "snippet",
        imageUrl = null,
        publishedAt = 1_000L,
        commentsUrl = commentsUrl.takeIf { withCommentsUrl },
        commentCount = commentCount,
        score = score,
        wordCount = wordCount,
    )

    private fun stored(): RssArticle = db.getRecentArticles().single()

    @Test
    fun upsertStoresDiscussionColumns() {
        db.upsertArticles(feedId, listOf(parsed(commentCount = 12, score = 300, wordCount = 450)))
        val article = stored()
        assertEquals(commentsUrl, article.commentsUrl)
        assertEquals(12, article.commentCount)
        assertEquals(300, article.score)
        assertEquals(450, article.wordCount)
    }

    @Test
    fun nullCountInUpsertKeepsTheStoredCount() {
        db.upsertArticles(feedId, listOf(parsed(commentCount = 40, score = 200)))
        db.upsertArticles(feedId, listOf(parsed(commentCount = null, score = null, withCommentsUrl = false)))
        val article = stored()
        assertEquals(40, article.commentCount)
        assertEquals(200, article.score)
        assertEquals(commentsUrl, article.commentsUrl)
    }

    @Test
    fun newCountReplacesTheStoredCount() {
        db.upsertArticles(feedId, listOf(parsed(commentCount = 40, score = 200)))
        db.upsertArticles(feedId, listOf(parsed(commentCount = 55, score = 260)))
        val article = stored()
        assertEquals(55, article.commentCount)
        assertEquals(260, article.score)
    }

    @Test
    fun updateDiscussionMetaMatchesByCommentsUrl() {
        db.upsertArticles(
            feedId,
            listOf(
                parsed(),
                parsed().copy(externalId = "a2", link = "https://example.org/other", commentsUrl = "https://lobste.rs/s/abc123/x"),
            ),
        )
        val updated = db.updateDiscussionMeta(commentsUrl, commentCount = 9, score = 77)
        assertEquals(1, updated)
        val byLink = db.getRecentArticles().associateBy { it.link }
        assertEquals(9, byLink.getValue(link).commentCount)
        assertEquals(77, byLink.getValue(link).score)
        assertNull(byLink.getValue("https://example.org/other").commentCount)
    }

    @Test
    fun updateDiscussionMetaWithNullKeepsExistingValuesAndReportsNoMatchAsZero() {
        db.upsertArticles(feedId, listOf(parsed(commentCount = 5, score = 50)))
        assertEquals(1, db.updateDiscussionMeta(commentsUrl, commentCount = null, score = 60))
        assertEquals(5, stored().commentCount)
        assertEquals(60, stored().score)
        assertEquals(0, db.updateDiscussionMeta("https://news.ycombinator.com/item?id=999", 1, 1))
    }

    @Test
    fun wordCountIsFrozenOnceFullHtmlIsCached() {
        db.upsertArticles(feedId, listOf(parsed(wordCount = 100)))
        assertEquals(100, stored().wordCount)

        db.upsertArticles(feedId, listOf(parsed(wordCount = 120)))
        assertEquals(120, stored().wordCount)

        db.cacheFullArticle(link, "<p>full</p>", byline = null, siteName = null, wordCount = 2_000)
        assertEquals(2_000, stored().wordCount)

        db.upsertArticles(feedId, listOf(parsed(wordCount = 50)))
        assertEquals(2_000, stored().wordCount)
    }

    @Test
    fun cacheFullArticleWithoutWordCountLeavesTheStoredOneAlone() {
        db.upsertArticles(feedId, listOf(parsed(wordCount = 300)))
        db.cacheFullArticle(link, "<p>full</p>", byline = "Ann", siteName = "Example")
        val article = stored()
        assertEquals(300, article.wordCount)
        assertEquals("<p>full</p>", article.cachedFullHtml)
        assertEquals("Ann", article.cachedByline)
    }

    @Test
    fun cachedLookupByLinkReadsDiscussionColumns() {
        db.upsertArticles(feedId, listOf(parsed(commentCount = 3, score = 4, wordCount = 5)))
        val article = db.getCachedArticleByLink(link)!!
        assertEquals(commentsUrl, article.commentsUrl)
        assertEquals(3, article.commentCount)
        assertEquals(4, article.score)
        assertEquals(5, article.wordCount)
    }

    @Test
    fun clearArticleCacheResetsWordCountUntilTheNextSync() {
        db.upsertArticles(feedId, listOf(parsed()))
        db.cacheFullArticle(link, "<p>full</p>", byline = null, siteName = null, wordCount = 2000)
        db.clearArticleCache()
        assertNull(stored().wordCount)
        db.upsertArticles(feedId, listOf(parsed(wordCount = 100)))
        assertEquals(100, stored().wordCount)
    }
}
