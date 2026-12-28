package org.crux.ui.picture

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import androidx.compose.animation.core.PathEasing
import androidx.compose.ui.graphics.IntervalTree
import androidx.compose.ui.graphics.PathSegment
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.crux.R
import org.crux.common.ProvideAndroidMediaSavePicker
import org.crux.data.repository.SettingsRepository
import org.crux.rss.RssRepository
import org.crux.ui.AppContainer
import org.crux.ui.lock.AppLock
import org.crux.ui.route.androidNavigationSpatialEasing
import org.crux.ui.screen.crux.CruxPlatform
import org.crux.ui.screen.home.LiveWebPrivateScreens
import org.crux.ui.screen.home.LiveWebSite
import org.crux.ui.screen.home.calm.CALM_INTRO_VERSION
import org.crux.ui.screen.home.calm.CalmSettingsStore
import org.crux.ui.screen.home.liveWebSite
import org.crux.ui.screen.rss.DigestDay
import org.crux.ui.screen.rss.DigestDayStore
import org.crux.widget.SiteWidget
import org.crux.widget.SiteWidgetProvider
import org.crux.widget.WidgetTap
import org.crux.widget.placeWidget
import org.crux.widget.storeStories
import org.crux.widget.toIntent
import org.crux.widget.today
import org.crux.widget.widgetView
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.koin.core.context.GlobalContext
import org.robolectric.Shadows.shadowOf
import kotlin.reflect.KClass

/** The whole app, started by a tap on the widget while a site was the tab left last. */
class WidgetTapPicturesTest : ScreenPictureTest(NO_MOTION) {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val own by lazy { rule.activity.intent }

    /**
     * The curve that one screen follows another along is read by a library that is there only on a phone. Here it
     * becomes a straight line.
     */
    @Before
    fun moveInAStraightLine() {
        LiveWebPrivateScreens.resetForTest()
        val line =
            PathSegment::class.java.declaredConstructors
                .first { it.parameterCount == 3 }
                .apply { isAccessible = true }
                .newInstance(PathSegment.Type.Line, floatArrayOf(0f, 0f, 1f, 1f), 0f) as PathSegment
        val segments = IntervalTree<PathSegment>().apply { addInterval(0f, 1f, line) }
        PathEasing::class.java.getDeclaredField("intervals").apply { isAccessible = true }.set(androidNavigationSpatialEasing, segments)
    }

    /** The rule knows its activity by the intent, and waits for ever for one that has another. */
    @After
    fun giveTheIntentBack() {
        rule.runOnUiThread { rule.activity.intent = own }
        LiveWebPrivateScreens.resetForTest()
    }

    @Test
    fun aStoryOpensInTheReaderAndNoSiteLoads() {
        leaveOnX()
        startWith(WidgetTap.Story("Salt roads"))
        waitFor("Title Salt roads")
        rule.savePicture("widget-tap-story")
        assertFalse("the site left last must not load", LiveWebPrivateScreens.webContentShown.value)
        rule.waitWhileTheAppWorks(TIMEOUT_MS) { runBlocking { RssRepository.get(context).articleById("Salt roads")!!.isRead } }

        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        waitFor(context.getString(R.string.feed_digest_title))
        rule.savePicture("widget-tap-story-back")
        assertFalse(LiveWebPrivateScreens.webContentShown.value)
    }

    /** Without a tap the site does load, so the checks above can fail. */
    @Test
    fun withoutATapTheSiteLeftLastLoads() {
        leaveOnX()
        AppLock.markUnlockedWithoutPrompt()
        rule.setContent { ProvideAndroidMediaSavePicker { AppContainer(afterInit = {}) } }
        rule.waitWhileTheAppWorks(TIMEOUT_MS) { LiveWebPrivateScreens.webContentShown.value }
    }

