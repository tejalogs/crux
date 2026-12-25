package org.crux.ui.screen.settings

import androidx.annotation.PluralsRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import java.util.Locale
import org.crux.R
import org.crux.ui.component.LocalGlobalAppearance
import org.crux.ui.route.Route
import org.crux.ui.screen.home.LiveWebPrivacyStore
import org.crux.ui.screen.home.calm.CalmSettings
import org.crux.ui.screen.home.calm.CalmSettingsStore

/** One of the things Settings' front page can say about the pauses and limits. */
internal data class CalmFact(
    /** Null for quiet nights, which need no number there. */
    @PluralsRes val textRes: Int?,
    val number: Int = 0,
)

/** What Settings' front page says under "Calm". */
internal sealed interface CalmHomeLine {
    /** Nothing on the Calm page is on. */
    data object AllOff : CalmHomeLine

    /** Something is hidden or set, but nothing pauses, asks or ends. */
    data object NoStops : CalmHomeLine

    data class Facts(
        val facts: List<CalmFact>,
    ) : CalmHomeLine
}

/** More would not fit on one line of a phone. */
private const val HOME_FACTS = 2

internal fun calmHomeLineOf(page: CalmPageState): CalmHomeLine =
    when {
        page.isAllOff -> CalmHomeLine.AllOff
        page.calm.allOff -> CalmHomeLine.NoStops
        else -> CalmHomeLine.Facts(calmFacts(page.calm).take(HOME_FACTS))
    }

private fun calmFacts(calm: CalmSettings): List<CalmFact> =
    listOfNotNull(
        CalmFact(R.plurals.calm_home_pause, calm.pauseSeconds).takeIf { calm.pauseSeconds > 0 },
        CalmFact(R.plurals.calm_home_check, calm.checkInMinutes).takeIf { calm.checkInMinutes > 0 },
        CalmFact(R.plurals.calm_home_feed_end, calm.feedEndPosts).takeIf { calm.feedEndPosts > 0 },
        CalmFact(R.plurals.calm_home_limit, calm.dailyMinutes).takeIf { calm.dailyMinutes > 0 },
        CalmFact(textRes = null).takeIf { calm.nightPause },
    )

/** What Settings' front page says under "Calm", such as "6-second pause, a check after 15 minutes". */
@Composable
internal fun calmHomeLine(): String {
    val context = LocalContext.current
    val web by remember(context) { LiveWebPrivacyStore.get(context) }.settings.collectAsState()
    val calm by remember(context) { CalmSettingsStore.get(context) }.settings.collectAsState()
    val look = LocalGlobalAppearance.current
    return when (val line = calmHomeLineOf(CalmPageState.of(web, calm, look.grayscale, look.paperTint))) {
        CalmHomeLine.AllOff -> stringResource(R.string.calm_home_all_off)
        CalmHomeLine.NoStops -> stringResource(R.string.calm_home_no_stops)
        is CalmHomeLine.Facts -> {
            val texts =
                line.facts.map { fact ->
                    fact.textRes?.let { pluralStringResource(it, fact.number, fact.number) } ?: stringResource(R.string.calm_home_nights)
                }
            val sentence = if (texts.size == 1) texts.single() else stringResource(R.string.calm_home_two, texts[0], texts[1])
            // The facts are written for the middle of a line; the first one starts it.
            sentence.replaceFirstChar { it.titlecase(Locale.getDefault()) }
        }
    }
}

