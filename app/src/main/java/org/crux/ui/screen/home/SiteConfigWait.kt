package org.crux.ui.screen.home

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.LifecycleStartEffect
import kotlinx.coroutines.delay

/*
 * A page is built with its settings and rules, so a changed one needs a new page, and with the old
 * page goes whatever was typed, chosen or still being sent on it. Until that can cost the person
 * nothing the page stays with the config it was built with, and here is decided when that is.
 */

/** What a page has just been through and may still be sending to its site. */
internal enum class PageAfter {
    Nothing,

    /** A chat, a post being written, a sign-in or an account page. */
    Draft,

    /** The person has picked a photo here. No page tells whether it has been sent. */
    Photo,

    /** A notice from Instagram about the account. The tap that dismissed it must arrive there. */
    Notice,
}

internal enum class PageEvent {
    /** The site went on to another address without loading a page. */
    Moved,

    /** A page has loaded to its end. */
    Loaded,

    /** The tab or the app was opened again. */
    Opened,

    /** The person opened the site's sheet over the page. */
    SheetOpened,

    /** [NOTICE_ANSWER_MS] have gone by on an ordinary page. */
    Settled,
}

/** How long the answer to a notice gets to arrive, when nothing loads and the person stays where it led them. */
private const val NOTICE_ANSWER_MS = 5_000L

/** A site may tidy up its own address, which takes the person nowhere. */
private fun isSamePage(
    from: String?,
    to: String?,
): Boolean = from.pagePart() == to.pagePart()

private fun String?.pagePart(): String? = this?.substringBefore('#')?.substringBefore('?')?.trimEnd('/')

/** What [event] makes of this, on the way [from] one address [to] another, or at the same one. */
internal fun PageAfter.on(
    event: PageEvent,
    from: String?,
    to: String?,
): PageAfter =
    when {
        instagramAccountNotice(to) != null -> PageAfter.Notice
        !mayReloadUnasked(to) -> if (this == PageAfter.Notice) this else PageAfter.Draft
        event == PageEvent.Loaded -> PageAfter.Nothing
        event == PageEvent.Moved ->
            when {
                isSamePage(from, to) -> this
                mayReloadUnasked(from) -> PageAfter.Nothing
                // The first step away from a chat, a new post or a notice: what was sent there may still be on its way.
                else -> if (this == PageAfter.Notice) this else PageAfter.Draft
            }
        this == PageAfter.Photo -> this
        this == PageAfter.Notice && event == PageEvent.SheetOpened -> this
        event == PageEvent.Settled && this == PageAfter.Draft -> this
        else -> PageAfter.Nothing
    }

/** All that counts for whether a page may be built anew right now, apart from text typed on it. */
internal data class PageMoment(
    val url: String?,
    val after: PageAfter = PageAfter.Nothing,
    /** The site's sheet, in which more may change, or a note the person has not read yet. */
    val isCovered: Boolean = false,
    val isChoosingFile: Boolean = false,
)

internal fun PageMoment.letsChangesIn(): Boolean =
    !isCovered && !isChoosingFile && after == PageAfter.Nothing && mayReloadUnasked(url)

/** Kept by each page: what a changed setting has to wait for on it. */
@Stable
internal class ChangeWait {
    var after: PageAfter by mutableStateOf(PageAfter.Nothing)
        private set

    /** The phone's file picker is open for this page. */
    var isChoosingFile: Boolean by mutableStateOf(false)
        private set

    /** Goes up with every event, since each may have made the page free again. */
    var events: Int by mutableIntStateOf(0)
        private set

    fun on(
        event: PageEvent,
        from: String?,
        to: String? = from,
    ) {
        // Coming back from the picker is no fresh start: the photo is still on its way to the page.
        if (event == PageEvent.Opened && isChoosingFile) return
        after = after.on(event, from, to)
        events += 1
    }

    fun onFileChooser() {
        isChoosingFile = true
    }

    fun onFileChooserClosed(gotFiles: Boolean) {
        isChoosingFile = false
        if (gotFiles && after != PageAfter.Notice) after = PageAfter.Photo
    }
}

/** What [standing] is shown with: the config it was built with, until the changed one was let in. */
internal fun SiteOverPage.configFor(
    standing: LiveWebPage?,
    latest: LiveWebConfig,
): LiveWebConfig = if (standing == null || standing.rendererCrashed || letIn == latest) latest else standing.config

/** Watches [page] and lets a changed config in, through [configFor], as soon as nothing can get lost. */
@Composable
internal fun LetChangesIn(
    site: LiveWebSite,
    page: LiveWebPage,
    latest: LiveWebConfig,
    over: SiteOverPage,
    isInFront: Boolean,
) {
    val wait = page.changeWait
    LifecycleStartEffect(page, isInFront) {
        if (isInFront) wait.on(PageEvent.Opened, page.currentUrl)
        onStopOrDispose {}
    }
    val hasLeftNotice = wait.after == PageAfter.Notice && mayReloadUnasked(page.currentUrl)
    LaunchedEffect(page, hasLeftNotice) {
        if (!hasLeftNotice) return@LaunchedEffect
        delay(NOTICE_ANSWER_MS)
        wait.on(PageEvent.Settled, page.currentUrl)
    }
    val moment = PageMoment(page.currentUrl, wait.after, over.isSheetOpen || page.hasSteppedBack, wait.isChoosingFile)
    val isAskedToShow = ShowForNow.state.collectAsState().value[site]?.waits == true
    LaunchedEffect(page, latest, moment, wait.events, isInFront, isAskedToShow) {
        if (page.config == latest) {
            over.letIn = null
            if (isInFront && isAskedToShow) ShowForNow.begin(site, SystemClock.elapsedRealtime())
        } else if (moment.letsChangesIn() && !page.webView.holdsTypedText()) {
            over.letIn = latest
        }
    }
}
