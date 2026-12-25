package org.crux.ui.screen.home

import android.os.SystemClock
import android.webkit.WebView
import java.util.WeakHashMap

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
 * Any error counts as text, so a reload is skipped rather than risked.
 */
internal const val TYPED_TEXT_CHECK_JS: String =
    "(function(){try{" +
        "var has=function(e){if(!e)return false;" +
        "if(e.isContentEditable)return (e.innerText||'').trim().length>0;" +
        "var t=e.tagName;if(t==='TEXTAREA')return (e.value||'').trim().length>0;" +
        "if(t==='INPUT'){var ty=(e.type||'text').toLowerCase();" +
        "if(ty==='file')return !!(e.files&&e.files.length);" +
        "return /^(text|search|email|url|tel)\$/.test(ty)&&(e.value||'').trim().length>0;}return false};" +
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

/**
 * Never reload on its own where it could throw away what the person typed or is signing in with:
 * messages, compose and submit pages, sign-in pages, and pages where Instagram wants an answer.
 */
internal fun mayReloadUnasked(url: String?): Boolean {
    if (url.isNullOrBlank() || !url.startsWith("https://")) return false
    if (isMessagingUrl(url) || LiveWebSessionState.isAuthOrLoginUrl(url) || isInstagramHandsOffPage(url)) return false
    val path = runCatching { java.net.URI(url).path.orEmpty() }.getOrDefault("")
    return !DRAFT_PATH.containsMatchIn(path)
}

private val DRAFT_PATH = Regex("""(^|/)(compose|submit|post/new|messages|direct|messaging|chat|settings)(/|$)""", RegexOption.IGNORE_CASE)
