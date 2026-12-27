package org.crux.ui.screen.home.calm

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.delay
import org.crux.ui.screen.home.LiveWebSite

// What [CalmGate] notices about the page under it and passes on to the session.

internal const val LOOK_EVERY_MS = SECOND_MS

/** After a finger leaves, the feed may still be gliding; a stop comes once it has settled. */
private const val TOUCH_SETTLE_MS = 400L

/** A touch whose end never arrives must not hold up every stop from then on. */
private const val LONGEST_TOUCH_MS = 20_000L

/** Fingers on the page. */
@Stable
internal class TouchState(
    hasTouched: Boolean = false,
) {
    private var isDown = false

    /** Goes up with every change, because a quick tap may begin and end between two frames. */
    var changes by mutableIntStateOf(0)
        private set

    /** True from the first finger down until the page has settled after the last one. */
    var isRecent by mutableStateOf(false)
        private set

    /** The page has been used: from here on another address is the person's doing and not the site's. */
    var hasTouched by mutableStateOf(hasTouched)
        private set

    fun onTouch(
        isDown: Boolean,
        isOnPage: Boolean,
    ) {
        this.isDown = isDown
        if (isDown) isRecent = true
        if (isDown && isOnPage) hasTouched = true
        changes++
    }

    suspend fun settle() {
        delay(if (isDown) LONGEST_TOUCH_MS else TOUCH_SETTLE_MS)
        isRecent = false
    }

    companion object {
        val Saver: Saver<TouchState, Boolean> = Saver(save = { it.hasTouched }, restore = { TouchState(it) })
    }
}

@Composable
internal fun rememberTouchState(site: LiveWebSite): TouchState {
    val touch = rememberSaveable(site, saver = TouchState.Saver) { TouchState() }
    LaunchedEffect(touch, touch.changes) { touch.settle() }
    return touch
}

/**
 * Whether the page on the screen is still the one the link led to. Until the first touch a new
 * address is the site's own doing, such as a share link that moves on to the Reel it stands for;
 * after that, another page is one the person went on to. Signing in on the way does not count.
 */
@Composable
internal fun isLinkedPage(
    site: LiveWebSite,
    url: String?,
    kind: PageKind,
    hasTouched: Boolean,
): Boolean {
    var linked by rememberSaveable(site) { mutableStateOf<String?>(null) }
    val page = calmPageKey(site, url)
    LaunchedEffect(page, kind, hasTouched) {
        if (kind != PageKind.SignIn && (linked == null || !hasTouched)) linked = page
    }
    return !hasTouched || linked == null || linked == page
}

/**
 * Whether the page on the screen was opened from a conversation: a profile, or a Reel somebody sent.
 * Like a page from a link it opens without a question, also while the site rests, and like there the
 * next page is one the person went on to. The site's own feeds are never such a page.
 */
@Composable
internal fun isPageFromMessages(
    site: LiveWebSite,
    url: String?,
    kind: PageKind,
): Boolean {
    var cameFromMessages by rememberSaveable(site) { mutableStateOf(false) }
    var opened by rememberSaveable(site) { mutableStateOf<String?>(null) }
    // Null for a link that only leads on: the page after it is still the one the conversation led to.
    val page = calmPageKey(site, url)
    val isOpened = kind.isFeedLike && page != null && (page == opened || (cameFromMessages && !isSitesOwnFeed(url)))
    LaunchedEffect(page, kind) {
        if (page == null) return@LaunchedEffect
        if (kind.isFeedLike) opened = page.takeIf { isOpened }
        cameFromMessages = kind == PageKind.Messages
    }
    return isOpened
}

/** Someone writes on this page. A keyboard that was open before the page came up belongs to the one before it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun isTypingHere(visible: Boolean): Boolean {
    val isOpen = WindowInsets.isImeVisible
    var isFromElsewhere by remember(visible) { mutableStateOf(isOpen) }
    LaunchedEffect(visible, isOpen) { if (!isOpen) isFromElsewhere = false }
    return visible && isOpen && !isFromElsewhere
}

/** The stop over the page now, also while the tab is only half in view during a swipe between tabs. */
@Composable
internal fun stopToDraw(
    session: CalmSession,
    scene: CalmScene,
    isActive: Boolean,
): CalmStop? {
    val showing by session.showing.collectAsState()
    var glance by remember { mutableIntStateOf(0) }
    LaunchedEffect(isActive) {
        while (!isActive) {
            delay(MINUTE_MS)
            glance++
        }
    }
    return remember(session, showing, scene, isActive, glance) { session.stopFor(scene) }
}

/** One look a second while the page is on the screen, and one at once when something about it changes. */
@Composable
internal fun KeepLooking(
    session: CalmSession,
    scene: CalmScene,
    isActive: Boolean,
) {
    LaunchedEffect(session, scene, isActive) {
        while (isActive) {
            session.look(scene)
            delay(LOOK_EVERY_MS)
        }
    }
    DisposableEffect(session, scene.site, isActive) {
        onDispose { if (isActive) session.away(scene.site) }
    }
    // At once and not with the next frame: after this the app may be closed at any moment.
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { if (isActive) session.away(scene.site) }
}

/**
 * Passes on what the page's count grew by, without posts that were only there behind a cover. A
 * smaller number than before means the page started over.
 */
@Composable
internal fun CountPosts(
    session: CalmSession,
    scene: CalmScene,
    isActive: Boolean,
    isCovered: Boolean,
    postsSeen: Int,
) {
    // What is there at the start was counted before: by this screen before a rotation, or by another one.
    var before by remember(session, scene.site) { mutableIntStateOf(postsSeen) }
    LaunchedEffect(session, scene.site, postsSeen) {
        val reloaded = postsSeen < before
        val fresh = if (reloaded) postsSeen else postsSeen - before
        before = postsSeen
        if (fresh == 0 && !reloaded) return@LaunchedEffect
        session.postsSeen(scene.site, fresh = if (isActive && !isCovered) fresh else 0, reloaded = reloaded)
        if (isActive) session.look(scene)
    }
}