    @Test
    fun theTitleRowOpensTheDigest() {
        leaveOnX()
        startWith(WidgetTap.Digest)
        waitFor(context.getString(R.string.feed_digest_title))
        rule.savePicture("widget-tap-digest")
        assertFalse(LiveWebPrivateScreens.webContentShown.value)
        rule.waitWhileTheAppWorks(TIMEOUT_MS) { runBlocking { settings().appSettings.first().lastHomeTabId.startsWith("rss.all") } }
    }

    @Test
    fun anUnknownStoryOpensTheDigest() {
        leaveOnX()
        startWith(WidgetTap.Story("https://example.org/never-stored"))
        waitFor(context.getString(R.string.feed_digest_title))
    }

    /** Or the widget would go on saying that nothing was picked yet, and lead here again. */
    @Test
    fun aDayWithoutPicksIsNotedForTheWidget() {
        leaveOnX()
        runBlocking { RssRepository.get(context).markAllRead() }
        assertNull(DigestDayStore(context).load())
        startWith(WidgetTap.Digest)
        waitFor(context.getString(R.string.feed_digest_none))
        rule.waitWhileTheAppWorks(TIMEOUT_MS) { DigestDayStore(context).load() == DigestDay(today, emptyList()) }
    }

    @Test
    fun aTapWhileCruxIsOpenLeadsThereOnce() {
        leaveOnX()
        startWith(WidgetTap.Digest)
        waitFor(context.getString(R.string.feed_digest_title))
        val tap = WidgetTap.Story("Copper kettles").toIntent(context)
        rule.runOnUiThread { InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(rule.activity, tap) }
        rule.waitWhileTheAppWorks(TIMEOUT_MS) { runBlocking { RssRepository.get(context).articleById("Copper kettles")!!.isRead } }
        rule.onNodeWithContentDescription(context.getString(R.string.navigate_back)).assertExists()
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
        waitFor(context.getString(R.string.feed_digest_title))
        assertFalse(LiveWebPrivateScreens.webContentShown.value)
    }

    @Test
    fun theMenuOffersTheWidgetUntilOneIsPlaced() {
        shadowOf(AppWidgetManager.getInstance(context)).setRequestPinAppWidgetSupported(true)
        leaveOnX()
        startWith(WidgetTap.Digest)
        waitFor(context.getString(R.string.feed_digest_title))
        // The first one: every story has a menu of its own below it.
        rule.onAllNodesWithContentDescription(context.getString(R.string.more)).onFirst().performClick()
        waitFor(context.getString(R.string.widget_add))
        rule.savePicture("widget-add-menu")
    }

    @Test
    fun aSiteButtonOpensThatTabAndNoOther() {
        leaveOnX()
        startWith(WidgetTap.Site(LiveWebSite.Reddit))
        rule.waitWhileTheAppWorks(TIMEOUT_MS) { hostsLoaded().isNotEmpty() }
        rule.savePicture("widget-tap-site")
        assertEquals(setOf("www.reddit.com"), hostsLoaded())
        waitForTab("web.reddit")
    }

