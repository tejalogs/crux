package org.crux.ui.screen.home.calm

import android.content.res.Resources
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.crux.ui.picture.PICTURE_SMALL_PHONE
import org.crux.ui.picture.ScreenPictureTest
import org.crux.ui.screen.home.LiveWebSite
import org.junit.Test
import org.robolectric.annotation.Config
import java.time.LocalTime
import java.util.Locale

private const val LARGE_TEXT = 1.8f
private const val PICTURE_LANDSCAPE = "w915dp-h412dp-land-xhdpi"

/** Draws every cover and card, so that a person can look at them: see app/build/screens. */
class CalmPicturesTest : ScreenPictureTest() {
    @Test
    fun pause() = draw("calm-pause", CalmStop.Pause(6), today = SiteDay(opens = 2, seconds = 18 * 60))

    @Test
    fun pauseDark() = draw("calm-pause-dark", CalmStop.Pause(6), dark = true, today = SiteDay(opens = 2, seconds = 18 * 60))

    @Test
    fun pauseOver() = draw("calm-pause-over", CalmStop.Pause(6), passed = 1f)

    @Test
    fun pauseOverDark() = draw("calm-pause-over-dark", CalmStop.Pause(6), dark = true, passed = 1f, site = LiveWebSite.X)

    @Test
    fun pauseStill() = draw("calm-pause-still", CalmStop.Pause(6), isStill = true)

    @Test
    @Config(qualifiers = PICTURE_SMALL_PHONE)
    fun pauseSmallLargeText() =
        draw("calm-pause-small-large", CalmStop.Pause(6), fontScale = LARGE_TEXT, site = LiveWebSite.Instagram, today = SiteDay(5, 5))

    @Test
    @Config(qualifiers = PICTURE_LANDSCAPE)
    fun pauseLandscape() = draw("calm-pause-landscape", CalmStop.Pause(6), today = SiteDay(opens = 1, seconds = 240))

    @Test
    fun rest() = draw("calm-rest", CalmStop.Rest)

    @Test
    fun restDark() = draw("calm-rest-dark", CalmStop.Rest, dark = true)

    @Test
    fun checkIn() = draw("calm-check", CalmStop.CheckIn(15, listOf(LiveWebSite.Instagram)))

    @Test
    fun checkInDark() = draw("calm-check-dark", CalmStop.CheckIn(16, listOf(LiveWebSite.X, LiveWebSite.Instagram)), dark = true)

    @Test
    @Config(qualifiers = PICTURE_SMALL_PHONE)
    fun checkInSmallLargeText() =
        draw(
            "calm-check-small-large",
            CalmStop.CheckIn(30, listOf(LiveWebSite.Reddit, LiveWebSite.LinkedIn, LiveWebSite.Instagram)),
            fontScale = LARGE_TEXT,
        )

    @Test
    fun limit() = draw("calm-limit", CalmStop.DailyLimit(60, 60))

    @Test
    fun limitDark() = draw("calm-limit-dark", CalmStop.DailyLimit(75, 60), dark = true)

    @Test
    @Config(qualifiers = PICTURE_SMALL_PHONE)
    fun limitSmallLargeText() = draw("calm-limit-small-large", CalmStop.DailyLimit(135, 120), fontScale = LARGE_TEXT)

    @Test
    fun night() = draw("calm-night", CalmStop.Night(360))

    @Test
    fun nightDark() = draw("calm-night-dark", CalmStop.Night(360), dark = true)

    @Test
    @Config(qualifiers = PICTURE_SMALL_PHONE)
    fun nightSmall() = draw("calm-night-small", CalmStop.Night(360), dark = true)

    @Test
    fun feedEnd() = draw("calm-feed-end", CalmStop.FeedEnd(30))

    @Test
    fun feedEndDark() = draw("calm-feed-end-dark", CalmStop.FeedEnd(30), dark = true)

