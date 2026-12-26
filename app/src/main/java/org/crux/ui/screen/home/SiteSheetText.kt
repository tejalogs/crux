package org.crux.ui.screen.home

import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.crux.R

/** "Ads, the Reels tab and suggestions are hidden." and its sisters: where [site] stands, in one sentence. */
@Composable
internal fun SiteHiding.sentence(site: LiveWebSite): String =
    when (this) {
        is SiteHiding.On -> nothingBig?.let { stringResource(it.textRes) } ?: hiddenSentence(things)
        SiteHiding.Off -> stringResource(R.string.site_sheet_off, site.label)
        is SiteHiding.AllShown ->
            when {
                waits -> stringResource(R.string.site_sheet_all_shown_later)
                minutesLeft > 0 -> pluralStringResource(R.plurals.site_sheet_all_shown, minutesLeft, minutesLeft)
                else -> stringResource(R.string.site_sheet_all_shown_over, site.label)
            }
        is SiteHiding.PartShown -> partShownSentence(this, site)
        is SiteHiding.SteppedBack ->
            if (untilMs != null) {
                stringResource(R.string.site_sheet_stepped_back, site.label, LocalContext.current.weekdayAndTime(untilMs))
            } else {
                stringResource(R.string.site_sheet_all_shown_over, site.label)
            }
    }

@Composable
private fun hiddenSentence(things: List<HiddenThing>): String {
    if (things.singleOrNull() == HiddenThing.Reels) return stringResource(R.string.site_sheet_hides_reels_tab)
    val names = things.map { stringResource(it.nameRes) }
    return when (names.size) {
        0 -> stringResource(R.string.site_sheet_hides_nothing)
        1 -> stringResource(R.string.site_sheet_hides_one, names[0].asStart())
        2 -> stringResource(R.string.site_sheet_hides_two, names[0].asStart(), names[1])
        else -> stringResource(R.string.site_sheet_hides_three, names[0].asStart(), names[1], names[2])
    }
}

@Composable
private fun partShownSentence(
    hiding: SiteHiding.PartShown,
    site: LiveWebSite,
): String {
    // One word is enough: the row of each resting switch says it again further down.
    val name = stringResource(hiding.things.singleOrNull()?.shownNameRes ?: R.string.site_sheet_thing_some).asStart()
    return when {
        hiding.waits -> stringResource(R.string.site_sheet_part_shown_later, name)
        hiding.minutesLeft > 0 -> pluralStringResource(R.plurals.site_sheet_part_shown, hiding.minutesLeft, name, hiding.minutesLeft)
        else -> stringResource(R.string.site_sheet_part_shown_over, name, site.label)
    }
}

/** The words are written for the middle of a sentence; this puts one at the start. */
private fun String.asStart(): String = replaceFirstChar { it.titlecase(Locale.getDefault()) }

/** "16 December", in the order the phone's language uses, with the year only when it is another one. */
@Composable
internal fun LocalDate.asSheetDate(today: LocalDate = LocalDate.now()): String {
    val locale = LocalConfiguration.current.locales[0]
    val pattern = DateFormat.getBestDateTimePattern(locale, if (year == today.year) "dMMMM" else "dMMMMyyyy")
    return format(DateTimeFormatter.ofPattern(pattern, locale))
}
