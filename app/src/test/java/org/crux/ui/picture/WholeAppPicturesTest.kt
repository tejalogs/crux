package org.crux.ui.picture

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ApplicationProvider
import kotlin.reflect.KClass
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.crux.R
import org.crux.common.ProvideAndroidMediaSavePicker
import org.crux.data.model.appearance.AppearanceKeys
import org.crux.data.repository.SettingsRepository
import org.crux.rss.ParsedArticle
import org.crux.rss.RssDatabase
import org.crux.rss.RssRepository
import org.crux.ui.AppContainer
import org.crux.ui.lock.AppLock
import org.crux.ui.screen.crux.CruxPlatform
import org.crux.ui.theme.LocalSystemDarkTheme
import org.junit.Test
import org.koin.core.context.GlobalContext
import org.robolectric.annotation.Config

/**
 * The app from its root screen, with its real settings and modules. MainActivity itself is left out:
 * its splash screen holds every frame until the app is ready, which never comes on the JVM. Web
 * pages stay blank here.
 */
class WholeAppPicturesTest : ScreenPictureTest() {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun onboarding() {
        startApp()
        save("app-first-start")
        tap(R.string.crux_onboarding_get_started)
        save("app-onboarding-platforms")
        tap(hasText("Instagram") and hasClickAction())
        tap(R.string.crux_onboarding_continue)
        save("app-onboarding-signin")
        tap(R.string.crux_onboarding_signin_later)
        save("app-onboarding-calm")
    }

    @Test
    fun home() {
        finishOnboarding()
        startApp()
        waitFor(R.string.feed_empty_no_feeds_title)
        save("app-home-empty")
    }

    @Test
    fun homeWithStories() {
        finishOnboarding()
        addStories()
        startApp()
        waitFor(R.string.feed_digest_title)
        save("app-home")
        tapDescription("X")
        save("app-x-tab")
        tapDescription("Instagram")
        save("app-instagram-tab")
        tap(hasContentDescription(context.getString(R.string.open_navigation_menu)))
        save("app-side-panel")
    }

    @Test
    fun homeDark() {
        finishOnboarding()
        addStories()
        startApp(dark = true)
        waitFor(R.string.feed_digest_title)
        save("app-home-dark")
        tap(hasContentDescription(context.getString(R.string.open_navigation_menu)))
        save("app-side-panel-dark")
    }

    @Test
    fun endOfTheDigest() {
        finishOnboarding()
        addStories()
        startApp()
        waitFor(R.string.feed_digest_title)
        val end = rule.onNodeWithText(context.getString(R.string.feed_end_digest))
        for (swipe in 1..MOST_SWIPES) {
            if (runCatching { end.assertIsDisplayed() }.isSuccess) break
            rule.onAllNodes(isRoot()).onFirst().performTouchInput { swipeUp(startY = height * 0.7f, endY = height * 0.2f) }
            rule.waitForIdle()
        }
        end.assertIsDisplayed()
        save("app-home-end")
    }

    /** Columns side by side have a page of their own, and people who use them were told nothing. */
    @Test
    @Config(qualifiers = "w1000dp-h800dp-xhdpi")
    fun whatChangedIsToldInDeckModeToo() {
        finishOnboarding()
        runBlocking { fromApp(SettingsRepository::class).updateAppearance(AppearanceKeys.DeckMode, true) }
        AppLock.markUnlockedWithoutPrompt()
        startApp()
        waitFor(R.string.what_changed_title)
        save("app-deck-what-changed")
    }

    @Test
    @Config(qualifiers = "w1000dp-h800dp-xhdpi")
    fun theClosedSideRailHasRoomForItsWords() {
        finishOnboarding()
        runBlocking { fromApp(SettingsRepository::class).updateAppearance(AppearanceKeys.DeckMode, true) }
        AppLock.markUnlockedWithoutPrompt()
        startApp()
        waitFor(R.string.web_tweak_group_ads)
        save("app-deck-rail")
        rule.onAllNodes(hasText(context.getString(R.string.web_tweaks_title))).assertCountEquals(0)
        rule.onAllNodes(hasText(context.getString(R.string.drawer_section_sovereignty_and_system))).assertCountEquals(0)
    }

    /** With no feeds tab there is no quiet place to wait for, and these people were never told. */
    @Test
    fun whatChangedIsToldOnAHomeOfSitesAlone() {
        finishOnboarding(CruxPlatform.entries.filter { it.site != null })
        AppLock.markUnlockedWithoutPrompt()
        startApp()
        waitFor(R.string.what_changed_title)
        save("app-sites-only-what-changed")
    }

