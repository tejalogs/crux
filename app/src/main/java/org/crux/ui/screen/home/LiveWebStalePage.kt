package org.crux.ui.screen.home

import android.os.SystemClock
import android.webkit.WebView
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.WeakHashMap
import kotlin.coroutines.resume

/**
 * Sites ship new code all the time. A page that stays open for hours keeps the old code, and once
 * the site deletes the old files, every tap that needs a piece not loaded yet (a photo viewer, a
 * post's page, another tab) silently does nothing while scrolling still works. Two guards keep a
 * page fresh without knowing anything about the site:
 * - A page hidden for [STALE_PAGE_AFTER_MS] or more is reloaded when it is shown again.
 * - A page whose own code files fail to load is reloaded at once (see the engine's stale check),
 *   at most once per [STALE_RELOAD_GAP_MS], so a site that is really down never loops.
 */
internal const val STALE_PAGE_AFTER_MS: Long = 6L * 60L * 60L * 1000L
internal const val STALE_RELOAD_GAP_MS: Long = 10L * 60L * 1000L

private val hiddenSince = WeakHashMap<WebView, Long>()
private val lastStaleReload = WeakHashMap<WebView, Long>()

/** Remembers when the page first went out of sight; later pauses keep the first time. */
internal fun WebView.markHidden(nowMs: Long = SystemClock.elapsedRealtime()) {
    synchronized(hiddenSince) { if (!hiddenSince.containsKey(this)) hiddenSince[this] = nowMs }
}

/** Reloads the page if it was out of sight long enough to hold old site code. */
internal fun WebView.reloadIfStaleOnShow(nowMs: Long = SystemClock.elapsedRealtime()) {
    val since = synchronized(hiddenSince) { hiddenSince.remove(this) } ?: return
    if (shouldReloadOnShow(since, nowMs, url)) reloadStale(nowMs)
}

/**
 * The page reported that its own code failed to load: reload it, unless it just was. A page out of
 * sight is not reloaded now; it is marked as hidden since long ago, so it reloads when shown.
 */
internal fun WebView.reloadAfterCodeLoadFailure(nowMs: Long = SystemClock.elapsedRealtime()) {
    val isHidden = synchronized(hiddenSince) { hiddenSince.containsKey(this) }
    if (isHidden) {
        synchronized(hiddenSince) { hiddenSince[this] = nowMs - STALE_PAGE_AFTER_MS }
        return
    }
    val last = synchronized(lastStaleReload) { lastStaleReload[this] }
    if (shouldReloadAfterFailure(last, nowMs, url)) reloadStale(nowMs)
}

/** How long a page may take to say whether text is typed on it. */
private const val TYPED_TEXT_WAIT_MS = 3_000L

/** Whether something is typed or chosen on the page. A page that does not answer counts as one that holds text. */
internal suspend fun WebView.holdsTypedText(): Boolean =
    withTimeoutOrNull(TYPED_TEXT_WAIT_MS) {
        suspendCancellableCoroutine { waiting ->
            runCatching {
                evaluateJavascript(TYPED_TEXT_CHECK_JS) { result -> if (waiting.isActive) waiting.resume(result != "false") }
            }.onFailure { if (waiting.isActive) waiting.resume(true) }
        }
    } ?: true

/** Reloads only if the page holds no typed text, so a half-written reply or search is never lost. */
private fun WebView.reloadStale(nowMs: Long) {
    runCatching {
        evaluateJavascript(TYPED_TEXT_CHECK_JS) { result ->
            if (result == "false") {
                synchronized(lastStaleReload) { lastStaleReload[this] = nowMs }
                runCatching { reload() }
            }
        }
    }
}

/**
 * "true" when any field on the page or in an open shadow root holds typed text or a chosen file.
 * Two kinds of text are no draft: what stands in the page's own address, which a site puts in its
 * search box by itself, and what is in a field nobody can see. A chosen file counts wherever its
 * field is, since sites hide those on purpose. Any error counts as text, so a reload is skipped
 * rather than risked.
 */