    @Test
    @Config(qualifiers = PICTURE_SMALL_PHONE)
    fun feedEndSmallLargeText() = draw("calm-feed-end-small-large", CalmStop.FeedEnd(31), fontScale = LARGE_TEXT)

    @Test
    fun caughtUp() = draw("calm-caught-up", CalmStop.CaughtUp, hasSuggestions = true)

    @Test
    fun caughtUpDark() = draw("calm-caught-up-dark", CalmStop.CaughtUp, dark = true)

    @Test
    @Config(qualifiers = PICTURE_SMALL_PHONE)
    fun caughtUpSmallLargeText() =
        draw("calm-caught-up-small-large", CalmStop.CaughtUp, hasSuggestions = true, fontScale = LARGE_TEXT)

    private fun draw(
        name: String,
        stop: CalmStop,
        site: LiveWebSite = LiveWebSite.Instagram,
        dark: Boolean = false,
        today: SiteDay = SiteDay(),
        passed: Float = 0.45f,
        isStill: Boolean = false,
        hasSuggestions: Boolean = false,
        fontScale: Float = 1f,
    ) {
        picture(name, dark = dark) {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                Surface(color = MaterialTheme.colorScheme.background) {
                    Box(Modifier.fillMaxSize()) {
                        if (!stop.coversPage) PretendFeed()
                        Stop(stop, site, today, passed, isStill, hasSuggestions)
                        PretendDock(Modifier.align(Alignment.BottomCenter))
                    }
                }
            }
        }
        val words = wordsFor(rule.activity.resources, stop, site, today, hasSuggestions)
        listOfNotNull(words.title, words.stop, words.goOn).forEach(::assertSays)
    }

    @Composable
    private fun Stop(
        stop: CalmStop,
        site: LiveWebSite,
        today: SiteDay,
        passed: Float,
        isStill: Boolean,
        hasSuggestions: Boolean,
    ) {
        val words = wordsFor(LocalResources.current, stop, site, today, hasSuggestions)
        val actions = CalmActions(onStop = {}, onGoOn = {}, onChangeRules = {}, onOpenMessages = {})
        val padding = PaddingValues(top = 24.dp, bottom = DOCK_SPACE)
        when (stop) {
            is CalmStop.Pause -> {
                val clock = PauseClock(totalMs = 6_000, passedMs = (6_000 * passed).toLong())
                CalmPauseCover(site, words, clock, isStill, actions, contentPadding = padding)
            }
            is CalmStop.FeedEnd, is CalmStop.CaughtUp -> {
                val back = {}.takeIf { stop is CalmStop.CaughtUp && hasSuggestions }
                val card = CalmActions(onStop = {}, onGoOn = {}, onChangeRules = {}, onBackToPosts = back)
                CalmFeedEndCard(words, card, contentPadding = padding)
            }
            else -> CalmQuestionCover(stop, site, words, actions, contentPadding = padding)
        }
    }

    private fun wordsFor(
        resources: Resources,
        stop: CalmStop,
        site: LiveWebSite,
        today: SiteDay,
        hasSuggestions: Boolean,
    ) = calmWords(
        resources = resources,
        stop = stop,
        site = site,
        today = today,
        clock = CalmTimeFormat(now = LocalTime.of(0, 40), is24Hour = true, locale = Locale.ENGLISH),
        hasSuggestions = hasSuggestions,
    )

    /** Made-up posts, to see what stays readable behind a card. */
    @Composable
    private fun PretendFeed() {
        Column(Modifier.fillMaxSize().padding(top = 40.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            repeat(5) { index ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Potter number ${index + 1}", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "First bowls out of the kiln this morning. Two cracked, four did not, and the blue one is staying here.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
        }
    }

    /** Stands where the app's own dock floats over the page. */
    @Composable
    private fun PretendDock(modifier: Modifier) {
        Box(
            modifier
                .padding(horizontal = 24.dp, vertical = 12.dp)
                .fillMaxWidth()
                .height(56.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        )
    }

    private companion object {
        val DOCK_SPACE = 80.dp
    }
}