    private fun save(name: String) = assertTrue(rule.savePicture(name).length() > 0, name)

    /** The feeds are read on another thread; a picture taken too early shows an empty page. */
    private fun waitFor(text: Int) {
        val wanted = hasText(context.getString(text))
        runCatching { rule.waitUntil(START_TIMEOUT_MS) { rule.onAllNodes(wanted).fetchSemanticsNodes().isNotEmpty() } }
            .onFailure { save("app-timed-out") }
            .getOrThrow()
    }

    private fun tap(text: Int) = tap(hasText(context.getString(text)) and hasClickAction())

    private fun tapDescription(description: String) = tap(described(description) and hasClickAction())

    private fun tap(target: SemanticsMatcher) {
        rule.onAllNodes(target, useUnmergedTree = false).onFirst().performClick()
        rule.waitForIdle()
    }

    private fun described(description: String) =
        SemanticsMatcher("described as $description") { node ->
            node.config.getOrElse(SemanticsProperties.ContentDescription) { emptyList() }.any { it.equals(description, ignoreCase = true) } ||
                node.config.getOrElse(SemanticsProperties.Text) { emptyList() }.any { it.text.equals(description, ignoreCase = true) }
        }

    private fun startApp(dark: Boolean = false) {
        var ready = false
        rule.setContent {
            CompositionLocalProvider(LocalSystemDarkTheme provides dark) {
                ProvideAndroidMediaSavePicker { AppContainer(afterInit = { ready = true }) }
            }
        }
        rule.waitWhileTheAppWorks(START_TIMEOUT_MS) { ready }
    }

    private fun finishOnboarding(platforms: List<CruxPlatform> = CruxPlatform.entries) {
        val settings = fromApp(SettingsRepository::class)
        val names = platforms.map { it.name }
        runBlocking {
            settings.updateAppSettings { copy(onboardingCompleted = true, cruxPlatforms = names) }
            settings.syncLiveWebTabs(enabledPlatforms = names.toSet(), platformsToAdd = names.toSet(), platformsToRemove = CruxPlatform.entries.map { it.name }.toSet() - names.toSet())
        }
    }

    /**
     * The app's own start already reads the feeds once, at a moment of its choosing. Stories written
     * past it are told to it at the end, or the page would sometimes say "No feeds yet".
     */
    private fun addStories() {
        val feeds = RssRepository.get(context)
        runBlocking { feeds.ensureLoaded() }
        val db = RssDatabase(context)
        val now = System.currentTimeMillis()
        SAMPLE_FEEDS.forEachIndexed { feedIndex, (feed, titles) ->
            val id = db.upsertFeed(url = "https://example.org/$feedIndex.xml", title = feed, siteUrl = "https://example.org/$feedIndex")
            val articles =
                titles.mapIndexed { index, title ->
                    ParsedArticle(
                        externalId = "$feedIndex-$index",
                        title = title,
                        link = "https://example.org/$feedIndex/$index",
                        author = "Sample author",
                        summaryHtml = null,
                        snippet = "A short sample summary, long enough to show how two lines of text sit under a title in the list.",
                        imageUrl = null,
                        publishedAt = now - (feedIndex * 3 + index * 7 + 1) * HOUR_MS,
                        wordCount = 900 + index * 400,
                    )
                }
            db.upsertArticles(id, articles)
            // Synced just now, so the app starts no download of its own.
            db.updateFeedSyncMeta(id, etag = null, lastModified = null, error = null, syncedAt = now)
        }
        db.close()
        RssRepository::class.java.getDeclaredMethod("reloadStateFromDb").apply { isAccessible = true }.invoke(feeds)
    }

    /** By reflection: Koin's build-time check does not know the app's modules from the test sources. */
    private fun <T : Any> fromApp(type: KClass<T>): T {
        val koin = GlobalContext.get()
        val get = koin.javaClass.methods.first { it.name == "get" && it.parameterCount == 3 && it.parameterTypes[0] == KClass::class.java }
        return type.java.cast(get.invoke(koin, type, null, null))!!
    }

    private companion object {
        const val MOST_SWIPES = 8
        const val START_TIMEOUT_MS = 20_000L
        const val HOUR_MS = 3_600_000L
        val SAMPLE_FEEDS =
            listOf(
                "Field Notes" to listOf("How rivers remember their old paths", "A year of measuring one tree", "What the tide tables leave out"),
                "The Long Read" to listOf("The library that lends out seeds", "Why old maps got the coast right", "Letters from a lighthouse keeper"),
                "Plain Engineering" to listOf("Small programs that lasted thirty years", "The case for boring databases", "Notes on writing fewer tests, better"),
            )
    }
}
