package org.crux.ui.screen.home.calm

import android.app.Application
import org.crux.ui.screen.home.LiveWebSite
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalTime
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], manifest = Config.NONE, application = Application::class)
class CalmWordsTest {
    private val resources = RuntimeEnvironment.getApplication().resources

    private fun words(
        stop: CalmStop,
        site: LiveWebSite = LiveWebSite.X,
        today: SiteDay = SiteDay(),
        now: LocalTime = LocalTime.of(0, 40),
        is24Hour: Boolean = true,
        hasSuggestions: Boolean = false,
    ) = calmWords(
        resources = resources,
        stop = stop,
        site = site,
        today = today,
        clock = CalmTimeFormat(now = now, is24Hour = is24Hour, locale = Locale.ENGLISH),
        hasSuggestions = hasSuggestions,
    )

    @Test
    fun thePauseSaysTheSiteAndTodayInOneLine() {
        val fact = { opens: Int, seconds: Int ->
            words(CalmStop.Pause(6), LiveWebSite.Instagram, SiteDay(opens = opens, seconds = seconds)).detail
        }
        val words = words(CalmStop.Pause(6), LiveWebSite.Instagram)
        assertEquals("Instagram", words.title)
        assertEquals("Not now", words.stop)
        assertEquals("Open Instagram", words.goOn)
        assertNull("nothing to say on the first opening", fact(0, 0))
        assertNull(fact(0, 59))
        assertEquals("Opened once today.", fact(1, 59))
        assertEquals("Opened once today, 1 minute.", fact(1, 60))
        assertEquals("Opened twice today, 18 minutes.", fact(2, 18 * 60 + 40))
        assertEquals("Opened 5 times today, 1 hour 42 minutes.", fact(5, 102 * 60))
        assertEquals("4 minutes today.", fact(0, 240))
    }

    @Test
    fun aRestingSiteHasOneButton() {
        val words = words(CalmStop.Rest, LiveWebSite.LinkedIn)
        assertEquals("LinkedIn is closed", words.title)
        assertNull(words.stop)
        assertEquals("Open LinkedIn", words.goOn)
    }

    @Test
    fun theCheckNamesTheSitesItCounted() {
        val title = { minutes: Int, sites: List<LiveWebSite> -> words(CalmStop.CheckIn(minutes, sites)).title }
        assertEquals("15 minutes on X.", title(15, listOf(LiveWebSite.X)))
        assertEquals("16 minutes on X and Instagram.", title(16, listOf(LiveWebSite.X, LiveWebSite.Instagram)))
        assertEquals(
            "30 minutes on Reddit, X and Mastodon.",
            title(30, listOf(LiveWebSite.Reddit, LiveWebSite.X, LiveWebSite.Mastodon)),
        )
        assertEquals("30 minutes on 5 sites.", title(30, LiveWebSite.entries))
        val words = words(CalmStop.CheckIn(15, listOf(LiveWebSite.X)))
        assertEquals("Stop here" to "Keep going", words.stop to words.goOn)
    }

    @Test
    fun theFeedEndSaysHowManyPosts() {
        val words = words(CalmStop.FeedEnd(31))
        assertEquals("You've seen 31 posts.", words.title)
        assertEquals("Stop here" to "Show more", words.stop to words.goOn)
    }

    @Test
    fun upToDateOffersSuggestionsOnlyWhereThereAreAny() {
        LiveWebSite.entries.filter { it != LiveWebSite.Instagram }.forEach { site ->
            assertEquals("You're up to date with the people you follow.", words(CalmStop.CaughtUp, site).title)
        }
        assertEquals("Show suggested posts", words(CalmStop.CaughtUp, hasSuggestions = true).goOn)
        assertEquals("there is always a way on", "Back to the posts", words(CalmStop.CaughtUp).goOn)
    }

    /** Instagram's end is told by what Crux hides after it; nobody knows whether every post was seen. */
    @Test
    fun whereOnlySuggestionsAreLeftNobodyIsToldThatTheySawEverything() {
        val left = "Only suggested posts are left here."
        assertEquals(left, words(CalmStop.CaughtUp, LiveWebSite.Instagram, hasSuggestions = true).title)
        assertEquals("also when they show by now", left, words(CalmStop.CaughtUp, LiveWebSite.Instagram).title)
        assertEquals("on any site that hides some", left, words(CalmStop.CaughtUp, hasSuggestions = true).title)
    }

    @Test
    fun theLimitSaysWhatIsTrue() {
        val title = { minutes: Int, limit: Int -> words(CalmStop.DailyLimit(minutes, limit)).title }
        assertEquals("60 minutes today, the limit you set.", title(60, 60))
        assertEquals("2 hours today, the limit you set.", title(120, 120))
        assertEquals("75 minutes today. You set a limit of 60 minutes.", title(75, 60))
        assertEquals("2 hours 15 minutes today. You set a limit of 2 hours.", title(135, 120))
        val words = words(CalmStop.DailyLimit(60, 60))
        assertEquals("All sites together.", words.detail)
        assertEquals("Done for today" to "15 more minutes", words.stop to words.goOn)
    }

    @Test
    fun theNightTellsTheTimeTheWayThePhoneDoes() {
        val words = words(CalmStop.Night(untilMinute = 360))
        assertEquals("It's 00:40.", words.title)
        assertEquals("You asked for quiet nights until 06:00.", words.detail)
        assertEquals("Not now" to "Open for 15 minutes", words.stop to words.goOn)
        val twelve = words(CalmStop.Night(untilMinute = 390), is24Hour = false)
        assertEquals("It's 12:40 AM.", twelve.title)
        assertEquals("You asked for quiet nights until 6:30 AM.", twelve.detail)
    }

    @Test
    fun aScreenReaderHearsWhyThePageIsCoveredAndNoTickingClock() {
        assertEquals("A short pause before X opens", words(CalmStop.Pause(6)).spoken)
        val night = CalmStop.Night(untilMinute = 360)
        assertEquals(words(night, now = LocalTime.of(0, 40)).spoken, words(night, now = LocalTime.of(0, 41)).spoken)
        assertEquals("You've seen 30 posts.", words(CalmStop.FeedEnd(30)).spoken)
    }

    @Test
    fun theWordingStaysPlain() {
        val texts = File("src/main/res/values/strings_ux_calm.xml").readText()
        val shown = Regex(">([^<>]+)</(?:string|item)>").findAll(texts).map { it.groupValues[1] }.toList()
        assertTrue("found ${shown.size}", shown.size > 30)
        val hype = listOf("!", "streak", "well done", "great")
        val blame = listOf("addict", "brain", "rot", "doom", "wast", "sorry", "should", "too much")
        val untrue = listOf("lock", "block")
        shown.forEach { text ->
            (hype + blame + untrue).forEach { assertFalse("\"$text\" has \"$it\"", text.contains(it, ignoreCase = true)) }
        }
    }
}