    /** The rules of the site's tab apply however the person got there. */
    @Test
    fun thePauseStandsBeforeTheSiteFromTheWidgetToo() {
        leaveOnX(pauseSeconds = 6)
        startWith(WidgetTap.Site(LiveWebSite.Reddit))
        val pause = context.getString(R.string.calm_pause_pane, "Reddit")
        rule.waitUntil(TIMEOUT_MS) { rule.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, pause)).fetchSemanticsNodes().isNotEmpty() }
        rule.savePicture("widget-tap-site-pause")
        waitForTab("web.reddit")
    }

    @Test
    fun aSiteButtonWhileCruxIsOpenGoesToThatTab() {
        leaveOnX()
        startWith(WidgetTap.Digest)
        waitFor(context.getString(R.string.feed_digest_title))
        assertEquals(emptySet<String>(), hostsLoaded())
        tapWhileOpen(WidgetTap.Site(LiveWebSite.Mastodon))
        rule.waitWhileTheAppWorks(TIMEOUT_MS) { hostsLoaded().isNotEmpty() }
        assertEquals(setOf("mastodon.social"), hostsLoaded())
        waitForTab("web.mastodon")
    }

    @Test
    fun theReadingListAndWritingLoadNoSite() {
        leaveOnX()
        startWith(WidgetTap.Write)
        waitFor(context.getString(R.string.crux_compose_title))
        rule.savePicture("widget-tap-write")
        // Over the post, and the post stays below it.
        tapWhileOpen(WidgetTap.ReadingList)
        rule.waitForIdle()
        rule.savePicture("widget-tap-reading-list")
        rule.onAllNodes(hasText(context.getString(R.string.crux_compose_title))).assertCountEquals(0)
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        waitFor(context.getString(R.string.crux_compose_title))
        assertEquals(emptySet<String>(), hostsLoaded())
    }

    /** Home stands behind the sheet, and without a feeds tab it has nothing to show there but a site. */
    @Test
    fun writingLoadsNoSiteAlsoWithoutAFeedsTab() {
        leaveOnX(withFeedsTab = false)
        startWith(WidgetTap.Write)
        waitFor(context.getString(R.string.crux_compose_title))
        rule.waitForIdle()
        rule.savePicture("widget-tap-write-only-sites")
        assertEquals(emptySet<String>(), hostsLoaded())
        assertFalse(LiveWebPrivateScreens.webContentShown.value)
    }

    @Test
    fun withoutAFeedsTabHomeComesBackOnceThePersonGoesThere() {
        leaveOnX(withFeedsTab = false)
        startWith(WidgetTap.Story("Salt roads"))
        waitFor("Title Salt roads")
        rule.waitForIdle()
        assertFalse(LiveWebPrivateScreens.webContentShown.value)
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitWhileTheAppWorks(TIMEOUT_MS) { hostsLoaded().isNotEmpty() }
        waitForTab("web.x")
    }

    /** Setup began with a tap on a widget and was finished after Crux had been opened from its icon. */
    @Test
    fun homeIsNotLeftEmptyWhenTheTapWasReplacedDuringSetup() {
        leaveOnX()
        runBlocking { settings().updateAppSettings { copy(onboardingCompleted = false) } }
        startWith(WidgetTap.Digest)
        waitFor(context.getString(R.string.crux_onboarding_get_started))
        rule.runOnUiThread { rule.activity.intent = Intent(Intent.ACTION_MAIN) }
        runBlocking { settings().updateAppSettings { copy(onboardingCompleted = true) } }
        rule.waitWhileTheAppWorks(TIMEOUT_MS) { hostsLoaded().isNotEmpty() }
        waitForTab("web.x")
    }

    /** With the app's own list of tabs: nothing before setup, then the sites that were chosen, as they are changed. */
    @Test
    fun theSiteButtonsAreTheTabsOfHome() {
        placeWidget(context, provider = SiteWidgetProvider::class.java)
        val widget = SiteWidget.get(context)
        runBlocking { widget.draw() }
        assertTrue(siteNames().none { name -> LiveWebSite.entries.any { it.name == name } })
        leaveOnX()
        widget.watch()
        val sites = LiveWebSite.entries.map { it.name }
        rule.waitUntil(TIMEOUT_MS) { siteNames().any { it in sites } }
        val names = runBlocking { settings().homeTimelineTabs.first() }.mapNotNull { it.liveWebSite()?.name }
        assertEquals(names.take(siteNames().size), siteNames().filter { it in sites })
        runBlocking { settings().syncLiveWebTabs(setOf("Rss", "Mastodon"), platformsToAdd = emptySet(), platformsToRemove = setOf("X", "Instagram", "LinkedIn", "Reddit")) }
        rule.waitUntil(TIMEOUT_MS) { siteNames().filter { it in sites } == listOf("Mastodon") }
        assertEquals("and nothing was loaded for it", emptySet<String>(), hostsLoaded())
    }

    /** What the buttons say to a screen reader; their names may be left out for want of room. */
    private fun siteNames(): List<String> {
        fun buttons(view: View): List<View> =
            if (view.id == R.id.widget_site) listOf(view) else (view as? ViewGroup)?.let { group -> (0 until group.childCount).flatMap { buttons(group.getChildAt(it)) } }.orEmpty()
        return buttons(checkNotNull(widgetView(context))).map { it.contentDescription.toString() }
    }

    private fun tapWhileOpen(tap: WidgetTap) =
        rule.runOnUiThread { InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(rule.activity, tap.toIntent(context)) }

    /** The sites whose pages are on screen, by the address they were told to load. */
    private fun hostsLoaded(): Set<String> =
        rule.runOnUiThread { webViewsIn(rule.activity.window.decorView).mapNotNull { shadowOf(it).lastLoadedUrl?.let(Uri::parse)?.host }.toSet() }

    private fun webViewsIn(view: View): List<WebView> =
        when (view) {
            is WebView -> listOf(view)
            is ViewGroup -> (0 until view.childCount).flatMap { webViewsIn(view.getChildAt(it)) }
            else -> emptyList()
        }

    /** Home writes down which tab it shows. A test that ends before that would leave it at work without its app. */
    private fun waitForTab(id: String) {
        rule.waitWhileTheAppWorks(TIMEOUT_MS) { runBlocking { settings().appSettings.first().lastHomeTabId.startsWith(id) } }
        rule.waitForIdle()
    }

    private fun startWith(tap: WidgetTap) {
        checkNotNull(own)
        rule.runOnUiThread { rule.activity.intent = tap.toIntent(context) }
        AppLock.markUnlockedWithoutPrompt()
        rule.setContent { ProvideAndroidMediaSavePicker { AppContainer(afterInit = {}) } }
    }

    private fun leaveOnX(
        pauseSeconds: Int = 0,
        withFeedsTab: Boolean = true,
    ) {
        CalmSettingsStore.get(context).update { it.copy(introSeen = CALM_INTRO_VERSION, pauseSeconds = pauseSeconds) }
        val names = CruxPlatform.entries.map { it.name }.toSet()
        runBlocking {
            settings().updateAppSettings { copy(onboardingCompleted = true, cruxPlatforms = names.toList()) }
            settings().syncLiveWebTabs(enabledPlatforms = names, platformsToAdd = names, platformsToRemove = emptySet())
            if (!withFeedsTab) settings().syncLiveWebTabs(names - "Rss", platformsToAdd = emptySet(), platformsToRemove = setOf("Rss"))
            assertEquals(withFeedsTab, settings().homeTimelineTabs.first().any { it.id.startsWith("rss.all") })
            val x = settings().homeTimelineTabs.first().map { it.id }.first { "x" in it.lowercase().substringAfterLast('.') && !it.startsWith("rss") }
            settings().updateAppSettings { copy(lastHomeTabId = x) }
            RssRepository.get(context).ensureLoaded()
        }
        storeStories(context, "Salt roads", "Copper kettles", "Winter barley")
        RssRepository::class.java.getDeclaredMethod("reloadStateFromDb").apply { isAccessible = true }.invoke(RssRepository.get(context))
    }

    private fun waitFor(words: String) {
        val wanted = hasText(words, substring = true)
        runCatching { rule.waitUntil(TIMEOUT_MS) { rule.onAllNodes(wanted).fetchSemanticsNodes().isNotEmpty() } }
            .onFailure { rule.savePicture("widget-tap-timed-out") }
            .getOrThrow()
        assertTrue(rule.onAllNodes(isRoot()).fetchSemanticsNodes().isNotEmpty())
    }

    private fun settings(): SettingsRepository = fromApp(SettingsRepository::class)

    /** By reflection: Koin's build-time check does not know the app's modules from the test sources. */
    private fun <T : Any> fromApp(type: KClass<T>): T {
        val koin = GlobalContext.get()
        val get = koin.javaClass.methods.first { it.name == "get" && it.parameterCount == 3 && it.parameterTypes[0] == KClass::class.java }
        return type.java.cast(get.invoke(koin, type, null, null))!!
    }

    private companion object {
        const val TIMEOUT_MS = 20_000L
    }
}
