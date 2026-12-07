package org.crux.rss

import org.crux.data.datastore.model.AppSettings
import org.crux.ui.screen.crux.isReturningOnboardingUser
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class LegacyRssMigratorFreshInstallTest {
    private val context = RuntimeEnvironment.getApplication()
    private val db = RssDatabase(context, dbName = "fresh_${System.nanoTime()}.db")

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun freshInstallStaysEmptyAndIsNotAReturningUser() {
        LegacyRssMigrator.ensureInitialized(context, db)
        val feeds = db.getAllFeeds()
        assertTrue(feeds.isEmpty())
        assertFalse(isReturningOnboardingUser(AppSettings(version = ""), feeds.map { it.url }.toSet()))
    }

    @Test
    fun silentlySeededStarterPackIsNotAReturningUser() {
        val starter = CuratedRssDirectory.starterFeeds.map { it.url }.toSet()
        assertFalse(isReturningOnboardingUser(AppSettings(version = ""), starter))
        assertTrue(isReturningOnboardingUser(AppSettings(version = ""), starter + "https://example.org/rss"))
        assertTrue(isReturningOnboardingUser(AppSettings(version = "", rssDefaultsSeeded = true), starter))
    }
}
