package org.crux.ui.screen.crux

import org.crux.ui.screen.home.LiveWebSite
import org.crux.ui.screen.home.SiteTweak
import org.crux.ui.screen.home.WebPrivacySettings
import org.crux.ui.screen.home.calm.CalmSettings

/**
 * The defaults setup shows with a switch each, in the order a person meets them. They are the same
 * settings as in Settings > Calm, on a site's sheet and under Browsing, not copies of them.
 */
internal enum class StartRule { Reels, Following, Pause, CheckIn, FeedEnd, Links }

/** The two groups of settings the switches change. */
internal data class StartSettings(
    val web: WebPrivacySettings,
    val calm: CalmSettings,
) {
    fun isOn(
        rule: StartRule,
        sites: Set<LiveWebSite>,
    ): Boolean =
        when (rule) {
            StartRule.Links -> web.openLinksInCrux
            StartRule.Reels, StartRule.Following -> web.tweaksOf(rule, sites).let { it.isNotEmpty() && it.all(web::isOn) }
            StartRule.Pause, StartRule.CheckIn, StartRule.FeedEnd -> calm.numberOf(rule) > 0
        }

    /** [before] is what was set when setup opened, so off and on again brings back the person's own number. */
    fun with(
        rule: StartRule,
        on: Boolean,
        sites: Set<LiveWebSite>,
        before: CalmSettings = calm,
    ): StartSettings =
        when (rule) {
            StartRule.Links -> copy(web = web.copy(openLinksInCrux = on))
            StartRule.Reels, StartRule.Following -> copy(web = web.tweaksOf(rule, sites).fold(web) { all, tweak -> all.with(tweak, on) })
            StartRule.Pause -> copy(calm = calm.copy(pauseSeconds = if (on) before.numberWhenOn(rule) else 0))
            StartRule.CheckIn -> copy(calm = calm.copy(checkInMinutes = if (on) before.numberWhenOn(rule) else 0))
            StartRule.FeedEnd -> copy(calm = calm.copy(feedEndPosts = if (on) before.numberWhenOn(rule) else 0))
        }
}

/**
 * The rules worth a row: only those that do something with the picked [sites]. [linksPossible] is
 * false on a phone whose WebView cannot keep a page apart from the signed-in sites.
 */
internal fun startRules(
    sites: Set<LiveWebSite>,
    web: WebPrivacySettings,
    linksPossible: Boolean,
): List<StartRule> =
    StartRule.entries.filter { rule ->
        when (rule) {
            StartRule.Links -> linksPossible
            StartRule.Reels, StartRule.Following -> web.tweaksOf(rule, sites).isNotEmpty()
            StartRule.Pause, StartRule.CheckIn, StartRule.FeedEnd -> sites.isNotEmpty()
        }
    }

/** The number a rule has, or the recommended one while it is off. */
internal fun CalmSettings.numberWhenOn(rule: StartRule): Int = numberOf(rule).takeIf { it > 0 } ?: CalmSettings().numberOf(rule)

private fun CalmSettings.numberOf(rule: StartRule): Int =
    when (rule) {
        StartRule.Pause -> pauseSeconds
        StartRule.CheckIn -> checkInMinutes
        StartRule.FeedEnd -> feedEndPosts
        StartRule.Reels, StartRule.Following, StartRule.Links -> 0
    }

/** The site switches behind [rule]. A site with hiding turned off shows everything, so its switches do nothing. */
private fun WebPrivacySettings.tweaksOf(
    rule: StartRule,
    sites: Set<LiveWebSite>,
): List<SiteTweak> =
    when (rule) {
        StartRule.Reels -> listOf(SiteTweak.InstagramReels)
        StartRule.Following -> listOf(SiteTweak.InstagramOpenOnFollowing, SiteTweak.XOpenOnFollowing)
        else -> emptyList()
    }.filter { it.site in sites && site(it.site).hiding }

internal fun WebPrivacySettings.isOn(tweak: SiteTweak): Boolean = site(tweak.site).isOn(tweak)

private fun WebPrivacySettings.with(
    tweak: SiteTweak,
    on: Boolean,
): WebPrivacySettings = updateSite(tweak.site) { it.withTweak(tweak, on) }
