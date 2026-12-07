package org.crux.ui.screen.home

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MastodonBodyJsTest {
    @Test
    fun readsOnlyTheTextElementFromAClone() {
        assertContains(MASTODON_BODY_JS, "querySelector('.status__content__text')")
        assertContains(MASTODON_BODY_JS, "cloneNode(true)")
        assertContains(MASTODON_BODY_JS, "button,[role=button]")
        assertFalse(MASTODON_BODY_JS.contains("querySelector('.status__content')"))
    }

    @Test
    fun contentWarningIsPrefixed() {
        assertContains(MASTODON_BODY_JS, "Content warning: ")
    }

    @Test
    fun bothScriptsShareTheSnippet() {
        assertContains(READ_POST_SCRIPT, MASTODON_BODY_JS)
        assertTrue(EXTRACT_BOOKMARK_POST_SCRIPT.contains("var mastodonBody=function(root)"))
        assertContains(READ_POST_SCRIPT, "mastodonBody(post)")
        assertContains(EXTRACT_BOOKMARK_POST_SCRIPT, "text = mastodonBody(root)")
    }

    @Test
    fun smartReplyBodySelectorNoLongerFallsBackToWholeContent() {
        assertFalse(READ_POST_SCRIPT.contains(".status__content__text,.status__content'"))
    }

    @Test
    fun readsMastodon43ContentWarningAndReturnsItAloneWithoutText() {
        assertContains(MASTODON_BODY_JS, "querySelector('.content-warning')")
        assertContains(MASTODON_BODY_JS, "var body=el?textOf(el):''")
        assertContains(MASTODON_BODY_JS, ".status__content__spoiler-link")
    }

    @Test
    fun mastodonNeverFallsBackToWholePostText() {
        assertContains(READ_POST_SCRIPT, "host.indexOf('mastodon')!==-1?'':clean(post.innerText)")
        assertContains(EXTRACT_BOOKMARK_POST_SCRIPT, "host.indexOf('mastodon.social') === -1")
    }
}
