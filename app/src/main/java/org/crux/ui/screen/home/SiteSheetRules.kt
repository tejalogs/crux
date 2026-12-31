package org.crux.ui.screen.home

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Which rules a site's page runs with, for the quiet line at the end of its sheet. */
internal sealed interface SheetRules {
    /**
     * Downloaded rules are in force. No [date] when the version does not start with one. [checkedOn] is the day of the
     * last check that reached Crux's site, so that rules of weeks ago don't read as a check that changed nothing.
     */
    data class Updated(
        val version: String,
        val date: LocalDate?,
        val checkedOn: LocalDate? = null,
    ) : SheetRules

    /** "Get site fixes" is on, but nothing was downloaded yet. */
    data object BuiltIn : SheetRules

    /** "Get site fixes" is off, so there is nothing to check for. */
    data object FixesOff : SheetRules
}

private val VERSION_DATE = Regex("""^\d{4}-\d{2}-\d{2}(?=\D|$)""")

internal fun sheetRules(
    fixesOn: Boolean,
    version: String,
    lastCheckedAtMs: Long = 0L,
    lastError: String? = null,
    zone: ZoneId = ZoneId.systemDefault(),
): SheetRules =
    when {
        !fixesOn -> SheetRules.FixesOff
        version.isEmpty() -> SheetRules.BuiltIn
        else ->
            SheetRules.Updated(
                version = version,
                date = VERSION_DATE.find(version)?.let { runCatching { LocalDate.parse(it.value) }.getOrNull() },
                checkedOn =
                    lastCheckedAtMs
                        .takeIf { it > 0L && lastError == null }
                        ?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() },
            )
    }

/** How a tap on "Check now" is going. */
internal enum class RulesCheck { Idle, Checking, Newest, NewOnes, Failed }

/** The rules one site's page is built with: Crux's own published ones and the public lists' lines. */
internal data class RulesInForce(
    val version: String,
    val lists: CommunityRules,
)

private fun rulesInForce(site: LiveWebSite): RulesInForce =
    RulesInForce(SiteRulesStore.overlay.value.version, CommunityRulesStore.rules.value[site] ?: CommunityRules.Empty)

/** What a check means for the person, judged by the rules themselves: an updater also says "updated" when nothing changed. */
internal fun rulesCheckResult(
    before: RulesInForce,
    after: RulesInForce,
    results: List<RefreshResult>,
): RulesCheck =
    when {
        before != after -> RulesCheck.NewOnes
        results.any { it is RefreshResult.Failed } -> RulesCheck.Failed
        // Only when "Get site fixes" was turned off meanwhile; the line then says that instead.
        results.all { it == RefreshResult.Skipped } -> RulesCheck.Idle
        else -> RulesCheck.Newest
    }

/**
 * Asks for newer rules of both kinds, as turning "Get site fixes" on does: a fix for an ad may come
 * from Crux or from a public list. Goes to Crux's site and the list hosts, never to [site].
 */
internal suspend fun checkSiteRules(
    context: Context,
    site: LiveWebSite,
): RulesCheck {
    val before = rulesInForce(site)
    val results = listOf(SiteRulesUpdater.refresh(context, force = true), CommunityListsUpdater.refresh(context, force = true))
    return rulesCheckResult(before, rulesInForce(site), results)
}

private const val RULES_FRESH_MS = 24L * 60L * 60L * 1000L

/**
 * Whether newer rules may exist that this phone has not looked for, so "I still see an ad" offers a
 * check first. Not about how old the rules are: rules of three weeks ago that were compared with the
 * newest an hour ago are the newest.
 */
internal fun rulesMayBeOld(
    fixesOn: Boolean,
    lastCheckedAtMs: Long,
    lastError: String?,
    nowMs: Long,
): Boolean =
    !fixesOn ||
        lastCheckedAtMs <= 0L ||
        lastError != null ||
        nowMs - lastCheckedAtMs !in 0L..RULES_FRESH_MS

/**
 * The switches of [site] whose rule does nothing now, whether they are on or not: the page engine let
 * it rest because the site changed, or a published fix turned it off until there is a better one.
 */
internal fun pausedSwitches(
    site: LiveWebSite,
    byEngine: Set<SiteTweak>,
    overlay: SiteRulesOverlay,
): Set<SiteTweak> = byEngine + SiteTweak.forSite(site).filter { overlay.disables(it) }

@Composable
internal fun rememberPausedSwitches(site: LiveWebSite): Set<SiteTweak> {
    val byEngine = SiteRuleHealth.paused.collectAsState().value[site].orEmpty()
    val overlay by SiteRulesStore.overlay.collectAsState()
    return remember(site, byEngine, overlay) { pausedSwitches(site, byEngine, overlay) }
}

/** Whether these lists hide something by themselves. Their scriptlets don't count: Instagram and LinkedIn never run any. */
internal val CommunityRules.hideThings: Boolean get() = css.isNotEmpty() || procedural.isNotEmpty()

/** Whether the public lists hide something on [site] right now. Asked where its page asks, so both agree. */
@Composable
internal fun rememberListsHide(site: LiveWebSite): Boolean = rememberSiteConfig(site).communityRules.hideThings

/** The rules line's state while a sheet is open, and the check it can start. */
@Stable
internal class SheetRulesState(
    private val scope: CoroutineScope,
    private val ask: suspend () -> RulesCheck,
) {
    var check by mutableStateOf(RulesCheck.Idle)
        private set

    fun checkNow() {
        if (check == RulesCheck.Checking) return
        check = RulesCheck.Checking
        scope.launch { check = ask() }
    }
}

/** Looks for newer rules only when asked. New ones are in force at once, but the page behind the sheet waits for it to close. */
@Composable
internal fun rememberSheetRulesState(
    site: LiveWebSite,
    ask: (suspend () -> RulesCheck)? = null,
): SheetRulesState {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    return remember(site) { SheetRulesState(scope, ask ?: { checkSiteRules(context.applicationContext, site) }) }
}

/** The rules in force now, followed while they change. */
@Composable
internal fun rememberSheetRules(): SheetRules {
    val context = LocalContext.current
    val prefs = remember(context) { SiteRulesPrefs.get(context) }
    val fixesOn by prefs.enabled.collectAsState()
    val lastError by prefs.lastError.collectAsState()
    val overlay by SiteRulesStore.overlay.collectAsState()
    val checkedAt = prefs.lastCheckedAtMs
    return remember(fixesOn, overlay.version, checkedAt, lastError) { sheetRules(fixesOn, overlay.version, checkedAt, lastError) }
}