internal const val TYPED_TEXT_CHECK_JS: String =
    "(function(){try{" +
        "var asked=[];if(typeof location!=='undefined')new URLSearchParams(location.search).forEach(function(v){asked.push(v.trim())});" +
        "var seen=function(e){if(!e.getBoundingClientRect)return true;var s=getComputedStyle(e);" +
        "if(s.visibility==='hidden'||s.visibility==='collapse')return false;if(s.display==='contents')return true;" +
        "var b=e.getBoundingClientRect();return b.width>1&&b.height>1};" +
        "var draft=function(e,v){v=(v||'').trim();return v.length>0&&asked.indexOf(v)<0&&seen(e)};" +
        "var has=function(e){if(!e)return false;" +
        "if(e.isContentEditable)return draft(e,e.innerText);" +
        "var t=e.tagName;if(t==='TEXTAREA')return draft(e,e.value);" +
        "if(t==='INPUT'){var ty=(e.type||'text').toLowerCase();" +
        "if(ty==='file')return !!(e.files&&e.files.length);" +
        "return /^(text|search|email|url|tel)\$/.test(ty)&&draft(e,e.value);}return false};" +
        "var deep=function(r){var n=r.querySelectorAll('*');for(var i=0;i<n.length;i++){" +
        "if(has(n[i])||(n[i].shadowRoot&&deep(n[i].shadowRoot)))return true}return false};" +
        "var a=document.activeElement;while(a&&a.shadowRoot&&a.shadowRoot.activeElement)a=a.shadowRoot.activeElement;" +
        "return has(a)||deep(document)}catch(e){return true}})()"

internal fun shouldReloadOnShow(
    hiddenAtMs: Long,
    nowMs: Long,
    url: String?,
): Boolean = nowMs - hiddenAtMs >= STALE_PAGE_AFTER_MS && mayReloadUnasked(url)

internal fun shouldReloadAfterFailure(
    lastReloadMs: Long?,
    nowMs: Long,
    url: String?,
): Boolean = (lastReloadMs == null || nowMs - lastReloadMs >= STALE_RELOAD_GAP_MS) && mayReloadUnasked(url)

/** The names the five sites show their own pages under. Anything else is another service, such as Meta's account centre. */
private val OWN_HOSTS: Set<String> =
    LiveWebSite.entries
        .flatMap { it.cookieDomains }
        .minus("facebook.com")
        .flatMap(::signOutOriginsFor)
        .map { it.removePrefix("https://") }
        .toSet()

/** Everything Instagram keeps under /accounts/ is about the account: signing in, notices, the password, the profile. */
private val INSTAGRAM_ACCOUNT_PATH = Regex("^/accounts/", RegexOption.IGNORE_CASE)

/**
 * Never reload on its own, or build anew, where it could throw away what the person typed or is
 * signing in with: messages, compose and submit pages, sign-in and account pages, and any page that is
 * not one of the site's own.
 */
internal fun mayReloadUnasked(url: String?): Boolean {
    if (url.isNullOrBlank() || !url.startsWith("https://")) return false
    if (isMessagingUrl(url) || LiveWebSessionState.isAuthOrLoginUrl(url) || isInstagramHandsOffPage(url)) return false
    // Without the part after "?", which often holds signs that java.net.URI refuses.
    val uri = runCatching { java.net.URI(url.substringBefore('?').substringBefore('#')) }.getOrNull() ?: return false
    val host = uri.host?.lowercase()?.trimEnd('.')
    if (host !in OWN_HOSTS) return false
    val path = uri.path.orEmpty()
    if (host.orEmpty().endsWith("instagram.com") && INSTAGRAM_ACCOUNT_PATH.containsMatchIn(path)) return false
    return !DRAFT_PATH.containsMatchIn(path)
}

private val DRAFT_PATH =
    Regex(
        "(^|/)(compose|intent|create|submit|post/new|publish|share|sharing|messages|direct|messaging|chat|settings|mypreferences|psettings|prefs)(/|$)",
        RegexOption.IGNORE_CASE,
    )