/** The words people may type for a rule, beside the ones its title and "Calm" already hold. */
private val SITE_RULE_WORDS: Map<CalmSiteRule, List<String>> =
    mapOf(
        CalmSiteRule.Reels to listOf("instagram", "shorts", "short video", "endless", "swipe"),
        CalmSiteRule.VideoViewer to listOf("x", "twitter", "shorts", "short video", "reels", "swipe", "autoplay"),
        CalmSiteRule.TapToPlay to listOf("autoplay", "auto-play", "play by itself", "reels", "tap to play"),
        CalmSiteRule.HideVideos to listOf("instagram", "x", "twitter", "shorts", "short video", "gif", "reels"),
        CalmSiteRule.Following to listOf("instagram", "x", "twitter", "newest first", "chronological", "latest", "home feed", "for you"),
        CalmSiteRule.Suggested to
            listOf(
                "suggestions",
                "recommended",
                "who to follow",
                "discover more",
                "people you may know",
                "instagram",
                "x",
                "twitter",
                "linkedin",
                "reddit",
                "strangers",
            ),
        CalmSiteRule.Explore to listOf("instagram", "discover", "search page"),
        CalmSiteRule.ForYou to listOf("for you", "x", "twitter", "algorithm", "home feed"),
        CalmSiteRule.Trends to listOf("trending", "what's happening", "hashtags", "x", "twitter", "linkedin", "reddit", "mastodon"),
        CalmSiteRule.Games to listOf("linkedin", "puzzles", "jobs"),
        CalmSiteRule.Stories to listOf("instagram", "stories"),
    )

private val CHOICE_RULE_WORDS: Map<CalmChoiceRule, List<String>> =
    mapOf(
        CalmChoiceRule.FeedEnd to listOf("infinite scroll", "endless scrolling", "stop", "posts", "caught up"),
        CalmChoiceRule.Pause to listOf("wait", "delay", "seconds", "breath", "break", "open", "video"),
        CalmChoiceRule.Check to listOf("break", "reminder", "timer", "minutes", "endless scrolling", "take a break"),
        CalmChoiceRule.Limit to listOf("time limit", "screen time", "minutes", "timer", "usage"),
    )

private val LOOK_RULE_WORDS: Map<CalmLookRule, List<String>> =
    mapOf(
        CalmLookRule.Counts to listOf("likes", "reposts", "views", "numbers"),
        CalmLookRule.Grayscale to listOf("black and white", "greyscale", "gray", "grey", "colour", "color"),
        CalmLookRule.PaperTint to listOf("sepia", "warm", "off-white"),
    )

/**
 * Everything on the Calm page for the search in Settings: the page itself, and every rule, which
 * opens the page at its row. A row's id is the name it goes by in [settingsSearchTarget].
 */
internal fun calmSearchEntries(text: (Int) -> String): List<SettingsSearchEntry> {
    val calm = text(R.string.calm_page_title)

    fun row(
        id: String,
        titleRes: Int,
        words: List<String>,
    ) = SettingsSearchEntry(id = id, title = text(titleRes), path = listOf(calm), route = Route.Settings.Calm, keywords = words)

    val page =
        SettingsSearchEntry(
            id = "calm",
            title = calm,
            path = emptyList(),
            route = Route.Settings.Calm,
            keywords = listOf("break", "limits", "pauses", "screen time", "focus", "wellbeing"),
        )
    return listOf(page) +
        CalmSiteRule.entries.map { row(it.id, it.titleRes, SITE_RULE_WORDS.getValue(it)) } +
        CalmChoiceRule.entries.map { row(it.id, it.titleRes, CHOICE_RULE_WORDS.getValue(it)) } +
        row(CALM_NIGHTS_ID, R.string.calm_rule_nights, listOf("bedtime", "sleep", "evening", "night", "hours")) +
        row(CALM_TODAY_ID, R.string.calm_today_title, listOf("screen time", "usage", "minutes", "how long", "statistics")) +
        row(CALM_CLEAR_ID, R.string.calm_clear_counts, listOf("delete", "reset", "history", "statistics", "screen time")) +
        CalmLookRule.entries.map { row(it.id, it.titleRes, LOOK_RULE_WORDS.getValue(it)) } +
        row(CALM_RECOMMENDED_ID, R.string.calm_page_recommended, listOf("reset", "defaults")) +
        row(CALM_ALL_OFF_ID, R.string.calm_page_off, listOf("disable", "turn off", "no pauses"))
}

/** The names of all rows a search result can land on, for the test that each of them exists. */
internal val CALM_ROW_IDS: List<String>
    get() = calmSearchEntries { "" }.filter { it.path.isNotEmpty() }.map { it.id }
